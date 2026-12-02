"""A short spoken preview for every voice, through the same steps as the app (clean, level, check words)."""
import json, struct
from pathlib import Path
import numpy as np, onnxruntime as ort, pyloudnorm as pl, soundfile as sf
from transformers.models.whisper.english_normalizer import EnglishTextNormalizer
import wer as W
from clean import denoise, mos
from onnx_tts import N_SPEECH, Nano, punc_norm
from stall import gen

W.NORM = EnglishTextNormalizer({})
D = Path("onnx/nano-in")


def load(p):
    b = p.read_bytes()
    assert b[:4] == b"VBV1"
    nt, np_, nf = struct.unpack("<3i", b[4:16]); o = 16
    def take(dt, n):
        nonlocal o
        a = np.frombuffer(b, dt, n, o); o += a.nbytes
        return a
    spk, xv, t3, pt, ft = take("<f4", 256), take("<f4", 192), take("<i2", nt), take("<i2", np_), take("<f2", nf * 80)
    cond = ort.InferenceSession(str(D / "t3_cond.fp16.onnx")).run(None, {"speaker_emb": spk[None], "prompt_tokens": t3[None].astype(np.int64)})[0]
    return {"cond_emb": cond, "prompt_token": pt[None].astype(np.int64), "prompt_feat": ft.reshape(1, nf, 80).astype(np.float32), "xvector": xv[None]}


def finish(w):
    w = denoise(w, .7)
    return np.clip(w * 10 ** ((-16 - pl.Meter(24000).integrated_loudness(w)) / 20), -.98, .98)


def main():
    n, sc = Nano(D, threads=6), W.Scorer()
    for l in open("voices_out/report.jsonl", encoding="utf-8"):
        r = json.loads(l); out = Path(f"voices_out/{r['id']}.wav")
        if out.exists(): continue
        p = load(Path(f"voices_out/{r['id']}/voice.bin")); t = "Hello, nice to meet you. I can read anything you write."; best = None
        for k in range(3):
            rng = np.random.default_rng(k); ids = np.array([n.tok.encode(punc_norm(t)).ids], np.int64)
            sp = [x for x in gen(n, ids, p["cond_emb"], rng, 14 * ids.shape[1] + 40, 12) if x < N_SPEECH]
            w = finish(n.render(sp, p, np.random.default_rng(5))); e = sum(a != b for a, b in zip(W.NORM(t).split(), W.NORM(sc.text(w, 24000)).split() + ["-"] * 9))
            if best is None or e < best[0]: best = (e, w)
            if e == 0: break
        sf.write(out, best[1], 24000); m = mos(best[1]); print(r["id"], "errors", best[0], "background %.2f" % m[1], "%.1fs" % (len(best[1]) / 24000), flush=True)
    from hindi import ids as hid, phon
    table = dict(l.rstrip("\n").split("\t") for l in open("hindi-data/hindi_words.txt", encoding="utf-8"))
    s = ort.InferenceSession("data/kokoro/model_store16.onnx")
    for v in ("hf_alpha", "hf_beta", "hm_omega", "hm_psi"):
        st = np.fromfile(f"data/kokoro/{v}.bin", "<f4").reshape(-1, 1, 256); x = hid(phon("नमस्ते, आपसे मिलकर अच्छा लगा। आप जो लिखेंगे, मैं वही पढ़ सकता हूँ।".replace("सकता", "सकती" if v[1] == "f" else "सकता"), table))
        sf.write(f"voices_out/{v}.wav", finish(s.run(None, {"input_ids": np.array([x], np.int64), "style": st[len(x) - 2], "speed": np.ones(1, np.float32)})[0].ravel()), 24000)


if __name__ == "__main__":
    main()
