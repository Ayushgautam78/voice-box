"""Export everything voice *cloning* needs to ONNX, so a phone can make a profile from any voice note.

  python export_clone.py models/nano-in onnx/nano-in

  s3tok.onnx     wav16[1,L]   -> speech tokens[1,T]   (log-mel + encoder + FSQ quantizer), int8
  campplus.onnx  wav16[1,L]   -> xvector[1,192]       (Kaldi fbank + CAMPPlus)
  ve_mel.onnx    wav16[1,L]   -> mel[T,40]            (voice-encoder power mel)
  ve.onnx        partials[N,160,40] -> embeds[N,256]  (LSTM, L2-normed; app averages + re-norms)
  mel24.onnx     wav24[1,L]   -> prompt_feat[1,T,80]  (24 kHz log mel)
  t3_cond.onnx   speaker_emb[1,256], prompt_tokens[1,P] -> cond_emb[1,1+P,768]
Every STFT is a fixed-basis convolution so it exports; each graph is checked against the original module.
"""
import sys
from pathlib import Path

import librosa
import numpy as np
import onnxruntime as ort
import torch
import torch.nn.functional as F
import torchaudio.compliance.kaldi as kaldi
from torch import nn

from bench import load
from chatterbox.models.s3gen.utils.mel import mel_spectrogram
from chatterbox.models.t3.modules.cond_enc import T3Cond
from chatterbox.models.voice_encoder.melspec import melspectrogram as ve_melspec


