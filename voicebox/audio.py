"""Reading, cleaning and finishing audio. NumPy only, plus soundfile for file formats (ffmpeg if a format needs it)."""
from __future__ import annotations

import io
import shutil
import subprocess
from dataclasses import dataclass
from pathlib import Path

import numpy as np

SR = 24000


def read(path: str | Path) -> tuple[np.ndarray, int]:
    """Mono float audio and its sample rate, from any format soundfile or ffmpeg can open."""
    import soundfile as sf
    try:
        x, sr = sf.read(str(path), dtype="float32", always_2d=True)
    except Exception:
        if not Path(path).exists():
            raise FileNotFoundError(f"No such file: {path}")
        if not shutil.which("ffmpeg"):
            raise ValueError(f"Cannot open {path}. Convert it to WAV, or install ffmpeg.")
        raw = subprocess.run(["ffmpeg", "-v", "error", "-i", str(path), "-t", "90", "-f", "wav", "-ac", "1", "-"], capture_output=True, check=True).stdout
        x, sr = sf.read(io.BytesIO(raw), dtype="float32", always_2d=True)
    return x.mean(1)[: 90 * sr], sr


def resample(x: np.ndarray, sr_in: int, sr_out: int, half: int = 32) -> np.ndarray:
    """Windowed sinc (Kaiser, beta 8.6), low-pass at 0.95 of the lower Nyquist. Same as the phone app."""
    if sr_in == sr_out:
        return x.astype(np.float32)
    ratio = sr_out / sr_in
    cutoff = 0.95 * min(1.0, ratio)
    t = np.arange(int(np.floor(len(x) * ratio))) / ratio
    base = np.floor(t).astype(np.int64)
    out = np.zeros(len(t))
    for k in range(-half + 1, half + 1):
        idx = base + k
        d = t - idx
        w = cutoff * np.sinc(cutoff * d) * np.i0(8.6 * np.sqrt(np.clip(1 - (d / half) ** 2, 0, None))) / np.i0(8.6)
        ok = (idx >= 0) & (idx < len(x))
        out[ok] += x[idx[ok]] * w[ok]
    return out.astype(np.float32)


def biquad(x, b, a):
    y = np.empty(len(x))
    b0, b1, b2 = (v / a[0] for v in b)
    a1, a2 = a[1] / a[0], a[2] / a[0]
    x1 = x2 = y1 = y2 = 0.0
    for i, v in enumerate(x.tolist()):
        o = b0 * v + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2, x1, y2, y1 = x1, v, y1, o
        y[i] = o
    return y


def _shelf(sr, fc, db, high, q=None):
    A, w = 10 ** (db / 40), 2 * np.pi * fc / sr
    c, s, h = np.cos(w), np.sin(w), -1 if high else 1
    r = 2 * np.sqrt(A) * (s / (2 * q) if q else s / 2 * np.sqrt(2))
    return ((A * ((A + 1) - h * (A - 1) * c + r), h * 2 * A * ((A - 1) - h * (A + 1) * c), A * ((A + 1) - h * (A - 1) * c - r)),
            ((A + 1) + h * (A - 1) * c + r, -h * 2 * ((A - 1) + h * (A + 1) * c), (A + 1) + h * (A - 1) * c - r))


def _highpass(sr, fc, q):
    w = 2 * np.pi * fc / sr
    c, al = np.cos(w), np.sin(w) / (2 * q)
    return ((1 + c) / 2, -(1 + c), (1 + c) / 2), (1 + al, -2 * c, 1 - al)


def loudness(x: np.ndarray, sr: int) -> float:
    """Integrated loudness in LUFS (BS.1770 gating, mono)."""
    y = biquad(biquad(x, *_shelf(sr, 1500.0, 4.0, True, 1 / np.sqrt(2))), *_highpass(sr, 38.0, 0.5))
    blk, step = int(0.4 * sr), int(0.1 * sr)
    if len(y) < blk:
        return -np.inf
    z = np.array([np.mean(y[i * step: i * step + blk] ** 2) for i in range(int(round((len(y) - blk) / step)) + 1)])
    with np.errstate(divide="ignore"):
        lj = -0.691 + 10 * np.log10(z)
    g = z[lj >= -70]
    if not g.size:
        return -np.inf
    g = z[(lj >= -70) & (lj > -0.691 + 10 * np.log10(g.mean()) - 10)]
    return float(-0.691 + 10 * np.log10(g.mean()))


