"""PyTorch-free voice cloning: any voice note -> phone-ready profile, with ONNX Runtime + NumPy only.
Every function here is written to be ported line-for-line to Kotlin.

  python onnx_clone.py onnx/nano-in voice_note.(wav|ogg|mp3|m4a) out_profile.npz
"""
import sys
from pathlib import Path

import numpy as np
import onnxruntime as ort

MIN_SECONDS = 5.0  # the model refuses shorter references


def resample(x: np.ndarray, sr_in: int, sr_out: int, half: int = 32) -> np.ndarray:
    """Windowed-sinc (Kaiser, beta 8.6) resampler; low-pass at 0.95 x the lower Nyquist."""
    if sr_in == sr_out:
        return x.astype(np.float32)
    ratio = sr_out / sr_in
    cutoff = 0.95 * min(1.0, ratio)
    n_out = int(np.floor(len(x) * ratio))
    t = np.arange(n_out) / ratio  # input-sample position of each output sample
    base = np.floor(t).astype(np.int64)
    out = np.zeros(n_out, np.float64)
    for k in range(-half + 1, half + 1):
        idx = base + k
        d = t - idx
        w = cutoff * np.sinc(cutoff * d) * np.i0(8.6 * np.sqrt(np.clip(1 - (d / half) ** 2, 0, None))) / np.i0(8.6)
        ok = (idx >= 0) & (idx < len(x))
        out[ok] += x[idx[ok]] * w[ok]
    return out.astype(np.float32)


def biquad(x: np.ndarray, b: tuple, a: tuple) -> np.ndarray:
    y = np.zeros_like(x, dtype=np.float64)
    x1 = x2 = y1 = y2 = 0.0
    for i, v in enumerate(x):
        o = b[0] * v + b[1] * x1 + b[2] * x2 - a[1] * y1 - a[2] * y2
        x2, x1, y2, y1 = x1, v, y1, o
        y[i] = o
    return y


def k_weighting(sr: int) -> list[tuple[tuple, tuple]]:
    """BS.1770 K-weighting as built by pyloudnorm: high shelf (+4 dB @1500 Hz) then high-pass (38 Hz)."""
    def shelf(G, Q, fc):
        A = 10 ** (G / 40)
        w0 = 2 * np.pi * fc / sr
        alpha = np.sin(w0) / (2 * Q)
        c = np.cos(w0)
        b = (A * ((A + 1) + (A - 1) * c + 2 * np.sqrt(A) * alpha), -2 * A * ((A - 1) + (A + 1) * c),
             A * ((A + 1) + (A - 1) * c - 2 * np.sqrt(A) * alpha))
        a = ((A + 1) - (A - 1) * c + 2 * np.sqrt(A) * alpha, 2 * ((A - 1) - (A + 1) * c),
             (A + 1) - (A - 1) * c - 2 * np.sqrt(A) * alpha)
        return tuple(v / a[0] for v in b), tuple(v / a[0] for v in a)

    def highpass(Q, fc):
        w0 = 2 * np.pi * fc / sr
        alpha = np.sin(w0) / (2 * Q)
        c = np.cos(w0)
        b = ((1 + c) / 2, -(1 + c), (1 + c) / 2)
        a = (1 + alpha, -2 * c, 1 - alpha)
        return tuple(v / a[0] for v in b), tuple(v / a[0] for v in a)

    return [shelf(4.0, 1 / np.sqrt(2), 1500.0), highpass(0.5, 38.0)]


def loudness(x: np.ndarray, sr: int) -> float:
    """Integrated loudness (LUFS), gated, mono — same algorithm as pyloudnorm.Meter."""
    y = x.astype(np.float64)
    for b, a in k_weighting(sr):
        y = biquad(y, b, a)
    blk, step = int(0.4 * sr), int(0.1 * sr)
    n = int(np.round((len(y) - blk) / step)) + 1 if len(y) >= blk else 0
    if n <= 0:
        return -np.inf
    z = np.array([np.mean(y[i * step: i * step + blk] ** 2) for i in range(n)])
    with np.errstate(divide="ignore"):
        lj = -0.691 + 10 * np.log10(z)
    g = z[lj >= -70]
    if g.size == 0:
        return -np.inf
    rel = -0.691 + 10 * np.log10(g.mean()) - 10
    g = z[(lj >= -70) & (lj > rel)]
    return float(-0.691 + 10 * np.log10(g.mean()))


