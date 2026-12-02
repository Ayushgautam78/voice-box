"""Built-in English voices from CMU ARCTIC / CMU INDIC studio recordings (free for any use with attribution).

For each speaker, three different samples are cleaned, cloned and tried; the one with the fewest word errors (then least noise) is kept.
  python build_voices.py           -> voices_out/<id>/voice.bin + voices_out/report.jsonl
voice.bin (little endian): magic 'VBV1', counts nT3, nPrompt, nFeat (int32); speaker f32[256]; xvector f32[192];
t3 tokens int16; prompt tokens int16; prompt_feat float16 [nFeat*80]. About 85 KB a voice.
"""
import glob, json, re, struct, sys
from pathlib import Path
import jiwer, librosa, numpy as np
from transformers.models.whisper.english_normalizer import EnglishTextNormalizer
import onnx_clone as C
import wer as W
from clean import denoise, mos
from onnx_tts import N_SPEECH, Nano, punc_norm
from stall import gen, squeeze

A, I = "data/arctic/cmu_us_%s_arctic", "data/indic/cmu_indic_%s"
VOICES = [  # id, folder, name, accent
    ("aarav", A % "ksp", "Aarav", "Indian English"), ("ananya", A % "slp", "Ananya", "Indian English, Marathi"),
    ("kabir", A % "aup", "Kabir", "Indian English, Marathi"), ("meera", A % "axb", "Meera", "Indian English"),
    ("rohan", A % "gka", "Rohan", "Indian English"), ("vikram", A % "rxr", "Vikram", "Indian English"),
    ("lakshmi", I % "tam_sdr", "Lakshmi", "South Indian, Tamil"), ("kavya", I % "tel_sk", "Kavya", "South Indian, Telugu"),
    ("divya", I % "tel_ss", "Divya", "South Indian, Telugu"), ("sravani", I % "tel_kpn", "Sravani", "South Indian, Telugu"),
    ("nandini", I % "kan_plv", "Nandini", "South Indian, Kannada"), ("riya", I % "ben_rm", "Riya", "Indian, Bengali"),
    ("simran", I % "pan_amp", "Simran", "Indian, Punjabi"), ("hetal", I % "guj_kt", "Hetal", "Indian, Gujarati"),
    ("jinal", I % "guj_dp", "Jinal", "Indian, Gujarati"), ("dhruvi", I % "guj_ad", "Dhruvi", "Indian, Gujarati"),
    ("aditi", I % "hin_ab", "Aditi", "Indian, Hindi speaker"),
    ("daniel", A % "bdl", "Daniel", "American"), ("emma", A % "slt", "Emma", "American"), ("james", A % "rms", "James", "American"),
    ("claire", A % "clb", "Claire", "American"), ("liam", A % "jmk", "Liam", "Canadian"), ("angus", A % "awb", "Angus", "Scottish"),
    ("ethan", A % "aew", "Ethan", "American"), ("henry", A % "ahw", "Henry", "German accent"), ("sofia", A % "eey", "Sofia", "American"),
    ("max", A % "fem", "Max", "Accented English"), ("olivia", A % "ljm", "Olivia", "American"), ("grace", A % "lnh", "Grace", "American"),
]
W.NORM = EnglishTextNormalizer({})
T = ["Please remember to bring your passport, two photographs and the signed form.",
     "The train to Mumbai leaves at seven in the evening from platform number three.",
     "She opened the window, looked outside and smiled at the children."]


def english(d):
    """Wav files whose prompt is in English, with the ids that exist on disk."""
    out = []
    for line in open(f"{d}/etc/txt.done.data", encoding="utf-8", errors="ignore"):
        m = re.match(r'\(\s*(\S+)\s+"(.*)"\s*\)', line)
        if m and m[2].isascii() and Path(f"{d}/wav/{m[1]}.wav").exists():
            out.append(f"{d}/wav/{m[1]}.wav")
    return out


def sample(files, start):
    out, n = [], 0
    for f in files[start:]:
        w, _ = librosa.load(f, sr=24000)
        w, _ = librosa.effects.trim(w, top_db=35)
        out += [w, np.zeros(4800, np.float32)]
        n += len(w) + 4800
        if n > 17 * 24000:
            break
    return np.concatenate(out)


def parts(cl, a):
    """The pieces of a voice, before T3 conditioning (which the phone runs itself)."""
    keep = {}
    run = cl.cond.run
    class Tap:
        def run(self, o, f): keep.update(f); return run(o, f)
    cl.cond, old = Tap(), cl.cond
    try: prof = cl.clone(a, 24000)
    finally: cl.cond = old
    return prof, keep


def save(d, prof, keep):
    t3, pt, ft = keep["prompt_tokens"][0], prof["prompt_token"][0], prof["prompt_feat"][0]
    d.mkdir(parents=True, exist_ok=True)
    (d / "voice.bin").write_bytes(b"VBV1" + struct.pack("<3i", len(t3), len(pt), len(ft)) + keep["speaker_emb"].astype("<f4").tobytes()
        + prof["xvector"].astype("<f4").tobytes() + t3.astype("<i2").tobytes() + pt.astype("<i2").tobytes() + ft.astype("<f2").tobytes())


def main():
    D, out = Path("onnx/nano-in"), Path("voices_out")
    out.mkdir(exist_ok=True)
    cl, n, sc = C.Cloner(D), Nano(D, threads=6), W.Scorer()
    rep = open(out / "report.jsonl", "a", encoding="utf-8")
    for vid, folder, name, accent in VOICES:
        if (out / vid / "voice.bin").exists(): continue
        fs = english(folder) or sorted(glob.glob(f"{folder}/wav/*.wav"))
        eng = bool(english(folder)); best = None
        for k in (0, 40, 120):
            a = squeeze(denoise(sample(fs, min(k, max(0, len(fs) - 12)))), 24000)
            prof, keep = parts(cl, a); pairs, bg = [], []
            for i, t in enumerate(T):
                rng = np.random.default_rng(i); ids = np.array([n.tok.encode(punc_norm(t)).ids], np.int64)
                sp = [x for x in gen(n, ids, prof["cond_emb"].astype(np.float32), rng, 14 * ids.shape[1] + 40, 12) if x < N_SPEECH]
                w = n.render(sp, prof, np.random.default_rng(5)); w = w / abs(w).max() * .8
                pairs.append((t, sc.text(w, 24000))); bg.append(mos(w))
            o = jiwer.process_words([W.NORM(a) for a, _ in pairs], [W.NORM(b) or "x" for _, b in pairs]); m = np.mean(bg, 0)
            r = (o.substitutions + o.deletions + o.insertions, -float(m[2]), k, prof, keep, float(m[1]))
            if best is None or r[:2] < best[:2]: best = r
        f0 = np.nanmedian(np.concatenate([librosa.pyin(librosa.load(f, sr=16000)[0], fmin=60, fmax=400, sr=16000)[0] for f in fs[5:9]]))
        save(out / vid, best[3], best[4])
        row = dict(id=vid, name=name, about=f"{accent} · {'man' if f0 < 165 else 'woman'}", pitch=round(float(f0)), errors=best[0], overall=round(-best[1], 2), background=round(best[5], 2), english_sample=eng, start=best[2])
        rep.write(json.dumps(row) + "\n"); rep.flush(); print(row, flush=True)


if __name__ == "__main__":
    main()