def trim(x: np.ndarray, top_db: float = 20, frame: int = 2048, hop: int = 512) -> np.ndarray:
    p = np.pad(x, frame // 2)
    ms = np.array([np.mean(p[i * hop: i * hop + frame] ** 2) for i in range(1 + (len(p) - frame) // hop)])
    db = 10 * np.log10(np.maximum(ms, 1e-10)) - 10 * np.log10(max(ms.max(), 1e-10))
    nz = np.nonzero(db > -top_db)[0]
    return x[nz[0] * hop: min(len(x), (nz[-1] + 1) * hop)]


def squeeze(x: np.ndarray, sr: int) -> np.ndarray:
    """Shorten silent gaps to a quarter second: long gaps in a sample teach the voice to stall."""
    h = sr // 50
    n = len(x) // h
    if n == 0:
        return x
    db = 10 * np.log10((x[: n * h].reshape(n, h).astype(np.float64) ** 2).mean(1) + 1e-12)
    quiet = db < np.sort(db)[(n - 1) * 95 // 100] - 35
    out, run = [], 0
    for i in range(n):
        run = run + 1 if quiet[i] else 0
        if run <= 12:
            out.append(x[i * h: (i + 1) * h])
    return np.concatenate(out)


class Denoiser:
    """DPDFNet-2 48 kHz noise remover (Apache-2.0, Ceva). 24 kHz in and out."""
    N, H = 960, 480

    def __init__(self, session):
        self.s = session
        m = session.get_modelmeta().custom_metadata_map
        self.init = np.zeros(int(m["state_size"]), np.float32)
        e, s = (np.array(m[k].split(","), np.float32) for k in ("erb_norm_init", "spec_norm_init"))
        k = int(m["erb_norm_state_size"])
        self.init[: len(e)], self.init[k: k + len(s)] = e, s
        self.win = np.sin(np.pi / 2 * np.sin(np.pi * (np.arange(self.N) + 0.5) / self.N) ** 2).astype(np.float32)

    def __call__(self, x24: np.ndarray, strength: float = 1.0) -> np.ndarray:
        if strength <= 0 or not len(x24):
            return x24
        N, H = self.N, self.H
        x = resample(x24, SR, 48000)
        n0 = len(x)
        x = np.pad(x, (N // 2, N // 2 + 5 * H))
        st, out, past = self.init, np.zeros(len(x) + N), []
        for i in range((len(x) - N) // H + 1):
            X = np.fft.rfft(x[i * H: i * H + N] * self.win)
            past.append(X)
            y, st = self.s.run(None, {"spec": np.stack([X.real, X.imag], -1)[None, None].astype(np.float32), "state_in": st})
            if i >= 4:  # the network answers four frames late
                Y = strength * (y[0, 0, :, 0] + 1j * y[0, 0, :, 1]) + (1 - strength) * past[i - 4]
                out[(i - 4) * H: (i - 4) * H + N] += np.fft.irfft(Y) * self.win
        return resample(out[N // 2: N // 2 + n0].astype(np.float32), 48000, SR)[: len(x24)]


def stretch(x: np.ndarray, speed: float, sr: int = SR) -> np.ndarray:
    """Change speed without changing pitch (WSOLA)."""
    if abs(speed - 1) < 0.01 or len(x) < sr // 4:
        return x
    n = sr * 30 // 1000 // 2 * 2
    hop, seek, total = n // 2, sr * 8 // 1000, int(len(x) / speed)
    out, win, at, prev = np.zeros(total + n), 0.5 - 0.5 * np.cos(2 * np.pi * np.arange(n) / n), 0, 0
    while at < total:
        want = pos = int(at * speed)
        if at and prev + 2 * hop < len(x):
            ref = x[prev + hop: prev + 2 * hop]
            lo, hi = max(0, want - seek), min(len(x) - hop - 1, want + seek)
            if hi >= lo:
                w = np.lib.stride_tricks.sliding_window_view(x[lo: hi + hop], hop)
                pos = lo + int(np.argmax(w @ ref / np.sqrt((w ** 2).sum(1) + 1e-9)))
        seg = x[pos: pos + n]
        out[at: at + len(seg)] += seg * win[: len(seg)]
        prev, at = pos, at + hop
    return out[:total].astype(np.float32)


@dataclass
class Tone:
    """Sound settings; the defaults match the phone app."""
    noise: int = 70
    clarity: int = 35
    bass: int = 0
    bright: int = 20
    speed: float = 1.0
    loudness: int = -16

    def __post_init__(self):
        for name, lo, hi in (("noise", 0, 100), ("clarity", 0, 100), ("bass", -100, 100), ("bright", -100, 100), ("speed", 0.6, 1.6), ("loudness", -28, -10)):
            if not lo <= getattr(self, name) <= hi:
                raise ValueError(f"{name} must be from {lo} to {hi}")


def finish(x: np.ndarray, tone: Tone, denoiser: Denoiser | None, keep=()) -> np.ndarray:
    """Noise removal, tone, speed and loudness, in that order. keep: stretches (laughs, whispers) that are breath, not noise."""
    if denoiser:
        y = np.array(denoiser(x, tone.noise / 100), np.float32)
        for a, b in keep:
            y[a:b] = x[a:b][: len(y[a:b])]
        x = y
    x = biquad(x, *_highpass(SR, 60.0, 1 / np.sqrt(2)))
    if tone.bass:
        x = biquad(x, *_shelf(SR, 180.0, tone.bass * 0.08, False))
    if tone.clarity:
        A, w = 10 ** (tone.clarity * 0.06 / 40), 2 * np.pi * 3200 / SR
        c, al = np.cos(w), np.sin(w) / 1.8
        x = biquad(x, (1 + al * A, -2 * c, 1 - al * A), (1 + al / A, -2 * c, 1 - al / A))
    if tone.bright:
        x = biquad(x, *_shelf(SR, 6500.0, tone.bright * 0.08, True))
    x = stretch(x, tone.speed)
    lu = loudness(x, SR)
    if np.isfinite(lu):
        x = x * 10 ** (np.clip(tone.loudness - lu, -12, 24) / 20)
    a = np.abs(x)
    return np.where(a <= 0.7, x, np.sign(x) * (0.7 + 0.28 * np.tanh((a - 0.7) / 0.28))).astype(np.float32)
