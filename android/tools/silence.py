"""Which speech tokens mean silence? Tokenise real speech and look at each token's loudness relative to its clip."""
import glob, io, collections, numpy as np, librosa, onnxruntime as ort, pyarrow.parquet as pq
s = ort.InferenceSession("onnx/nano-in/s3tok.fp16.onnx", providers=["CPUExecutionProvider"])
lv = collections.defaultdict(list)
clips = [librosa.load(f, sr=16000)[0] for k in ("slp", "ksp", "axb", "aup", "slt", "bdl") for f in sorted(glob.glob(f"data/arctic/cmu_us_{k}_arctic/wav/*.wav"))[40:80]]
for r in pq.read_table("data/cv/train-00000.parquet", columns=["audio"]).slice(500, 250).to_pylist():
    try: clips.append(librosa.load(io.BytesIO(r["audio"]["bytes"]), sr=16000)[0])
    except Exception: pass
for w in clips:
    w = np.concatenate([np.zeros(3200, np.float32) + w[:3200] * 0, w])[:16000 * 15] if len(w) > 8000 else None
    if w is None: continue
    t = s.run(None, {"wav": w[None].astype(np.float32)})[0][0]
    e = np.array([np.sqrt((w[i * 640:(i + 1) * 640] ** 2).mean() + 1e-12) for i in range(len(t))]); e = 20 * np.log10(e / np.percentile(e, 95))
    for a, b in zip(t, e): lv[int(a)].append(b)
sil = sorted(k for k, v in lv.items() if len(v) >= 4 and np.percentile(v, 80) < -28)
tot = sum(map(len, lv.values())); print(len(clips), "clips", len(lv), "ids seen;", len(sil), "silent ids cover", round(100 * sum(len(lv[k]) for k in sil) / tot, 1), "% of audio")
np.save("silent_ids.npy", np.array(sil)); print(sil)
