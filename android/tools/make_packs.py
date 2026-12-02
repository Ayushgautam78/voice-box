"""Collect the downloadable packages (pack-out/) and the APK's small assets (android-assets/), with sizes and checksums.

  python make_packs.py [base_url]
"""
import hashlib, json, shutil, subprocess, sys, zipfile
from pathlib import Path

N, K, A, O = Path("onnx/nano-in"), Path("data/kokoro"), Path("android-assets"), Path("pack-out")
HI = [("hf_alpha", "Aanya", "Hindi · woman"), ("hf_beta", "Ishita", "Hindi · woman, bright"), ("hm_omega", "Arjun", "Hindi · man"), ("hm_psi", "Dev", "Hindi · man, deep")]
PACKS = [
    ("core", "Voice engine", "Needed for every English voice, with noise removal.",
     [(N / f, f) for f in ("t3_step.fp16.onnx", "t3_embed_text.onnx", "t3_embed_speech.onnx", "flow.fp16.onnx", "hift.fp16.onnx", "t3_cond.fp16.onnx")] + [(Path("tools/dpdfnet2_48k.onnx"), "denoise.onnx")]),
    ("check", "Word checker", "Listens back and fixes missed or wrong words. Recommended.", [(N / f, f) for f in ("asr_enc.fp16.onnx", "asr_dec.fp16.onnx")]),
    ("clone", "Voice cloning", "Make your own voice from a short recording.",
     [(N / f, f) for f in ("s3tok.fp16.onnx", "campplus.fp16.onnx", "ve_mel.onnx", "ve.onnx", "mel24.fp16.onnx")] ),
    ("hindi", "Hindi voices", "Four voices that read हिन्दी.",
     [(K / "model_store16.onnx", "kokoro.onnx"), (Path("hindi-data/hindi_words.txt"), "hindi_words.txt"), (Path("hindi-data/hindi_tokens.txt"), "hindi_tokens.txt")] + [(K / f"{v}.bin", f"{v}.bin") for v, _, _ in HI]),
]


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
    (A / "voices" / "index.jsonl").write_text("".join(json.dumps(r, ensure_ascii=False) + "\n" for r in rows), encoding="utf-8", newline="\n")
    for r in rows:
        w = Path(f"voices_out/{r['id']}.wav")
        if w.exists(): subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", str(w), "-c:a", "libopus", "-b:a", "28k", str(A / "previews" / f"{r['id']}.ogg")], check=True)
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
