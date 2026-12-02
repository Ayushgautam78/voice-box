"""Turbo's language model for phone and PC: step graph with KV cache, int8 embedding tables, conditioning graph.

  python export_turbo.py onnx/turbo
Verified against PyTorch; then several storage options are compared by how closely they follow it (KL, top-1) and by speed and memory.
"""
import sys, time
from pathlib import Path
import numpy as np, onnx, onnxruntime as ort, psutil, torch, torch.nn.functional as F
from torch import nn
from export_clone import T3CondG
from export_t3 import Embed
from fp16_store import convert
from talk import t3

L, H, D = 24, 16, 1024
HD = D // H


def lin(c, x):  # HF Conv1D as MatMul + Add, so weight-only quantizers see it
    return x @ c.weight + c.bias


class Step(nn.Module):
    def __init__(s, m):
        super().__init__(); s.h, s.ln_f, s.wpe, s.head = m.tfmr.h, m.tfmr.ln_f, m.tfmr.wpe, m.speech_head
    def forward(s, x, pk, pv):
        T, P = x.shape[1], pk.shape[3]
        pos = torch.arange(T) + P
        x = x + s.wpe(pos)[None]
        mask = torch.arange(P + T)[None, :] <= pos[:, None]
        ks, vs = [], []
        for i, b in enumerate(s.h):
            q, k, v = lin(b.attn.c_attn, b.ln_1(x)).split(D, dim=2)
            q, k, v = (t.view(1, T, H, HD).transpose(1, 2) for t in (q, k, v))
            k, v = torch.cat([pk[i], k], 2), torch.cat([pv[i], v], 2)
            ks.append(k); vs.append(v)
            x = x + lin(b.attn.c_proj, F.scaled_dot_product_attention(q, k, v, attn_mask=mask).transpose(1, 2).reshape(1, T, D))
            x = x + lin(b.mlp.c_proj, F.gelu(lin(b.mlp.c_fc, b.ln_2(x)), approximate="tanh"))
        return s.head(s.ln_f(x[:, -1])), torch.stack(ks), torch.stack(vs)


def main():
    out = Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
    m = t3("turbo")
    z = torch.zeros(L, 1, H, 0, HD)
    with torch.no_grad():
        torch.onnx.export(Step(m).eval(), (torch.randn(1, 5, D), z, z.clone()), out / "step.onnx", opset_version=17, input_names=["inputs_embeds", "past_k", "past_v"],
                          output_names=["logits", "present_k", "present_v"], dynamic_axes={"inputs_embeds": {1: "T"}, "past_k": {3: "P"}, "past_v": {3: "P"}, "present_k": {3: "Q"}, "present_v": {3: "Q"}})
        for n, e in (("text", m.text_emb), ("speech", m.speech_emb)):
            torch.onnx.export(Embed(e), (torch.tensor([[1, 2]]),), out / f"turbo_embed_{n}.onnx", opset_version=17, input_names=["ids"], output_names=["embeds"], dynamic_axes={"ids": {1: "T"}})
        torch.onnx.export(T3CondG(m), (torch.randn(1, 256), torch.zeros(1, 375, dtype=torch.long)), out / "cond.onnx", opset_version=17, input_names=["speaker_emb", "prompt_tokens"], output_names=["cond_emb"], dynamic_axes={"prompt_tokens": {1: "P"}, "cond_emb": {1: "C"}})
    convert(str(out / "cond.onnx"), str(out / "turbo_cond.fp16.onnx"))
    convert(str(out / "step.onnx"), str(out / "turbo_step.fp16.onnx"))
    from onnxruntime.quantization.matmul_4bits_quantizer import MatMul4BitsQuantizer
    for acc in (0, 4):
        q = MatMul4BitsQuantizer(onnx.load(str(out / "step.onnx")), block_size=32, is_symmetric=True, accuracy_level=acc or None); q.process()
        q.model.save_model_to_file(str(out / f"step.q4_{acc}.onnx"), use_external_data_format=False)
    # follow a real-sized sequence: 470 tokens of context, then 40 single steps
    m.eval()  # exporting leaves it in training mode
    torch.manual_seed(0)
    ids = torch.randint(0, 6561, (1, 510)); seq = m.speech_emb(ids).detach()
    with torch.no_grad(): ref = m.speech_head(m.tfmr(inputs_embeds=seq, use_cache=False)[0][0, 469:]).log_softmax(-1).numpy()
    for f in ("step.onnx", "turbo_step.fp16.onnx", "step.q4_0.onnx", "step.q4_4.onnx"):
        rss = psutil.Process().memory_info().rss
        so = ort.SessionOptions(); so.intra_op_num_threads = 4; so.enable_cpu_mem_arena = False
        s = ort.InferenceSession(str(out / f), so, providers=["CPUExecutionProvider"])
        pk = pv = np.zeros((L, 1, H, 0, HD), np.float32); kl, top = [], []
        lg, pk, pv = s.run(None, {"inputs_embeds": seq[:, :470].numpy(), "past_k": pk, "past_v": pv}); t0 = time.time()
        for j in range(41):
            q = lg[0] - lg[0].max(); q = q - np.log(np.exp(q).sum()); kl.append((np.exp(ref[j]) * (ref[j] - q)).sum()); top.append(q.argmax() == ref[j].argmax())
            if j < 40: lg, pk, pv = s.run(None, {"inputs_embeds": seq[:, 470 + j:471 + j].numpy(), "past_k": pk, "past_v": pv})
        print(f"{f:22} file {(out / f).stat().st_size / 1e6:6.0f} MB  memory +{(psutil.Process().memory_info().rss - rss) / 1e6:5.0f} MB  {(time.time() - t0) / 40 * 1000:.0f} ms/token  KL {np.mean(kl):.4f}  top-1 {100 * np.mean(top):.0f}%", flush=True)
        del s


if __name__ == "__main__":
    main()
