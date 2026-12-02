"""Shrink Chatterbox Nano checkpoints for download size, keeping the original files untouched.

  python shrink.py fp16   -> models/nano-fp16  (unused tensors dropped, floats stored as fp16)
  python shrink.py int8 [models/nano] -> <src>-int8  (big 2-D weights stored as int8 + per-row scale, rest fp16)

load_variant() turns any of them back into fp32 tensors, so the runtime model is unchanged.
"""
import shutil
import sys
from pathlib import Path

import torch
from safetensors.torch import load_file, save_file

SRC = Path("models/nano")
# Unused at generation time: wte is deleted by the loader, text_head only feeds the training loss.
DROP = {"t3_nano_v1": ("tfmr.wte.", "text_head.")}
BIG = ("t3_nano_v1", "s3gen_meanflow")
SMALL_FILES = ["added_tokens.json", "conds.pt", "merges.txt", "special_tokens_map.json",
               "tokenizer_config.json", "vocab.json", "ve.safetensors"]
INT8_MIN_NUMEL = 65536  # shortcut: only large matrices go int8; small/norm/bias tensors stay fp16


def quantize_rows(w: torch.Tensor) -> tuple[torch.Tensor, torch.Tensor]:
    flat = w.reshape(w.shape[0], -1)
    scale = flat.abs().amax(dim=1).clamp(min=1e-12) / 127.0
    q = torch.round(flat / scale[:, None]).clamp(-127, 127).to(torch.int8)
    return q.reshape(w.shape), scale.to(torch.float16)


def shrink(mode: str, src: Path = SRC) -> Path:
    dst = Path(f"{src}-{mode}")
    dst.mkdir(parents=True, exist_ok=True)
    for f in SMALL_FILES:
        shutil.copy2(src / f, dst / f)
    for name in BIG:
        sd = load_file(src / f"{name}.safetensors")
        out: dict[str, torch.Tensor] = {}
        for k, t in sd.items():
            if k.startswith(DROP.get(name, ())):
                continue
            if not t.is_floating_point():
                out[k] = t
            elif mode == "int8" and t.dim() >= 2 and t.numel() >= INT8_MIN_NUMEL:
                q, s = quantize_rows(t)
                out[k + ".__q"], out[k + ".__s"] = q, s
            else:
                out[k] = t.to(torch.float16)
        save_file(out, dst / f"{name}.safetensors")
    return dst


def load_variant(path: Path, name: str) -> dict[str, torch.Tensor]:
    sd = load_file(path / f"{name}.safetensors")
    out: dict[str, torch.Tensor] = {}
    for k, t in sd.items():
        if k.endswith(".__s"):
            continue
        if k.endswith(".__q"):
            base = k[:-4]
            s = sd[base + ".__s"].float()
            out[base] = t.float() * s.view(-1, *([1] * (t.dim() - 1)))
        else:
            out[k] = t.float() if t.is_floating_point() else t
    return out


if __name__ == "__main__":
    # self-check of the int8 round trip
    w = torch.randn(64, 32)
    q, s = quantize_rows(w)
    assert (q.float() * s.float()[:, None] - w).abs().max() < 0.05
    d = shrink(sys.argv[1], Path(sys.argv[2]) if len(sys.argv) > 2 else SRC)
    print(d, "%.0f MB" % (sum(p.stat().st_size for p in d.iterdir()) / 1e6))