def trim(x: np.ndarray, top_db: float = 20, frame: int = 2048, hop: int = 512) -> np.ndarray:
    """librosa.effects.trim: keep from the first to the last frame within top_db of the loudest frame."""
    p = np.pad(x, frame // 2)
    n = 1 + (len(p) - frame) // hop
    ms = np.array([np.mean(p[i * hop: i * hop + frame] ** 2) for i in range(n)])
    db = 10 * np.log10(np.maximum(ms, 1e-10)) - 10 * np.log10(max(ms.max(), 1e-10))
    nz = np.nonzero(db > -top_db)[0]
    if nz.size == 0:
        return x[:0]
    return x[nz[0] * hop: min(len(x), (nz[-1] + 1) * hop)]


def ve_partials(mel: np.ndarray, frame_step: int = 77, win: int = 160, min_cov: float = 0.8) -> np.ndarray:
    """Voice-encoder windows (rate 1.3 -> step 77 frames), as VoiceEncoder.inference."""
    n_wins, rem = divmod(max(len(mel) - win + frame_step, 0), frame_step)
    if n_wins == 0 or (rem + (win - frame_step)) / win >= min_cov:
        n_wins += 1
    target = win + frame_step * (n_wins - 1)
    if target > len(mel):
        mel = np.concatenate([mel, np.zeros((target - len(mel), mel.shape[1]), mel.dtype)])
    return np.stack([mel[i * frame_step: i * frame_step + win] for i in range(n_wins)])


class Cloner:
    def __init__(self, d: Path, tok: str = "s3tok.fp16.onnx") -> None:
        so = ort.SessionOptions()
        so.enable_cpu_mem_arena = False
        s = lambda f: ort.InferenceSession(str(d / f), so, providers=["CPUExecutionProvider"])
        self.tok, self.cam, self.vemel, self.ve = s(tok), s("campplus.fp16.onnx"), s("ve_mel.onnx"), s("ve.onnx")
        self.mel24, self.cond = s("mel24.fp16.onnx"), s("t3_cond.fp16.onnx")

    def clone(self, audio: np.ndarray, sr: int) -> dict:
        if len(audio) / sr < MIN_SECONDS:
            raise ValueError(f"Voice note is {len(audio) / sr:.1f}s; at least {MIN_SECONDS:.0f}s of speech is needed.")
        w24 = resample(audio, sr, 24000)
        lu = loudness(w24, 24000)
        if np.isfinite(lu):
            w24 = (w24 * 10 ** ((-27 - lu) / 20)).astype(np.float32)
        w16 = resample(w24, 24000, 16000)  # full reference at 16 kHz
        d24 = w24[:10 * 24000]  # vocoder side uses the first 10 s
        d16 = resample(d24, 24000, 16000)
        feat = self.mel24.run(None, {"wav": d24[None]})[0]
        xvec = self.cam.run(None, {"wav": d16[None]})[0]
        ptok = self.tok.run(None, {"wav": d16[None]})[0].astype(np.int64)
        ptok = ptok[:, :feat.shape[1] // 2]
        ttok = self.tok.run(None, {"wav": w16[None, :15 * 16000]})[0][:, :375].astype(np.int64)
        mel = self.vemel.run(None, {"wav": trim(w16)[None]})[0]
        e = self.ve.run(None, {"partials": ve_partials(mel)})[0].mean(0)
        spk = (e / np.linalg.norm(e))[None].astype(np.float32)
        cond = self.cond.run(None, {"speaker_emb": spk, "prompt_tokens": ttok})[0]
        return {"cond_emb": cond.astype(np.float16), "prompt_token": ptok, "prompt_feat": feat, "xvector": xvec}


def main() -> None:
    import librosa  # decoding only; the app uses Android MediaCodec
    d, src, dst = Path(sys.argv[1]), sys.argv[2], sys.argv[3]
    audio, sr = librosa.load(src, sr=None, mono=True)
    np.savez(dst, **Cloner(d).clone(audio, sr))
    print("saved", dst)


if __name__ == "__main__":
    main()
