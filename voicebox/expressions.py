"""Tags in square brackets: pauses, human sounds, sound effects, and how the words after a tag are delivered."""
from __future__ import annotations

import re
from dataclasses import dataclass
from functools import lru_cache

import numpy as np

from .audio import stretch
from .packs import DATA
from .shape import SR, shape, whisper

TAG = re.compile(r"\[([A-Za-z][A-Za-z ,'’-]*)]")
PLAIN = ("normal", "normally", "neutral", "plain")
HOW_MUCH = {"very": 1.5, "extremely": 1.7, "strongly": 1.5, "really": 1.4, "slightly": 0.55, "a little": 0.55, "a bit": 0.55}


@dataclass(frozen=True)
class Style:
    """speed 1 = as spoken, semis = pitch in semitones, spread = width of the intonation, gain in dB, breath 0..1, shake in semitones."""
    speed: float = 1.0
    semis: float = 0.0
    spread: float = 1.0
    gain: float = 0.0
    breath: float = 0.0
    shake: float = 0.0
    tag: str = ""

    def times(self, k: float) -> "Style":
        return Style(self.speed ** k, self.semis * k, self.spread ** k if self.spread else 0.0, self.gain * k, min(1, self.breath * k) if self.breath < 1 else 1.0, self.shake * k, self.tag)

    def plus(self, o: "Style") -> "Style":
        return Style(min(1.6, max(0.5, self.speed * o.speed)), min(6, max(-5, self.semis + o.semis)), min(2.6, self.spread * o.spread), min(8, max(-8, self.gain + o.gain)),
                     max(self.breath, o.breath), max(self.shake, o.shake), self.tag or o.tag)

    def apply(self, x: np.ndarray) -> np.ndarray:
        only_speed = not self.semis and self.spread == 1 and not self.shake
        y = stretch(x, self.speed) if only_speed else shape(x, self.speed, self.semis, self.spread, self.shake)
        if self.breath:
            w = whisper(y)
            y = w if self.breath >= 1 else (y * (1 - 0.6 * self.breath) + w * self.breath * 0.8).astype(np.float32)
        return y * 10 ** (self.gain / 20)


@lru_cache(None)
def table() -> dict[str, tuple[str, str, object]]:
    """Every name and other spelling -> (kind, name, value)."""
    out = {}
    for line in (DATA / "expressions.tsv").read_text(encoding="utf-8").splitlines():
        kind, name, _, value, also, tag = line.split("\t")
        v = Style(*map(float, value.split()), tag) if kind == "style" else float(value)
        for n in [name] + [a for a in also.split(",") if a]:
            out[n] = (kind, name, v)
    return out


def groups() -> dict[str, list[str]]:
    out: dict[str, list[str]] = {}
    for line in (DATA / "expressions.tsv").read_text(encoding="utf-8").splitlines():
        out.setdefault(line.split("\t")[2], []).append(line.split("\t")[1])
    return out


def find(tag: str) -> list[tuple[str, str, object]] | None:
    """What a tag means; several styles may be joined with commas. None when it is not known."""
    t = " ".join(tag.lower().replace("’", "'").strip("[] ").split())
    if t in PLAIN:
        return [("style", "normal", Style())]
    one = table().get(t)
    if one:
        return [one]
    for word, k in HOW_MUCH.items():
        if t.startswith(word + " "):
            got = find(t[len(word) + 1:])
            return got and [(kind, n, v.times(k) if kind == "style" else v) for kind, n, v in got]
    if "," in t:
        got = [g for p in t.split(",") for g in (find(p) or [])]
        return got or None
    return None


def segments(text: str, base: Style = Style()) -> tuple[list[tuple[str, object]], list[str]]:
    """[("say", (words, Style)), ("pause", seconds), ("sound", (name, dB))], and the tags that mean nothing here.

    A style lasts until the next style, [normal], or a new line."""
    out: list[tuple[str, object]] = []
    unknown = []

    def drop(m):
        if find(m[1]) is None:
            unknown.append(m[0])
            return " "
        return m[0]

    for para in text.split("\n"):
        style, at, para = base, 0, TAG.sub(drop, para)
        for m in [*TAG.finditer(para), None]:
            words = para[at: m.start() if m else len(para)].strip()
            if re.search(r"\w", words):
                if out and out[-1][0] == "say" and out[-1][1][1] == style:
                    words = out.pop()[1][0] + "\n" + words
                out.append(("say", (words, style)))
            if not m:
                break
            at = m.end()
            got = find(m[1])
            styles = [v for kind, _, v in got if kind == "style"]
            if styles:
                style = styles[0]
                for s in styles[1:]:
                    style = style.plus(s)
            out += [(kind, v if kind == "pause" else (n, v)) for kind, n, v in got if kind != "style"]
    return out, unknown


def level(x: np.ndarray) -> float:
    """RMS of the parts that are actually sounding."""
    n = len(x) // 480
    if not n:
        return 1e-4
    p = (x[: n * 480].reshape(n, 480).astype(np.float64) ** 2).mean(1)
    return float(np.sqrt(p[p > p.max() * 0.01].mean())) if p.max() > 0 else 1e-4


def trim(x: np.ndarray, pad: int = SR // 50) -> np.ndarray:
    """Without the silence at both ends."""
    n = len(x) // 240
    if not n:
        return x
    e = (x[: n * 240].reshape(n, 240) ** 2).mean(1)
    on = np.nonzero(e > e.max() * 1e-4)[0]
    return x[max(0, on[0] * 240 - pad): (on[-1] + 1) * 240 + pad] if on.size else x


def fit(x: np.ndarray, speech: float, db: float) -> np.ndarray:
    """A sound at its loudness beside the speech, without letting a bang pass the peak of a voice."""
    y = x * (speech * 10 ** (db / 20) / level(x))
    top = speech * 8
    a = np.abs(y)
    return np.where(a <= top, y, np.sign(y) * top * (1 + 0.2 * np.tanh((a - top) / top))).astype(np.float32)
