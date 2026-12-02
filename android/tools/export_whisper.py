"""Whisper base.en (MIT, OpenAI) as two ONNX graphs, so the app can listen back to its own speech.

  python export_whisper.py onnx/nano-in
asr_enc.onnx  wav16[1,480000] -> hidden[1,1500,512]   (log-mel inside)
asr_dec.onnx  ids[1,T], hidden -> logits[1,V] for the last position
"""
import sys
from pathlib import Path
import numpy as np, onnxruntime as ort, torch, torch.nn.functional as F, librosa
from torch import nn
from transformers import WhisperForConditionalGeneration, WhisperFeatureExtractor, WhisperTokenizer
from export_clone import dft, power_spec
from fp16_store import convert

out = Path(sys.argv[1]); R = "openai/whisper-base.en"
m = WhisperForConditionalGeneration.from_pretrained(R, attn_implementation="eager").eval()
fe, tok = WhisperFeatureExtractor.from_pretrained(R), WhisperTokenizer.from_pretrained(R)

class Enc(nn.Module):
    def __init__(s):
        super().__init__(); s.e = m.model.encoder
        s.register_buffer("k", dft(400, torch.hann_window(400).numpy(), True))
        s.register_buffer("mel", torch.from_numpy(fe.mel_filters.T.astype(np.float32)))
    def forward(s, wav):
        x = F.pad(wav[:, None], (200, 200), mode="reflect")
        l = torch.clamp(s.mel @ power_spec(x, s.k, 160)[:, :-1], min=1e-10).log10()
        l = (torch.maximum(l, l.max() - 8.0) + 4.0) / 4.0
        return s.e(l[None]).last_hidden_state

class Dec(nn.Module):
    def __init__(s): super().__init__(); s.d = m.model.decoder
    def forward(s, ids, hidden):
        T = ids.shape[1]
        x = s.d.embed_tokens(ids) + s.d.embed_positions.weight[:T][None]
        mask = torch.triu(torch.full((T, T), -1e9), 1)[None, None]
        for L in s.d.layers:
            x = x + s.att(L.self_attn, L.self_attn_layer_norm(x), None, mask)
            x = x + s.att(L.encoder_attn, L.encoder_attn_layer_norm(x), hidden, None)
            x = x + L.fc2(F.gelu(L.fc1(L.final_layer_norm(x))))
        return s.d.layer_norm(x)[:, -1] @ s.d.embed_tokens.weight.T  # tied to the embedding; stored once
    def att(s, a, x, kv, mask):
        kv = x if kv is None else kv
        h = lambda t: t.view(1, -1, 8, 64).transpose(1, 2)
        w = h(a.q_proj(x)) @ h(a.k_proj(kv)).transpose(2, 3) / 8.0
        if mask is not None: w = w + mask
        return a.out_proj((w.softmax(-1) @ h(a.v_proj(kv))).transpose(1, 2).reshape(1, -1, 512))

w, _ = librosa.load("ref/me.wav", sr=16000); wav = torch.from_numpy(np.pad(w, (0, 480000))[:480000])[None]
enc, dec = Enc().eval(), Dec().eval()
with torch.no_grad():
    hid = enc(wav); ref = m.model.encoder(fe(w, sampling_rate=16000, return_tensors="pt").input_features).last_hidden_state
    print("encoder diff %.1e" % (hid - ref).abs().max())
    ids = torch.tensor([[50257, 50362, 1, 2, 3]])
    print("decoder diff %.1e" % (dec(ids, ref) - m(encoder_outputs=(ref,), decoder_input_ids=ids).logits[:, -1]).abs().max())
    torch.onnx.export(enc, (wav,), out / "asr_enc.onnx", opset_version=17, input_names=["wav"], output_names=["hidden"])
    torch.onnx.export(dec, (ids, hid), out / "asr_dec.onnx", opset_version=17, input_names=["ids", "hidden"], output_names=["logits"], dynamic_axes={"ids": {1: "T"}}, do_constant_folding=False)
for f in ("asr_enc", "asr_dec", "hift", "campplus", "mel24", "t3_cond"):
    convert(str(out / f"{f}.onnx"), str(out / f"{f}.fp16.onnx"))
E, Dd = (ort.InferenceSession(str(out / f), providers=["CPUExecutionProvider"]) for f in ("asr_enc.fp16.onnx", "asr_dec.fp16.onnx"))
import time; t0 = time.time(); h = E.run(None, {"wav": wav.numpy()})[0]; t1 = time.time(); ids = [50257, 50362]
sup = [t for t in m.generation_config.suppress_tokens]
print("suppress", len(sup), "begin", m.generation_config.begin_suppress_tokens, "eot", m.generation_config.eos_token_id)
while len(ids) < 100:
    l = Dd.run(None, {"ids": np.array([ids]), "hidden": h})[0][0] if False else Dd.run(None, {"ids": np.array([ids], np.int64), "hidden": h})[0][0]
    l[50257:] = -1e9; l[sup] = -1e9 if False else l[sup]
    t = int(l.argmax()) if len(ids) > 2 else int(np.where(np.arange(l.size) == 50256, -1e9, l).argmax())
    if t == 50256: break
    ids.append(t)
print(tok.decode(ids[2:]), "| enc %.1fs dec %.1fs" % (t1 - t0, time.time() - t1))
# the app decodes with Voice Box's own GPT-2 vocabulary: the first 50256 ids must be the same strings
v = (Path("android-assets") / "bpe_vocab.txt").read_text(encoding="utf-8").split("\n")
print("vocab same:", all(tok.convert_ids_to_tokens(i) == v[i] for i in range(50256)))
