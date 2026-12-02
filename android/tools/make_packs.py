"""Collect the downloadable packages (pack-out/) and the APK's small assets (android-assets/), with sizes and checksums.

  python make_packs.py [base_url]
"""
import hashlib, json, shutil, subprocess, sys, zipfile
from pathlib import Path

T, N, K, A, O = Path("onnx/nat"), Path("onnx/nano-in"), Path("data/kokoro"), Path("android-assets"), Path("pack-out")
HI = [("hf_alpha", "Aanya", "Hindi · woman"), ("hf_beta", "Ishita", "Hindi · woman, bright"), ("hm_omega", "Arjun", "Hindi · man"), ("hm_psi", "Dev", "Hindi · man, deep")]
PACKS = [
    ("core", "Voice engine", "Required",
     [(N / f, f) for f in ("t3_step.fp16.onnx", "t3_embed_text.onnx", "t3_embed_speech.onnx", "flow.fp16.onnx", "hift.fp16.onnx", "t3_cond.fp16.onnx")] + [(Path("tools/dpdfnet2_48k.onnx"), "denoise.onnx")]),
    ("natural", "Natural talking", "Optional · 8 GB memory or more",
     [(T / f, f) for f in ("nat_step.q8.onnx", "nat_embed_text.onnx", "nat_embed_speech.onnx", "nat_cond.fp16.onnx")]),
    ("check", "Word checker", "Recommended", [(N / f, f) for f in ("asr_enc.fp16.onnx", "asr_dec.fp16.onnx")]),
    ("clone", "Voice cloning", "Optional",
     [(N / f, f) for f in ("s3tok.fp16.onnx", "campplus.fp16.onnx", "ve_mel.onnx", "ve.onnx", "mel24.fp16.onnx")] ),
    ("hindi", "Hindi voices", "Optional",
     [(K / "model_store16.onnx", "kokoro.onnx"), (Path("hindi-data/hindi_words.txt"), "hindi_words.txt"), (Path("hindi-data/hindi_tokens.txt"), "hindi_tokens.txt")] + [(K / f"{v}.bin", f"{v}.bin") for v, _, _ in HI]),
]

COLORS = {'meera': '#FF8FA3', 'rohan': '#3DCCC7', 'vikram': '#B8C0FF', 'ananya': '#F9A03F', 'kabir': '#90BE6D', 'riya': '#E63946', 'simran': '#5E60CE', 'jinal': '#06AED5', 'dhruvi': '#FFD23F', 'aditi': '#9BC53D', 'kavya': '#F15BB5', 'divya': '#7B2CBF', 'sravani': '#4CC9F0', 'nandini': '#80B918', 'hf_alpha': '#00B4D8', 'hf_beta': '#FFC6FF', 'hm_omega': '#F3722C', 'hm_psi': '#43AA8B', 'daniel': '#4D96FF', 'emma': '#FF6B6B', 'james': '#FFCA3A', 'claire': '#8AC926', 'liam': '#EF233C', 'ethan': '#70D6FF', 'henry': '#A78BFA', 'sofia': '#FFADAD', 'max': '#2EC4B6', 'olivia': '#E07A5F', 'grace': '#B5E48C', 'aarav': '#FFB627', 'lakshmi': '#1FA08F', 'angus': '#5B8DEF'}  # each voice's colour, from its icon


def main():
    Path("hindi-data").mkdir(exist_ok=True)
    for f in ("hindi_words.txt", "hindi_tokens.txt"):
        if (A / f).exists(): shutil.move(str(A / f), f"hindi-data/{f}")
    shutil.rmtree(A / "models", ignore_errors=True)
    O.mkdir(exist_ok=True)
    packs = []
    for pid, name, about, files in PACKS:
        items = []
        for src, dst in files:
            if not (O / dst).exists() or (O / dst).stat().st_size != src.stat().st_size or (O / dst).stat().st_mtime < src.stat().st_mtime: shutil.copy2(src, O / dst)
            items.append({"name": dst, "size": src.stat().st_size, "sha256": hashlib.sha256(src.read_bytes()).hexdigest()})
        packs.append({"id": pid, "name": name, "about": about, "files": items})
        print(pid, sum(i["size"] for i in items) // 10**6, "MB")
    (A / "packs.json").write_text(json.dumps({"base_url": sys.argv[1] if len(sys.argv) > 1 else "", "packs": packs}), newline="\n")
    # voices that passed their tests
    shutil.rmtree(A / "voices", ignore_errors=True)
    (A / "previews").mkdir(exist_ok=True)
    (A / "voices").mkdir()
    rows = []
    for l in open("voices_out/report.jsonl", encoding="utf-8"):
        r = json.loads(l)
        if r["errors"] > 1:
            print("left out", r["id"], "word errors", r["errors"]); continue
        ab = r["about"]
        # only accents the ARCTIC / INDIC pages document, or that I can trace, are named
        if r["id"] in ("ethan", "henry", "sofia", "max", "olivia", "grace"): ab = "English · " + ab.split(" · ")[1]
        group = "South Indian" if "South Indian" in ab else "Indian regions" if any(x in ab for x in ("Marathi", "Bengali", "Punjabi", "Gujarati", "Hindi speaker")) else "Indian" if "Indian" in ab else "World"
        rows.append({"id": r["id"], "name": r["name"], "about": ab, "group": group})
        (A / "voices" / r["id"]).mkdir()
        shutil.copy2(f"voices_out/{r['id']}/voice.bin", A / "voices" / r["id"] / "voice.bin")
    order = ["Indian", "Indian regions", "South Indian", "Hindi", "World"]
    rows += [{"id": v, "name": n, "about": a, "group": "Hindi", "hindi": True} for v, n, a in HI]
    rows.sort(key=lambda r: order.index(r["group"]))
    for r in rows: r["color"] = COLORS[r["id"]]
    (A / "voices" / "index.jsonl").write_text("".join(json.dumps(r, ensure_ascii=False) + "\n" for r in rows), encoding="utf-8", newline="\n")
    for r in rows:
        for k in (r["id"], r["id"] + "_n"):
            w = Path(f"voices_out/{k}.wav")
            if w.exists(): subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(w), "-c:a", "libopus", "-b:a", "28k", str(A / "previews" / f"{k}.ogg")], check=True)
    print(len(rows), "voices;", "APK assets", sum(f.stat().st_size for f in A.rglob("*") if f.is_file()) // 1000, "KB")
    # the PC package carries the same small files
    P = Path("../voice-box/voicebox/data")
    shutil.rmtree(P, ignore_errors=True)
    P.mkdir(parents=True)
    for f in ("packs.json", "bpe_vocab.txt", "silent_tokens.txt", "console.html"): shutil.copy2(A / f, P / f)
    shutil.copy2(N / "tokenizer.json", P / "tokenizer.json")
    shutil.copytree(A / "voices", P / "voices")
    if "--zip" in sys.argv:
        with zipfile.ZipFile("../VoiceBox-Package.zip", "w", zipfile.ZIP_STORED) as z:
            for f in sorted(O.iterdir()): z.write(f, f.name)
        print("zip", Path("../VoiceBox-Package.zip").stat().st_size // 10**6, "MB")


if __name__ == "__main__":
    main()
