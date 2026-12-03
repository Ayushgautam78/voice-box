"""The speaking and cloning engine: ONNX Runtime and NumPy, the same steps as the phone app."""
from __future__ import annotations

import json
import os
import re
import struct
import threading
import time
from pathlib import Path

import numpy as np

from . import audio, expressions, packs
from .audio import SR, Tone
from .expressions import TAG, Style
from .hindi import ids as hindi_ids, phonemes
from .shape import pitch, shape
from .words import errors, words

START, STOP, N_SPEECH, SIL, UP = 6561, 6562, 6561, 4299, 480
MAX_PAUSE = 12  # silent tokens in a row (about half a second); unlimited, the model can stall in a pause
PUNC = [("…", ", "), (":", ","), ("—", "-"), ("–", "-"), (" ,", ","), ("“", '"'), ("”", '"'), ("‘", "'"), ("’", "'")]


class Problem(ValueError):
    """Something the caller can fix: wrong voice, wrong script, empty text."""


def punc_norm(text: str) -> str:
    if text[0].islower():
        text = text[0].upper() + text[1:]
    text = " ".join(text.split())
    for a, b in PUNC:
        text = text.replace(a, b)
    text = text.rstrip(" ")
    return text if text.endswith((".", "!", "?", "-", ",")) else text + "."


class Natural:
    """The larger talking engine (Chatterbox Turbo, 8-bit). Sentences are spoken in groups, with real pauses between them."""
    CHUNK, MAX_PAUSE, TEMPERATURE = 220, 20, 0.9

    @staticmethod
    def pause(line: str, calm: int) -> float:
        """Seconds after a group: people stop longer after a long thought or a question."""
        base = {"?": 0.55, "!": 0.4}.get(line.rstrip()[-1:], 0.42 + 0.25 * (len(line) > 90))
        return base * (0.8 + 0.7 * calm / 100)

    @staticmethod
    def speed(calm: int) -> float:
        return 1 - 0.12 * calm / 100


def chunks(text: str, limit: int = 160) -> list[str]:
    """Split at sentence ends; a sentence is only cut when it alone is over 220 characters."""
    pieces = []
    for s in re.split(r"(?<=[.!?।])\s+|\n+", text.strip()):
        s = s.strip()
        while len(s) > 220:
            cut = s.rfind(", ", 0, 182)
            cut = cut + 1 if cut > 60 else max(s.rfind(" ", 0, 181), 0) or 180
            pieces.append(s[:cut].strip())
            s = s[cut:].strip()
        if s:
            pieces.append(s)
    out: list[str] = []
    for p in pieces:
        if out and len(out[-1]) + 1 + len(p) <= limit:
            out[-1] += " " + p
        else:
            out.append(p)
    return out


def sample(logits, prev, rng, temperature, top_k=1000, top_p=0.95, rep=1.2) -> int:
    x = logits.astype(np.float64) / temperature
    if top_k < x.size:
        x[x < np.partition(x, -top_k)[-top_k]] = -np.inf
    order = np.argsort(x)
    p = np.exp(x[order] - x[order][-1])
    drop = np.cumsum(p / p.sum()) <= 1 - top_p
    drop[-1] = False
    x[order[drop]] = -np.inf
    idx = np.fromiter(prev, int)
    x[idx] = np.where(x[idx] < 0, x[idx] * rep, x[idx] / rep)
    p = np.exp(x - x.max())
    return int(rng.choice(p.size, p=p / p.sum()))


