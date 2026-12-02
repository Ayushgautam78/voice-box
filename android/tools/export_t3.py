"""Export Nano's T3 to ONNX for phones: one GPT-2 step graph with an explicit KV cache, plus embedding tables.

  python export_t3.py models/nano-in onnx/nano-in

Writes:
  t3_step.onnx        inputs_embeds[1,T,768], past_k/past_v[12,1,12,P,64] -> logits[1,6563] (last position), present_k/v
  t3_embed_text.onnx  ids[1,T] -> [1,T,768]
  t3_embed_speech.onnx ids[1,T] -> [1,T,768]
Sampling (temperature/top-k/top-p/repetition penalty) stays in app code, as it is cheap and platform-native.
"""
import sys
from pathlib import Path

import numpy as np
import onnxruntime as ort
import torch
import torch.nn.functional as F
from torch import nn

from bench import load

N_LAYER, N_HEAD, D = 12, 12, 768
HD = D // N_HEAD


class T3Step(nn.Module):
    def __init__(self, t3) -> None:
        super().__init__()
        tf = t3.tfmr
        self.h, self.ln_f, self.wpe, self.head = tf.h, tf.ln_f, tf.wpe, t3.speech_head

    def forward(self, x: torch.Tensor, past_k: torch.Tensor, past_v: torch.Tensor):
        T, P = x.shape[1], past_k.shape[3]
        pos = torch.arange(T) + P
        x = x + self.wpe(pos)[None]
        # query i (absolute position P+i) may see keys 0..P+i
        mask = torch.arange(P + T)[None, :] <= pos[:, None]
        ks, vs = [], []
        for i, blk in enumerate(self.h):
            a = blk.ln_1(x)
            q, k, v = blk.attn.c_attn(a).split(D, dim=2)
            q, k, v = (t.view(1, T, N_HEAD, HD).transpose(1, 2) for t in (q, k, v))
            k = torch.cat([past_k[i], k], dim=2)
            v = torch.cat([past_v[i], v], dim=2)
            ks.append(k)
            vs.append(v)
            o = F.scaled_dot_product_attention(q, k, v, attn_mask=mask)
            x = x + blk.attn.c_proj(o.transpose(1, 2).reshape(1, T, D))
            m = blk.mlp
            x = x + m.c_proj(F.gelu(m.c_fc(blk.ln_2(x)), approximate="tanh"))
        logits = self.head(self.ln_f(x[:, -1]))
        return logits, torch.stack(ks), torch.stack(vs)


class Embed(nn.Module):
    """Row-wise int8 table: only the looked-up rows are ever expanded to float."""

    def __init__(self, emb: nn.Embedding) -> None:
        super().__init__()
        w = emb.weight.detach()
        scale = w.abs().amax(dim=1, keepdim=True).clamp(min=1e-12) / 127.0
        self.register_buffer("q", torch.round(w / scale).clamp(-127, 127).to(torch.int8))
        self.register_buffer("scale", scale)

    def forward(self, ids: torch.Tensor) -> torch.Tensor:
        return self.q[ids].float() * self.scale[ids]


def export(model_dir: Path, out: Path) -> None:
    out.mkdir(parents=True, exist_ok=True)
    t3 = load(model_dir).t3.eval()
    step = T3Step(t3).eval()
    x = torch.randn(1, 5, D)
    pk = torch.zeros(N_LAYER, 1, N_HEAD, 0, HD)
    with torch.no_grad():
        torch.onnx.export(step, (x, pk, pk.clone()), out / "t3_step.onnx", opset_version=17,
                          input_names=["inputs_embeds", "past_k", "past_v"],
                          output_names=["logits", "present_k", "present_v"],
                          dynamic_axes={"inputs_embeds": {1: "T"}, "past_k": {3: "P"}, "past_v": {3: "P"},
                                        "present_k": {3: "PT"}, "present_v": {3: "PT"}})
        ids = torch.tensor([[1, 2, 3]])
        for name, emb in [("text", t3.text_emb), ("speech", t3.speech_emb)]:
            torch.onnx.export(Embed(emb), (ids,), out / f"t3_embed_{name}.onnx", opset_version=17,
                              input_names=["ids"], output_names=["embeds"], dynamic_axes={"ids": {1: "T"}})
    verify(t3, out / "t3_step.onnx")
    from onnxruntime.quantization import QuantType, quantize_dynamic
    quantize_dynamic(out / "t3_step.onnx", out / "t3_step.int8.onnx", weight_type=QuantType.QInt8,
                     op_types_to_quantize=["MatMul", "Gemm"])
    # fp32 graph kept too: faster on CPUs without int8 dot-product instructions, and used for A/B checks


def verify(t3, path: Path) -> None:
    """Prefill + 3 single-token steps through ONNX vs Hugging Face GPT-2 on the same inputs."""
    torch.manual_seed(0)
    seq = torch.randn(1, 40, D) * 0.5
    sess = ort.InferenceSession(str(path), providers=["CPUExecutionProvider"])
    pk = pv = np.zeros((N_LAYER, 1, N_HEAD, 0, HD), np.float32)
    worst = 0.0
    with torch.no_grad():
        for end in (37, 38, 39, 40):
            start = 0 if end == 37 else end - 1
            logits, pk, pv = sess.run(None, {"inputs_embeds": seq[:, start:end].numpy(), "past_k": pk, "past_v": pv})
            ref = t3.speech_head(t3.tfmr(inputs_embeds=seq[:, :end], use_cache=False)[0][:, -1]).numpy()
            worst = max(worst, float(np.abs(logits - ref).max()))
    print(f"max |onnx - pytorch| logit difference: {worst:.2e}")
    assert worst < 1e-2, worst


if __name__ == "__main__":
    export(Path(sys.argv[1]), Path(sys.argv[2]))