def dft(n_fft: int, window: np.ndarray, power: bool) -> torch.Tensor:
    """(2*bins, 1, n_fft) conv kernels giving windowed real|imag DFT of each frame."""
    n = np.arange(n_fft)
    k = np.arange(n_fft // 2 + 1)
    ang = 2 * np.pi * k[:, None] * n[None] / n_fft
    return torch.from_numpy(np.concatenate([np.cos(ang) * window, -np.sin(ang) * window])[:, None].astype(np.float32))


def power_spec(x: torch.Tensor, kern: torch.Tensor, hop: int) -> torch.Tensor:  # x (1,1,L) -> (bins, frames)
    y = F.conv1d(x, kern, stride=hop)[0]
    b = y.shape[0] // 2
    return y[:b] ** 2 + y[b:] ** 2


_view_as_real = torch.view_as_real
# The tokenizer keeps its rotary table as complex numbers, which ONNX cannot hold. Store it as (cos, sin) pairs
# instead and make view_as_real a no-op for already-real tensors: same arithmetic, exportable.
torch.view_as_real = lambda t: _view_as_real(t) if t.is_complex() else t


class S3Tok(nn.Module):
    def __init__(self, tok) -> None:
        super().__init__()
        self.tok = tok
        if tok.encoder.freqs_cis.is_complex():
            tok.encoder.freqs_cis = _view_as_real(tok.encoder.freqs_cis).contiguous()
        self.register_buffer("kern", dft(400, tok.window.numpy(), True))
        self.register_buffer("mel", tok._mel_filters)

    def forward(self, wav: torch.Tensor) -> torch.Tensor:
        x = F.pad(wav[:, None], (200, 200), mode="reflect")
        mag = power_spec(x, self.kern, 160)[:, :-1]
        log = torch.clamp(self.mel @ mag, min=1e-10).log10()
        log = torch.maximum(log, log.max() - 8.0)
        mel = ((log + 4.0) / 4.0)[None]
        hidden, _ = self.tok.encoder(mel, torch.tensor([mel.shape[2]]))
        return self.tok.quantizer.encode(hidden)


class CamPlus(nn.Module):
    def __init__(self, cam) -> None:
        super().__init__()
        self.cam = cam
        n = np.arange(400)
        povey = (0.5 - 0.5 * np.cos(2 * np.pi * n / 399)) ** 0.85
        win = np.zeros(512)
        win[:400] = povey
        self.register_buffer("kern", dft(512, win, True))
        self.register_buffer("eye", torch.eye(400)[:, None])  # framing as a convolution
        banks, _ = kaldi.get_mel_banks(80, 512, 16000.0, 20.0, 0.0, 100.0, -500.0, 1.0)
        self.register_buffer("banks", F.pad(banks, (0, 1)))  # (80, 257)

    def forward(self, wav: torch.Tensor) -> torch.Tensor:
        fr = F.conv1d(wav[:, None], self.eye, stride=160)[0]  # (400, frames); float scale, as CAMPPlus feeds kaldi.fbank
        fr = fr - fr.mean(dim=0, keepdim=True)
        fr = torch.cat([fr[:1] - 0.97 * fr[:1], fr[1:] - 0.97 * fr[:-1]], dim=0)
        fr = F.pad(fr, (0, 0, 0, 112))  # 400 -> 512 samples
        y = self.kern[:, 0] @ fr  # (514, frames): windowed real|imag DFT of every frame
        spec = y[:257] ** 2 + y[257:] ** 2
        fb = torch.log(torch.clamp(self.banks @ spec, min=torch.finfo(torch.float32).eps)).T  # (frames, 80)
        fb = fb - fb.mean(dim=0, keepdim=True)
        return self.cam(fb[None])


class VeMel(nn.Module):
    def __init__(self, hp) -> None:
        super().__init__()
        self.register_buffer("kern", dft(400, librosa.filters.get_window("hann", 400, fftbins=True), True))
        self.register_buffer("mel", torch.from_numpy(librosa.filters.mel(sr=16000, n_fft=400, n_mels=40, fmin=0, fmax=8000)))

    def forward(self, wav: torch.Tensor) -> torch.Tensor:
        x = F.pad(wav[:, None], (200, 200), mode="reflect")
        return (self.mel @ power_spec(x, self.kern, 160)).T


class Mel24(nn.Module):
    def __init__(self) -> None:
        super().__init__()
        self.register_buffer("kern", dft(1920, torch.hann_window(1920).numpy(), False))
        self.register_buffer("mel", torch.from_numpy(librosa.filters.mel(sr=24000, n_fft=1920, n_mels=80, fmin=0, fmax=8000)))

    def forward(self, wav: torch.Tensor) -> torch.Tensor:
        x = F.pad(wav[:, None], (720, 720), mode="reflect")
        mag = torch.sqrt(power_spec(x, self.kern, 480) + 1e-9)
        return torch.log(torch.clamp(self.mel @ mag, min=1e-5)).T[None]


class T3CondG(nn.Module):
    def __init__(self, t3) -> None:
        super().__init__()
        self.t3 = t3

    def forward(self, spk: torch.Tensor, prompt: torch.Tensor) -> torch.Tensor:
        return self.t3.prepare_conditioning(T3Cond(speaker_emb=spk, cond_prompt_speech_tokens=prompt,
                                                   emotion_adv=torch.zeros(1, 1, 1)))


class Ve(nn.Module):
    def __init__(self, ve) -> None:
        super().__init__()
        self.ve = ve

    def forward(self, partials: torch.Tensor) -> torch.Tensor:
        return self.ve(partials)


def run(path: Path, feeds: dict) -> list[np.ndarray]:
    s = ort.InferenceSession(str(path), providers=["CPUExecutionProvider"])
    return s.run(None, {k: v.detach().numpy() if torch.is_tensor(v) else v for k, v in feeds.items()})


def export(mod: nn.Module, args: tuple, path: Path, names: list[str], outs: list[str], dyn: dict) -> None:
    with torch.no_grad():
        torch.onnx.export(mod.eval(), args, path, opset_version=17, input_names=names, output_names=outs, dynamic_axes=dyn)


def main(model_dir: Path, out: Path) -> None:
    out.mkdir(parents=True, exist_ok=True)
    m = load(model_dir)
    s3, t3, ve = m.s3gen, m.t3, m.ve
    wav24, _ = librosa.load("ref/me.wav", sr=24000)
    wav24 = wav24[:24000 * 10]
    wav16 = librosa.resample(wav24, orig_sr=24000, target_sr=16000)
    w16 = torch.from_numpy(wav16)[None]
    w24 = torch.from_numpy(wav24)[None]

    # speech tokenizer
    ref_tok, _ = s3.tokenizer.forward([w16[0]])
    export(S3Tok(s3.tokenizer), (w16,), out / "s3tok.onnx", ["wav"], ["tokens"], {"wav": {1: "L"}, "tokens": {1: "T"}})
    got = run(out / "s3tok.onnx", {"wav": w16})[0]
    print(f"s3tok: {100 * (got == ref_tok.numpy()).mean():.1f}% tokens identical ({got.shape[1]} tokens)")

    # CAMPPlus speaker x-vector
    ref_x = s3.speaker_encoder.inference(w16)
    export(CamPlus(s3.speaker_encoder), (w16,), out / "campplus.onnx", ["wav"], ["xvector"], {"wav": {1: "L"}})
    got = run(out / "campplus.onnx", {"wav": w16})[0]
    print(f"campplus: max diff {np.abs(got - ref_x.detach().numpy()).max():.2e}")

    # voice-encoder mel + LSTM
    ref_mel = ve_melspec(wav16, ve.hp).T
    export(VeMel(ve.hp), (w16,), out / "ve_mel.onnx", ["wav"], ["mel"], {"wav": {1: "L"}, "mel": {0: "T"}})
    got = run(out / "ve_mel.onnx", {"wav": w16})[0]
    print(f"ve_mel: max rel diff {np.abs(got - ref_mel).max() / np.abs(ref_mel).max():.2e}")
    parts = torch.from_numpy(ref_mel[:320].reshape(2, 160, 40).copy())
    export(Ve(ve), (parts,), out / "ve.onnx", ["partials"], ["embeds"], {"partials": {0: "N"}, "embeds": {0: "N"}})
    got = run(out / "ve.onnx", {"partials": parts})[0]
    print(f"ve: max diff {np.abs(got - ve(parts).detach().numpy()).max():.2e}")

    # 24 kHz prompt mel
    ref_feat = mel_spectrogram(w24).transpose(1, 2)
    export(Mel24(), (w24,), out / "mel24.onnx", ["wav"], ["feat"], {"wav": {1: "L"}, "feat": {1: "T"}})
    got = run(out / "mel24.onnx", {"wav": w24})[0]
    print(f"mel24: max diff {np.abs(got - ref_feat.numpy()).max():.2e} (shape {got.shape} vs {tuple(ref_feat.shape)})")

    # T3 conditioning
    spk = torch.randn(1, 256)
    pt = ref_tok[:, :375].long()
    with torch.no_grad():
        ref_c = T3CondG(t3)(spk, pt)
    export(T3CondG(t3), (spk, pt), out / "t3_cond.onnx", ["speaker_emb", "prompt_tokens"], ["cond_emb"],
           {"prompt_tokens": {1: "P"}, "cond_emb": {1: "C"}})
    got = run(out / "t3_cond.onnx", {"speaker_emb": spk, "prompt_tokens": pt.numpy()})[0]
    print(f"t3_cond: max diff {np.abs(got - ref_c.numpy()).max():.2e}")

    from onnxruntime.quantization import QuantType, quantize_dynamic
    from onnxruntime.quantization.shape_inference import quant_pre_process
    quant_pre_process(str(out / "s3tok.onnx"), str(out / "s3tok.pre.onnx"), skip_symbolic_shape=True)
    quantize_dynamic(out / "s3tok.pre.onnx", out / "s3tok.int8.onnx", weight_type=QuantType.QInt8,
                     op_types_to_quantize=["MatMul", "Gemm"])
    (out / "s3tok.pre.onnx").unlink()
    got = run(out / "s3tok.int8.onnx", {"wav": w16})[0]
    print(f"s3tok int8: {100 * (got == ref_tok.numpy()).mean():.1f}% tokens identical")


if __name__ == "__main__":
    main(Path(sys.argv[1]), Path(sys.argv[2]))
