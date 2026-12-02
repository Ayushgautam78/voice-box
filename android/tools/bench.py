"""Benchmark Nano variants on CPU: load time, memory, speed, and how close each sounds to the original.

  python bench.py nano nano-fp16 nano-int8
Writes out/<variant>_<n>.wav and prints one table. Uses the built-in voice (conds.pt).
"""
import sys
import time
from pathlib import Path

import numpy as np
import psutil
import torch
import torchaudio as ta
from transformers import AutoTokenizer

from chatterbox.models.s3gen import S3Gen
from chatterbox.models.t3 import T3
from chatterbox.models.t3.modules.t3_config import T3Config
from chatterbox.models.voice_encoder import VoiceEncoder
from chatterbox.tts_turbo import ChatterboxTurboTTS, Conditionals
from safetensors.torch import load_file
from shrink import load_variant

TEXTS = [
    "Hi there [chuckle], I just finished the first test of our tiny voice model.",
    "Honestly [sigh] I did not expect it to sound this clear on a laptop. [laugh] That is great news!",
    "Sorry [cough] excuse me. Let's try one more sentence, with a bit more feeling this time.",
]


def load(path: Path) -> ChatterboxTurboTTS:
    ve = VoiceEncoder()
    ve.load_state_dict(load_file(path / "ve.safetensors"))
    hp = T3Config(text_tokens_dict_size=50276)
    hp.llama_config_name = "GPT2_small"
    hp.speech_tokens_dict_size = 6563
    hp.input_pos_emb = None
    hp.speech_cond_prompt_len = 375
    hp.use_perceiver_resampler = False
    hp.emotion_adv = False
    t3 = T3(hp)
    missing, unexpected = t3.load_state_dict(load_variant(path, "t3_nano_v1"), strict=False)
    # Only the tensors shrink.py drops on purpose may be missing.
    assert not unexpected and all(k.startswith(("tfmr.wte.", "text_head.")) for k in missing), missing
    del t3.tfmr.wte
    s3gen = S3Gen(meanflow=True)
    s3gen.load_state_dict(load_variant(path, "s3gen_meanflow"), strict=True)
    tok = AutoTokenizer.from_pretrained(path)
    if tok.pad_token is None:
        tok.pad_token = tok.eos_token
    conds = Conditionals.load(path / "conds.pt", map_location="cpu")
    return ChatterboxTurboTTS(t3.eval(), s3gen.eval(), ve.eval(), tok, "cpu", conds=conds, model_label="Nano")


def main() -> None:
    torch.set_num_threads(psutil.cpu_count(logical=False) or 4)
    out = Path("out")
    out.mkdir(exist_ok=True)
    proc = psutil.Process()
    rows = []
    for variant in sys.argv[1:]:
        path = Path("models") / variant
        dl_mb = sum(p.stat().st_size for p in path.iterdir()) / 1e6
        rss0 = proc.memory_info().rss
        t0 = time.perf_counter()
        model = load(path)
        load_s = time.perf_counter() - t0
        gen_s = audio_s = 0.0
        for i, text in enumerate(TEXTS):
            torch.manual_seed(0)
            t0 = time.perf_counter()
            with torch.inference_mode():
                wav = model.generate(text)
            gen_s += time.perf_counter() - t0
            audio_s += wav.shape[-1] / model.sr
            ta.save(str(out / f"{variant}_{i}.wav"), wav, model.sr)
        rss_mb = (proc.memory_info().rss - rss0) / 1e6
        rows.append((variant, dl_mb, load_s, rss_mb, gen_s, audio_s))
        del model
    print(f"{'variant':12} {'download MB':>11} {'load s':>7} {'RAM +MB':>8} {'gen s':>7} {'audio s':>8} {'RTF':>5}")
    for v, dl, ls, ram, g, a in rows:
        print(f"{v:12} {dl:11.0f} {ls:7.1f} {ram:8.0f} {g:7.1f} {a:8.1f} {g / a:5.2f}")


if __name__ == "__main__":
    main()