class VoiceBox:
    """vb = VoiceBox(); wav = vb.speak("Hello", "aarav")  ->  float32 audio at 24 kHz"""

    def __init__(self, quiet: bool = False, threads: int | None = None):
        self.quiet = quiet
        self.threads = threads or min(6, max(2, (os.cpu_count() or 4) // 2))
        self._s: dict = {}
        self._profiles: dict = {}
        self._lock = threading.RLock()  # one engine: callers take turns

    # ------------------------------------------------------------ models

    def _session(self, name: str, pid: str):
        if name not in self._s:
            import onnxruntime as ort
            d = packs.ensure(pid, self.quiet)
            o = ort.SessionOptions()
            o.intra_op_num_threads = self.threads
            o.enable_cpu_mem_arena = False
            o.log_severity_level = 3
            self._s[name] = ort.InferenceSession(str(d / name), o, providers=["CPUExecutionProvider"])
        return self._s[name]

    def _run(self, name, pid, **feeds):
        return self._session(name, pid).run(None, feeds)

    @property
    def denoiser(self):
        if "denoiser" not in self._s:
            self._s["denoiser"] = audio.Denoiser(self._session("denoise.onnx", "core"))
        return self._s["denoiser"]

    @property
    def tok(self):
        if "tok" not in self._s:
            from tokenizers import Tokenizer
            self._s["tok"] = Tokenizer.from_file(str(packs.DATA / "tokenizer.json"))
        return self._s["tok"]

    # ------------------------------------------------------------ voices

    @staticmethod
    def voices() -> list[dict]:
        out = []
        for f in sorted((packs.home() / "voices").glob("*/voice.json")):
            out.append({**json.loads(f.read_text(encoding="utf-8")), "id": f.parent.name, "group": "Yours"})
        for line in (packs.DATA / "voices" / "index.jsonl").read_text(encoding="utf-8").splitlines():
            if line.strip():
                out.append(json.loads(line))
        return out

    def find(self, name: str) -> dict:
        vs = self.voices()
        v = next((v for v in vs if v["id"] == name), None) or next((v for v in vs if v["name"].lower() == name.lower()), None)
        if not v:
            raise Problem(f'No voice called "{name}". Run: voicebox voices')
        return v

    def _voice_bin(self, v: dict, natural: bool = False) -> dict:
        p = (packs.home() / "voices" if v.get("group") == "Yours" else packs.DATA / "voices") / v["id"] / "voice.bin"
        b = p.read_bytes()
        if b[:4] != b"VBV1":
            raise Problem(f"{p} is not a voice file")
        nt, np_, nf = struct.unpack("<3i", b[4:16])
        at = 16

        def take(dt, n):
            nonlocal at
            a = np.frombuffer(b, dt, n, at)
            at += a.nbytes
            return a
        spk, xv, t3, pt, ft = take("<f4", 256), take("<f4", 192), take("<i2", nt), take("<i2", np_), take("<f2", nf * 80)
        spk, t3 = spk[None].astype(np.float32), t3[None].astype(np.int64)
        if natural:
            cond = self._run("nat_cond.fp16.onnx", "natural", speaker_emb=spk, prompt_tokens=t3)[0]
        else:
            cond = self._run("t3_cond.fp16.onnx", "core", speaker_emb=spk, prompt_tokens=t3)[0]
        return {"cond": cond, "prompt": pt[None].astype(np.int64), "feat": ft.reshape(1, nf, 80).astype(np.float32), "xv": xv[None].astype(np.float32)}

    def clone(self, path: str, name: str) -> dict:
        """Make a voice from a recording. Only use your own voice, or one you have clear permission to use."""
        with self._lock:
            x, sr = audio.read(path)
            x = audio.resample(x[: 45 * sr], sr, SR)
            x = audio.squeeze(audio.trim(self.denoiser(x, 1.0), 40), SR)
            if len(x) < 5 * SR:
                raise Problem(f"Only {len(x) / SR:.1f} s of speech found; at least 5 s is needed, 10 to 20 s is best.")
            lu = audio.loudness(x, SR)
            if np.isfinite(lu):
                x = (x * 10 ** ((-27 - lu) / 20)).astype(np.float32)
            w16, d24 = audio.resample(x, SR, 16000), x[: 10 * SR]
            d16 = audio.resample(d24, SR, 16000)
            feat = self._run("mel24.fp16.onnx", "clone", wav=d24[None])[0]
            xv = self._run("campplus.fp16.onnx", "clone", wav=d16[None])[0]
            pt = self._run("s3tok.fp16.onnx", "clone", wav=d16[None])[0][:, : feat.shape[1] // 2]
            t3 = self._run("s3tok.fp16.onnx", "clone", wav=w16[None, : 15 * 16000])[0][:, :375]
            mel = self._run("ve_mel.onnx", "clone", wav=audio.trim(w16)[None])[0]
            step, win = 77, 160
            n, rem = divmod(max(len(mel) - win + step, 0), step)
            if n == 0 or (rem + win - step) / win >= 0.8:
                n += 1
            need = win + step * (n - 1)
            if need > len(mel):
                mel = np.concatenate([mel, np.zeros((need - len(mel), 40), mel.dtype)])
            e = self._run("ve.onnx", "clone", partials=np.stack([mel[i * step: i * step + win] for i in range(n)]))[0].mean(0)
            spk = (e / np.linalg.norm(e)).astype("<f4")
            vid = "my_" + (re.sub(r"[^a-z0-9]+", "_", name.lower()).strip("_") or "voice")
            d = packs.home() / "voices" / vid
            if d.exists():
                raise Problem(f'You already have a voice called "{name}". Choose another name, or run: voicebox delete {vid}')
            d.mkdir(parents=True)
            (d / "voice.bin").write_bytes(b"VBV1" + struct.pack("<3i", t3.shape[1], pt.shape[1], feat.shape[1]) + spk.tobytes()
                                          + xv.astype("<f4").tobytes() + t3.astype("<i2").tobytes() + pt.astype("<i2").tobytes() + feat.astype("<f2").tobytes())
            (d / "voice.json").write_text(json.dumps({"name": name, "about": "Cloned voice"}), encoding="utf-8")
            return self.find(vid)

    # ------------------------------------------------------------ speaking

    def problem(self, v: dict, text: str) -> str | None:
        if not text.strip():
            return "There is no text."
        if re.search(r"[ঀ-෿]", text):
            return "Only English and Hindi can be spoken for now."
        hi = bool(re.search(r"[ऀ-ॿ]", text))
        if v.get("hindi"):
            if not hi:
                return f"{v['name']} reads Hindi script. Write in हिन्दी, or choose an English voice."
            if re.search(r"[A-Za-z]", TAG.sub("", text)):
                return f"{v['name']} reads Hindi script only. Write English words in Hindi letters too."
        elif hi:
            return f"{v['name']} reads English. For हिन्दी, choose a Hindi voice."
        elif not words(TAG.sub(" ", text)):
            return "There are no words to say."
        return None

    def _tokens(self, ids, cond, rng, temperature, tell, natural=False):
        pre, pid, step, layers, heads, limit = ("nat", "natural", "nat_step.q8.onnx", 24, 16, Natural.MAX_PAUSE) if natural else ("t3", "core", "t3_step.fp16.onnx", 12, 12, MAX_PAUSE)
        emb = lambda kind, a: self._run(f"{pre}_embed_{kind}.onnx", pid, ids=np.array(a, np.int64))[0]
        if "silent" not in self._s:
            self._s["silent"] = np.array((packs.DATA / "silent_tokens.txt").read_text().split(), int)
        silent = self._s["silent"]
        sset = set(silent.tolist())
        x = np.concatenate([cond, emb("text", [ids]), emb("speech", [[START]])], 1).astype(np.float32)
        pk = pv = np.zeros((layers, 1, heads, 0, 64), np.float32)
        out, prev, pause = [], {START}, 0
        for _ in range(min(1000, 14 * len(ids) + 40)):
            lg, pk, pv = self._run(step, pid, inputs_embeds=x, past_k=pk, past_v=pv)
            logits = lg[0]
            if pause >= limit:
                logits[silent] = -1e9
            t = sample(logits, prev, rng, temperature)
            if t == STOP:
                return out, True
            pause = pause + 1 if t in sset else 0
            out.append(t)
            prev.add(t)
            tell(len(out) / (9 * len(ids)))
            x = emb("speech", [[t]])
        return out, False

    def _render(self, speech, p, rng):
        toks = np.concatenate([p["prompt"], np.array([speech + [SIL] * 3], np.int64)], 1)
        mel = self._run("flow.fp16.onnx", "core", tokens=toks, prompt_feat=p["feat"], xvector=p["xv"], noise=rng.standard_normal((1, 80, 2 * toks.shape[1]), dtype=np.float32))[0]
        phase = rng.uniform(-np.pi, np.pi, (1, 9, 1)).astype(np.float32)
        phase[:, 0] = 0
        w = self._run("hift.fp16.onnx", "core", mel=mel, phase=phase, noise=rng.standard_normal((1, 9, mel.shape[2] * UP), dtype=np.float32))[0][0]
        n = SR // 50
        fade = np.zeros(2 * n, np.float32)
        fade[n:] = (np.cos(np.linspace(np.pi, 0, n)) + 1) / 2
        w[: 2 * n] *= fade[: len(w[: 2 * n])]
        return w

    def transcribe(self, x24: np.ndarray) -> str:
        """English speech to text (Whisper base.en, MIT)."""
        w = audio.resample(x24, SR, 16000)
        w = np.pad(w, (0, max(0, 480000 - len(w))))[:480000]
        h = self._run("asr_enc.fp16.onnx", "check", wav=w[None].astype(np.float32))[0]
        if "vocab" not in self._s:
            self._s["vocab"] = (packs.DATA / "bpe_vocab.txt").read_text(encoding="utf-8").split("\n")
        ids = [50257, 50362]
        while len(ids) < 110:
            l = self._run("asr_dec.fp16.onnx", "check", ids=np.array([ids], np.int64), hidden=h)[0][0][:50257]
            if len(ids) == 2:
                l[50256] = -1e9
            t = int(l.argmax())
            if t == 50256:
                break
            ids.append(t)
        return "".join(self._s["vocab"][i] for i in ids[2:]).replace("Ġ", " ").strip()

    def speak(self, text: str, voice: str = "aarav", expression: str = "", tone: Tone | None = None, check: bool = True,
              pause_ms: int | None = None, progress=lambda percent, stage: None, natural: bool = False, calm: int = 40) -> np.ndarray:
        """Text to finished 24 kHz audio. Raises Problem when the voice cannot read the text.

        natural: talk instead of read, with the larger engine (English voices). calm 0..100: longer pauses, slower."""
        if not 0 <= calm <= 100:
            raise Problem("calm must be 0 to 100")
        v = self.find(voice)
        if why := self.problem(v, text):
            raise Problem(why)
        base = Style()
        if expression:
            got = expressions.find(expression)
            if got is None:
                raise Problem(f'Unknown expression "{expression}". See: voicebox expressions')
            for kind, n, x in got:
                if kind == "style":
                    base = base.plus(x)
                else:  # a sound or pause opens the speech
                    text = f"[{n}] {text}"
        tone = tone or Tone()
        with self._lock:
            progress(1, "Getting ready")
            natural = natural and not v.get("hindi")
            segs, self.last_ignored = expressions.segments(text, base)
            parts, where = [], []  # every chunk of words, and the segment it belongs to
            for i, (kind, x) in enumerate(segs):
                if kind == "say":
                    c = chunks(x[0], Natural.CHUNK if natural else 160)
                    parts += [f"[{x[1].tag}] {p}" if x[1].tag and not v.get("hindi") else p for p in c]
                    where += [i] * len(c)
            wavs = self._hindi(v, parts, progress) if v.get("hindi") else self._english(v, parts, check, progress, natural)
            raw, keep = self._assemble(v, segs, parts, where, wavs, pause_ms, natural, calm, progress)
            progress(92, "Removing noise")
            out = audio.finish(raw, tone, self.denoiser if tone.noise else None, keep)
            progress(100, "Done")
            return out

    def _sound(self, v, name, high, hz=0.0):
        """A human sound in the voice itself where it survives the change of voice, else the recording."""
        d = packs.DATA / "sounds"
        if "sounds" not in self._s:
            import soundfile as sf
            self._s["sounds"] = {f.stem: sf.read(str(f), dtype="float32")[0] for f in d.glob("*.wav")}
            self._s["sound_how"] = {n: (t.split(), [float(z) for z in how.split()]) for n, t, how in (l.split("\t") for l in (d / "tokens.tsv").read_text().splitlines())}
        tokens, how = self._s["sound_how"].get(name, ([], []))
        if tokens and not v.get("hindi"):
            return shape(self._render([int(t) for t in tokens], self._profile(v, False), np.random.default_rng(3)), how[0], how[1])
        file = f"{name}_f" if high and f"{name}_f" in self._s["sounds"] else name
        x = self._s["sounds"][file]
        tokens, how = self._s["sound_how"].get(file, ([], []))
        if how and not tokens and hz:  # a recording with a pitch moves to this voice's pitch
            x = shape(x, 1.0, float(np.clip(12 * np.log2(hz / how[0]) + 4, -7, 7)))
        return x

    def _assemble(self, v, segs, parts, where, wavs, pause_ms, natural, calm, progress):
        """Every piece delivered in its style, joined with the pauses and sounds; and the stretches noise removal must not touch."""
        loud = expressions.level(np.concatenate(wavs))
        T = pitch(wavs[0])
        hz = SR / float(np.median(T[T > 0])) if T.any() else 0.0
        high = hz > 165  # a woman's recordings for a woman's voice
        track, keep, at, last = [], [], 0, None

        def add(x, safe=False):
            nonlocal at
            if safe:
                keep.append((at, at + len(x)))
            track.append(x)
            at += len(x)

        for i, (kind, x) in enumerate(segs):
            if kind == "pause":
                add(np.zeros(int(SR * x), np.float32))
            elif kind == "sound":
                progress(90, "Adding sounds")
                if last in ("say", "sound"):
                    add(np.zeros(SR * 12 // 100, np.float32))
                y = expressions.fit(expressions.trim(self._sound(v, x[0], high, hz)), loud, x[1]).copy()
                n = min(len(y) // 4, SR // 50)
                y[:n] *= np.linspace(0, 1, n)
                y[len(y) - n:] *= np.linspace(1, 0, n)
                add(y, True)
            else:
                if last in ("say", "sound"):
                    add(np.zeros(SR * 15 // 100, np.float32))
                style = x[1].plus(Style(speed=Natural.speed(calm))) if natural else x[1]
                mine = [k for k, w in enumerate(where) if w == i]
                for k in mine:
                    add(style.apply(wavs[k]), style.breath >= 0.3)
                    if k != mine[-1]:
                        gap = Natural.pause(parts[k], calm) if natural and pause_ms is None else (180 if pause_ms is None else pause_ms) / 1000
                        add(np.zeros(int(SR * gap / min(1.0, style.speed)), np.float32))
            last = kind
        return np.concatenate(track), keep

    def _profile(self, v, natural):
        key = (v["id"], natural)
        if key not in self._profiles:
            self._profiles[key] = self._voice_bin(v, natural)
        return self._profiles[key]

    def _hindi(self, v, parts, progress):
        d = packs.ensure("hindi", self.quiet)
        if "hi" not in self._s:
            table = dict(l.split("\t") for l in (d / "hindi_words.txt").read_text(encoding="utf-8").splitlines())
            vocab = {l.split("\t")[1]: int(l.split("\t")[0]) for l in (d / "hindi_tokens.txt").read_text(encoding="utf-8").split("\n") if "\t" in l}
            self._s["hi"] = table, vocab
        table, vocab = self._s["hi"]
        style = np.frombuffer((d / f"{v['id']}.bin").read_bytes(), "<f4").reshape(-1, 1, 256)
        out = []
        for i, p in enumerate(parts):
            progress(5 + 85 * i / len(parts), "Speaking")
            x = hindi_ids(phonemes(p, table), vocab)
            out.append(self._run("kokoro.onnx", "hindi", input_ids=np.array([x], np.int64), style=style[min(len(x) - 2, len(style) - 1)], speed=np.ones(1, np.float32))[0].ravel())
        return out

    def _english(self, v, parts, check, progress, natural=False):
        p = self._profile(v, natural)
        best, errs = [None] * len(parts), [10 ** 9] * len(parts)
        for rnd in range(3):
            todo = [i for i, e in enumerate(errs) if e]
            for k, i in enumerate(todo):
                base = 3 + (75 + 5 * rnd if rnd else 0) + (75 if rnd == 0 else 4) * k / len(todo)
                span = (75 if rnd == 0 else 4) / len(todo)
                ids = self.tok.encode(punc_norm(parts[i])).ids
                rng = np.random.default_rng([7, i, rnd])
                sp, ended = self._tokens(ids, p["cond"], rng, (Natural.TEMPERATURE if natural else 0.75 + 0.05 * rnd), lambda f: progress(base + span * 0.6 * min(f, 1), "Reading your words"), natural)
                sp = [t for t in sp if t < N_SPEECH]
                progress(base + span * 0.6, "Shaping the voice")
                w = self._render(sp, p, rng)
                short = not ended or len(sp) < 3.5 * len(ids)
                if check:
                    progress(base + span * 0.85, "Listening for mistakes")
                    e = errors(parts[i], self.transcribe(w))
                else:
                    e = 1 if short else 0
                if e < errs[i]:
                    errs[i], best[i] = e, w
            if not any(errs):
                break
        self.last_unsure = sum(bool(e) for e in errs)
        return best
