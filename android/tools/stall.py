import librosa, numpy as np, sys
from pathlib import Path
import wer as W, onnx_tts as O
from onnx_tts import Nano, punc_norm, N_SPEECH, START, STOP
import onnx_clone as C
SIL = np.load("silent_ids.npy"); SS = set(SIL.tolist())
def squeeze(x, sr, keep=0.25):
    """Cut silent gaps longer than keep seconds (20 ms frames, 35 dB under the loud parts)."""
    h = sr // 50; n = len(x) // h; e = np.sqrt((x[:n * h].reshape(n, h) ** 2).mean(1) + 1e-12); q = 20 * np.log10(e / np.percentile(e, 95)) < -35
    out, run = [], 0
    for i in range(n):
        run = run + 1 if q[i] else 0
        if run <= keep * 50: out.append(x[i * h:(i + 1) * h])
    return np.concatenate(out)
def gen(n, ids, cond, rng, cap, limit):
    x = np.concatenate([cond, n.etext.run(None, {"ids": ids})[0], n.espeech.run(None, {"ids": np.array([[START]], np.int64)})[0]], 1)
    pk = pv = np.zeros((12, 1, 12, 0, 64), np.float32); out, prev, run = [], [START], 0
    for _ in range(cap):
        lg, pk, pv = n.step.run(None, {"inputs_embeds": x, "past_k": pk, "past_v": pv}); l = lg[0].copy()
        if limit and run >= limit: l[SIL] = -1e9
        t = O.sample(l, prev, rng, temperature=.75)
        if t == STOP: break
        run = run + 1 if t in SS else 0
        out.append(t); prev.append(t); x = n.espeech.run(None, {"ids": np.array([[t]], np.int64)})[0]
    return out
if __name__ == "__main__":
    D = Path("onnx/nano-in"); cl = C.Cloner(D, tok="s3tok.fp16.onnx"); n, sc = Nano(D, threads=6, t3="t3_step.fp16.onnx", flow="flow.fp16.onnx"), W.Scorer()
    B = "Hello everyone. Please remember to bring your passport, two photographs and the signed form."
    for r in ("ref/cv_female1.wav", "ref/me48.wav"):
        a, sr = librosa.load(r, sr=None); raw, sq = cl.clone(a, sr), cl.clone(squeeze(a, sr), sr)
        for name, p, lim in (("now", raw, 0), ("pause limit", raw, 12), ("squeeze", sq, 0), ("both", sq, 12)):
            for t in (B, B + " [laugh]", "[laugh] " + B):
                for seed in (0, 1):
                    rng = np.random.default_rng(seed); ids = np.array([n.tok.encode(punc_norm(t)).ids], np.int64); cap = 14 * ids.shape[1] + 40
                    sp = gen(n, ids, p["cond_emb"].astype(np.float32), rng, cap, lim); w = n.render([x for x in sp if x < N_SPEECH], p, rng)
                    tail = [x in SS for x in sp[-40:]]
                    print(f"{r[4:9]} {name:11} {len(sp)}/{cap} silent tail {sum(tail)}/40 | {t[:7]}..{t[-7:]} | {sc.text(w, 24000)}", flush=True)
