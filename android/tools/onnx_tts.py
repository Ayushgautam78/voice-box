"""PyTorch-free Nano speech: ONNX Runtime + NumPy + tokenizers only (what a phone app would carry).

  python onnx_tts.py onnx/nano-in ref/me_profile.npz "Hello [laugh] there." out/x.wav [seed]
"""
import sys
import time
from pathlib import Path

import numpy as np
import onnxruntime as ort
import soundfile as sf
from tokenizers import Tokenizer

SR = 24000
START, STOP, N_SPEECH = 6561, 6562, 6561
SIL = 4299  # S3GEN_SIL
UP = 480
PUNC = [("…", ", "), (":", ","), ("—", "-"), ("–", "-"), (" ,", ","), ("“", '"'), ("”", '"'), ("‘", "'"), ("’", "'")]


def punc_norm(text: str) -> str:
    """Same cleanup as chatterbox.tts_turbo.punc_norm."""
    if not text:
        return "You need to add some text for me to talk."
    if text[0].islower():
        text = text[0].upper() + text[1:]
    text = " ".join(text.split())
    for a, b in PUNC:
        text = text.replace(a, b)
    text = text.rstrip(" ")
    return text if text.endswith((".", "!", "?", "-", ",")) else text + "."


def sample(logits: np.ndarray, prev: list[int], rng: np.random.Generator,
           temperature=0.8, top_k=1000, top_p=0.95, rep=1.2) -> int:
    """Hugging Face order used by T3.inference_turbo: temperature, top-k, top-p, repetition penalty."""
    x = logits.astype(np.float64) / temperature
    if top_k < x.size:
        kth = np.partition(x, -top_k)[-top_k]
        x[x < kth] = -np.inf
    order = np.argsort(x)
    p = np.exp(x[order] - x[order][-1])
    p /= p.sum()
    drop = np.cumsum(p) <= 1 - top_p
    drop[-1] = False
    x[order[drop]] = -np.inf
    idx = np.unique(prev)
    x[idx] = np.where(x[idx] < 0, x[idx] * rep, x[idx] / rep)
    p = np.exp(x - x.max())
    return int(rng.choice(p.size, p=p / p.sum()))


class Nano:
    def __init__(self, d: Path, threads: int = 4, t3: str = "t3_step.fp16.onnx", flow: str = "flow.fp16.onnx",
                 emb: str = "") -> None:
        so = ort.SessionOptions()
        so.intra_op_num_threads = threads
        so.enable_cpu_mem_arena = False  # lower resident memory; arena mostly helps GPU-style reuse
        s = lambda f: ort.InferenceSession(str(d / f), so, providers=["CPUExecutionProvider"])
        self.step, self.etext, self.espeech = s(t3), s(f"t3_embed_text{emb}.onnx"), s(f"t3_embed_speech{emb}.onnx")
        self.flow, self.hift = s(flow), s("hift.fp16.onnx")
        self.tok = Tokenizer.from_file(str(d / "tokenizer.json"))

    def speech_tokens(self, text_ids: np.ndarray, cond: np.ndarray, rng, cap=None, **sampling) -> list[int]:
        x = np.concatenate([cond, self.etext.run(None, {"ids": text_ids})[0],
                            self.espeech.run(None, {"ids": np.array([[START]], np.int64)})[0]], axis=1)
        pk = pv = np.zeros((12, 1, 12, 0, 64), np.float32)
        # Runaway guard: ~25 speech tokens/s; no line needs more than ~8 per text token (+ slack for tags).
        cap = cap or min(1000, 8 * text_ids.shape[1] + 60)
        out, prev = [], [START]
        for _ in range(cap):
            logits, pk, pv = self.step.run(None, {"inputs_embeds": x, "past_k": pk, "past_v": pv})
            t = sample(logits[0], prev, rng, **sampling)
            if t == STOP:
                break
            out.append(t)
            prev.append(t)
            x = self.espeech.run(None, {"ids": np.array([[t]], np.int64)})[0]
        return out

    def tts(self, text: str, prof: dict, seed: int = 0) -> np.ndarray:
        rng = np.random.default_rng(seed)
        ids = np.array([self.tok.encode(punc_norm(text)).ids], np.int64)
        speech = [t for t in self.speech_tokens(ids, prof["cond_emb"].astype(np.float32), rng) if t < N_SPEECH]
        return self.render(speech, prof, rng)

    def render(self, speech: list[int], prof: dict, rng) -> np.ndarray:
        tokens = np.concatenate([prof["prompt_token"], np.array([speech + [SIL] * 3], np.int64)], axis=1)
        noise = rng.standard_normal((1, 80, 2 * tokens.shape[1]), dtype=np.float32)
        mel = self.flow.run(None, {"tokens": tokens, "prompt_feat": prof["prompt_feat"],
                                   "xvector": prof["xvector"], "noise": noise})[0]
        phase = rng.uniform(-np.pi, np.pi, (1, 9, 1)).astype(np.float32)
        phase[:, 0] = 0
        hn = rng.standard_normal((1, 9, mel.shape[2] * UP), dtype=np.float32)
        wav = self.hift.run(None, {"mel": mel, "phase": phase, "noise": hn})[0][0]
        n = SR // 50  # same 40 ms fade-in as S3Token2Wav to hide reference spill-over
        fade = np.zeros(2 * n, np.float32)
        fade[n:] = (np.cos(np.linspace(np.pi, 0, n)) + 1) / 2
        wav[:2 * n] *= fade
        return wav


def main() -> None:
    import psutil
    d, prof_path, text, dst = Path(sys.argv[1]), sys.argv[2], sys.argv[3], sys.argv[4]
    seed = int(sys.argv[5]) if len(sys.argv) > 5 else 0
    p = psutil.Process()
    base = p.memory_info().rss
    t0 = time.perf_counter()
    nano = Nano(d)
    load_s = time.perf_counter() - t0
    prof = dict(np.load(prof_path))
    t0 = time.perf_counter()
    wav = nano.tts(text, prof, seed)
    gen_s = time.perf_counter() - t0
    sf.write(dst, wav, SR)
    mi = p.memory_info()
    print(f"load {load_s:.1f}s  gen {gen_s:.1f}s for {len(wav) / SR:.1f}s audio (RTF {gen_s / (len(wav) / SR):.2f})  "
          f"RSS {mi.rss / 1e6:.0f} MB  peak {getattr(mi, 'peak_wset', 0) / 1e6:.0f} MB  (python+libs {base / 1e6:.0f} MB)")


if __name__ == "__main__":
    main()
