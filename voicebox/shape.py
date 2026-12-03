"""Changing how finished speech is delivered: speed, pitch, intonation and whispering. NumPy only; the phone app has the same steps."""
from __future__ import annotations

import numpy as np

SR = 24000
HOP = SR // 100
LO, HI = SR // 420, SR // 65  # shortest and longest pitch period


def pitch(x: np.ndarray) -> np.ndarray:
    """Pitch period in samples for every 10 ms, 0 where there is none."""
    n = len(x) // HOP + 1
    W = 2 * HI
    p = np.pad(x.astype(np.float64), (HI, 3 * HI + HOP))
    out, energy = np.zeros(n), np.zeros(n)
    size = 2048
    for i in range(n):
        at = i * HOP
        a, b = p[at: at + W], p[at: at + W + HI]
        energy[i] = (a ** 2).mean()
        if energy[i] < 1e-7:
            continue
        r = np.fft.irfft(np.conj(np.fft.rfft(a, size)) * np.fft.rfft(b, size))[: HI + 1]
        c = np.concatenate([[0], np.cumsum(b ** 2)])
        e = c[W: W + HI + 1] - c[: HI + 1]
        nc = r / np.sqrt((a ** 2).sum() * e + 1e-12)
        best = nc[LO:].max()
        if best < 0.6:
            continue
        k = next(k for k in range(LO, HI) if nc[k] >= 0.88 * best and nc[k] >= nc[k - 1] and nc[k] >= nc[k + 1]) if any(
            nc[k] >= 0.88 * best and nc[k] >= nc[k - 1] and nc[k] >= nc[k + 1] for k in range(LO, HI)) else 0
        out[i] = k
    out[energy < energy.max() * 1e-4] = 0
    v = out[out > 0]
    if not v.size:
        return out
    m = np.median(v)
    out[(out > m * 1.9) | (out < m / 2.2)] = 0
    for i in np.nonzero(out)[0]:  # lone wrong octaves
        near = out[max(0, i - 2): i + 3]
        out[i] = np.median(near[near > 0])
    for i in range(1, n - 1):  # single gaps and single islands
        if out[i] == 0 and out[i - 1] and out[i + 1]:
            out[i] = (out[i - 1] + out[i + 1]) / 2
        elif out[i] and not out[i - 1] and not out[i + 1]:
            out[i] = 0
    return out


def shape(x: np.ndarray, speed: float = 1.0, semitones: float = 0.0, spread: float = 1.0, shake: float = 0.0) -> np.ndarray:
    """Pitch-synchronous overlap-add. spread > 1 widens the ups and downs of the voice, < 1 flattens them, shake trembles."""
    if (abs(speed - 1) < 0.01 and abs(semitones) < 0.05 and abs(spread - 1) < 0.01 and not shake) or len(x) < SR // 5:
        return x
    T = pitch(x)
    voiced = T[T > 0]
    med = float(np.exp(np.log(voiced).mean())) if voiced.size else 200.0
    at = lambda t: T[min(len(T) - 1, int(t) // HOP)]
    marks, per, voc = [], [], []  # grain centres in the input
    t, last = 0.0, 0.0
    while t < len(x):
        k = at(t)
        if k:
            if last:  # line up with the previous grain
                a, w = int(marks[-1]), int(k)
                lo, hi = int(t - 0.25 * k), int(t + 0.25 * k)
                if a - w // 2 >= 0 and lo - w // 2 >= 0 and hi + w // 2 + 1 < len(x):
                    ref = x[a - w // 2: a + w // 2]
                    s = np.lib.stride_tricks.sliding_window_view(x[lo - w // 2: hi + w // 2], len(ref))
                    t = lo + int(np.argmax(s @ ref / np.sqrt((s ** 2).sum(1) + 1e-9)))
            else:
                lo, hi = int(max(0, t)), int(min(len(x), t + k))
                if hi > lo:
                    t = lo + int(np.argmax(np.abs(x[lo:hi])))
            step, last = float(k), float(k)
        else:
            step, last = HOP / 2, 0.0
        if marks and t <= marks[-1]:
            t = marks[-1] + step
            if t >= len(x):
                break
        marks.append(t)
        per.append(step)
        voc.append(bool(k))
        t += step
    marks, per = np.array(marks), np.array(per)
    total = int(len(x) / speed)
    out, norm = np.zeros(total + 2 * HI), np.zeros(total + 2 * HI)
    u, prev, flip = 0.0, -1, False
    while u < total:
        i = int(np.argmin(np.abs(marks - u * speed)))
        step = per[i]
        half = int(step)
        if voc[i]:
            ratio = 2 ** ((semitones + shake * np.sin(2 * np.pi * 5.8 * u / SR)) / 12) * (med / per[i]) ** (spread - 1)
            step = per[i] / min(max(ratio, 0.55), 1.8)
        else:
            half = HOP
        c = int(marks[i])
        g = np.zeros(2 * half)
        a, b = max(0, c - half), min(len(x), c + half)
        g[a - c + half: b - c + half] = x[a:b]
        flip = not flip if i == prev and not voc[i] else False  # a repeated hiss must not buzz
        if flip:
            g = g[::-1]
        w = 0.5 - 0.5 * np.cos(np.pi * (np.arange(2 * half) + 0.5) / half)
        o = int(u) - half
        s = max(0, -o)
        out[o + s: o + 2 * half] += (g * w)[s:]
        norm[o + s: o + 2 * half] += w[s:]
        prev = i
        u += step
    return (out / np.maximum(norm, 0.35))[:total].astype(np.float32)


def whisper(x: np.ndarray, seed: int = 1) -> np.ndarray:
    """Speech with the buzz of the vocal cords replaced by breath: spectral envelope kept, noise as the source."""
    N, H = 1024, 256
    rng = np.random.default_rng(seed)
    win = np.sqrt(0.5 - 0.5 * np.cos(2 * np.pi * np.arange(N) / N))
    n = len(x)
    p = np.pad(x.astype(np.float64), (N, N + H))
    noise = rng.standard_normal(len(p))
    out = np.zeros(len(p))
    f = np.fft.rfftfreq(N, 1 / SR)
    tilt = np.clip(f / 700, 0.12, 1) * 10 ** (np.clip((f - 1000) / 5000, 0, 1) * 9 / 20)  # no voicing bar, more air
    for i in range(0, len(p) - N, H):
        X = np.abs(np.fft.rfft(p[i: i + N] * win)) + 1e-7
        c = np.fft.irfft(np.log(X))
        c[48: N - 47] = 0
        env = np.exp(np.fft.rfft(c).real)
        Z = np.fft.rfft(noise[i: i + N] * win)
        out[i: i + N] += np.fft.irfft(Z / np.sqrt(N / 2) * env * tilt) * win
    y = out[N: N + n] / 2
    return (y * np.sqrt((x.astype(np.float64) ** 2).mean() / ((y ** 2).mean() + 1e-12))).astype(np.float32)
