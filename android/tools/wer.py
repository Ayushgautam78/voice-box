"""Word accuracy: transcribe generated speech with Whisper and count wrong / missing / extra words.

  python wer.py pt:nano pt:nano-in ox:t3_step.onnx,flow.onnx ox:t3_step.int8.onnx,flow.int8.onnx
Sentences are plain (no tags) so every word should be spoken. Voices: the user's note and one clean-ish CV voice.
"""
import sys
from pathlib import Path

import jiwer
import librosa
import numpy as np
import soundfile as sf
import torch
from faster_whisper import WhisperModel
from transformers.models.whisper.english_normalizer import BasicTextNormalizer

TEXTS = [
    "Hello everyone, welcome back to the channel.",
    "Today I am going to show you how this small application works on a normal phone.",
    "The quick brown fox jumps over the lazy dog near the river bank.",
    "Please remember to bring your passport, two photographs and the signed form.",
    "Artificial intelligence is changing the way people learn, work and communicate.",
    "I bought some fresh vegetables, rice and milk from the market this morning.",
    "If it rains tomorrow, we will have to cancel the cricket match and stay home.",
    "She opened the window, looked outside and smiled at the children playing in the street.",
]
VOICES = {"you": "ref/me.wav", "female": "ref/cv_female1.wav"}
NORM = BasicTextNormalizer()


class Scorer:
    def __init__(self):
        self.m = WhisperModel("small.en", device="cpu", compute_type="int8")

    def text(self, wav, sr):
        w = librosa.resample(np.asarray(wav, np.float32), orig_sr=sr, target_sr=16000)
        segs, _ = self.m.transcribe(w, language="en", beam_size=5, condition_on_previous_text=False)
        return " ".join(s.text for s in segs)


def stats(pairs):
    o = jiwer.process_words([NORM(a) for a, _ in pairs], [NORM(b) or "x" for _, b in pairs])
    n = o.hits + o.substitutions + o.deletions
    return f"WER {100 * o.wer:5.1f}%  wrong {100 * o.substitutions / n:4.1f}%  missing {100 * o.deletions / n:4.1f}%  extra {100 * o.insertions / n:4.1f}%"


def main():
    sc = Scorer()
    Path("out/wer").mkdir(parents=True, exist_ok=True)
    real = sc.text(*librosa.load("ref/me.wav", sr=16000))
    print("your real recording, as Whisper hears it:", real[:300], flush=True)
    for spec in sys.argv[1:]:
        kind, name = spec.split(":", 1)
        pairs, lev = [], []
        if kind == "pt":
            from bench import load
            m = load(Path("models") / name)
        else:
            from onnx_clone import Cloner
            from onnx_tts import Nano
            t3, flow = name.split(",")
            n = Nano(Path("onnx/nano-in"), threads=6, t3=t3, flow=flow)
            cl = Cloner(Path("onnx/nano-in"))
        for v, ref in VOICES.items():
            vp = []
            if kind == "pt":
                m.prepare_conditionals(ref)
            else:
                a, sr = librosa.load(ref, sr=None)
                prof = cl.clone(a, sr)
            for i, t in enumerate(TEXTS):
                torch.manual_seed(i)
                if kind == "pt":
                    with torch.inference_mode():
                        w = m.generate(t)[0].numpy()
                else:
                    w = n.tts(t, prof, i)
                sf.write(f"out/wer/{name.replace(',', '_')}_{v}_{i}.wav", w, 24000)
                lev.append(20 * np.log10(np.sqrt(np.mean(w ** 2)) + 1e-9))
                vp.append((t, sc.text(w, 24000)))
            print(f"  {spec} [{v}] {stats(vp)}", flush=True)
            pairs += vp
        print(f"{spec:40} ALL {stats(pairs)}  level {np.mean(lev):.1f} dBFS", flush=True)
        for t, h in pairs:
            if NORM(t) != NORM(h):
                print("     want:", t, "\n     got: ", h.strip())


if __name__ == "__main__":
    main()
