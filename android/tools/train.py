"""Fine-tune Nano's T3 (text -> speech tokens) on Indian-accented English, CPU only.

  python train.py data/prep/shard0.pt --steps 300 --out models/nano-in

Layout matches T3.inference_turbo: [speaker emb + prompt tokens][text tokens][START s1..sN] -> predict [s1..sN STOP].
The prompt comes from *other* clips of the same speaker, as at inference time the reference differs from the text.
The library's T3.loss is not usable: logits are unshifted and in the wrong shape for cross_entropy.
"""
import argparse
import random
import shutil
import time
from collections import defaultdict
from pathlib import Path

import torch
import torch.nn.functional as F
from safetensors.torch import load_file, save_file
from transformers import AutoTokenizer

from chatterbox.models.t3 import T3
from chatterbox.models.t3.modules.cond_enc import T3Cond
from chatterbox.models.t3.modules.t3_config import T3Config
from chatterbox.tts_turbo import punc_norm

SRC = Path("models/nano")
PROMPT_LEN = 375  # 15 s of speech tokens, same as inference


def build_t3() -> T3:
    hp = T3Config(text_tokens_dict_size=50276)
    hp.llama_config_name = "GPT2_small"
    hp.speech_tokens_dict_size = 6563
    hp.input_pos_emb = None
    hp.speech_cond_prompt_len = PROMPT_LEN
    hp.use_perceiver_resampler = False
    hp.emotion_adv = False
    t3 = T3(hp)
    t3.load_state_dict(load_file(SRC / "t3_nano_v1.safetensors"))
    return t3


def step_loss(t3: T3, item: dict, others: list[dict], tok) -> torch.Tensor:
    hp = t3.hp
    prompt = torch.cat([o["speech"].long() for o in others])[:PROMPT_LEN][None]
    spk = torch.stack([o["emb"] for o in others]).mean(0, keepdim=True)
    cond = T3Cond(speaker_emb=spk, cond_prompt_speech_tokens=prompt, emotion_adv=torch.zeros(1, 1, 1))
    text = tok(punc_norm(item["text"]), return_tensors="pt").input_ids
    speech = item["speech"].long()
    inp = torch.cat([torch.tensor([hp.start_speech_token]), speech])[None]
    target = torch.cat([speech, torch.tensor([hp.stop_speech_token])])
    embeds, _ = t3.prepare_input_embeds(t3_cond=cond, text_tokens=text, speech_tokens=inp)
    hidden = t3.tfmr(inputs_embeds=embeds, use_cache=False)[0]
    logits = t3.speech_head(hidden[0, -inp.size(1):])
    return F.cross_entropy(logits, target)


def main() -> None:
    ap = argparse.ArgumentParser()
    ap.add_argument("data", nargs="+")
    ap.add_argument("--steps", type=int, default=300)
    ap.add_argument("--accum", type=int, default=8)
    ap.add_argument("--lr", type=float, default=1e-5)
    ap.add_argument("--out", default="models/nano-in")
    ap.add_argument("--val", type=int, default=60, help="held-out items for validation loss")
    a = ap.parse_args()
    torch.set_num_threads(6)
    random.seed(0)
    torch.manual_seed(0)

    items = [it for f in a.data for it in torch.load(f)]
    by_spk = defaultdict(list)
    for it in items:
        by_spk[it["spk"]].append(it)
    usable = [it for it in items if len(by_spk[it["spk"]]) >= 2]
    random.shuffle(usable)
    # Hold out whole speakers for validation so it measures generalisation, not memory.
    val_spk = set()
    for it in usable:
        if sum(len(by_spk[s]) for s in val_spk) >= a.val:
            break
        val_spk.add(it["spk"])
    train = [it for it in usable if it["spk"] not in val_spk]
    val = [it for it in usable if it["spk"] in val_spk]
    print(f"{len(items)} items, {len(by_spk)} speakers; train {len(train)}, val {len(val)} ({len(val_spk)} speakers)")

    def others(it: dict) -> list[dict]:
        o = [x for x in by_spk[it["spk"]] if x is not it]
        random.shuffle(o)
        return o

    t3 = build_t3()
    tok = AutoTokenizer.from_pretrained(SRC)
    opt = torch.optim.AdamW([p for p in t3.parameters() if p.requires_grad], lr=a.lr, weight_decay=0.0)

    def validate() -> float:
        t3.eval()
        rnd = random.getstate()
        random.seed(1)
        with torch.no_grad():
            v = sum(step_loss(t3, it, others(it), tok).item() for it in val) / len(val)
        random.setstate(rnd)
        t3.train()
        return v

    print(f"step 0 val loss {validate():.4f}")
    t3.train()
    t0 = time.time()
    for step in range(1, a.steps + 1):
        tot = 0.0
        for _ in range(a.accum):
            it = random.choice(train)
            loss = step_loss(t3, it, others(it), tok) / a.accum
            loss.backward()
            tot += loss.item()
        torch.nn.utils.clip_grad_norm_(t3.parameters(), 1.0)
        opt.step()
        opt.zero_grad()
        if step % 10 == 0:
            print(f"step {step} train loss {tot:.4f}  {(time.time() - t0) / step:.1f}s/step", flush=True)
        if step % 100 == 0 or step == a.steps:
            print(f"step {step} val loss {validate():.4f}", flush=True)

    out = Path(a.out)
    out.mkdir(parents=True, exist_ok=True)
    for f in SRC.iterdir():
        if f.name != "t3_nano_v1.safetensors":
            shutil.copy2(f, out / f.name)
    save_file({k: v.contiguous() for k, v in t3.state_dict().items()}, out / "t3_nano_v1.safetensors")
    print("saved", out)


if __name__ == "__main__":
    main()
