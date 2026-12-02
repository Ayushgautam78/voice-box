"""Devanagari -> Kokoro phonemes: a pronunciation list for common words, rules for the rest.

  python hindi.py build   writes hindi-data/hindi_words.txt (word<TAB>phonemes) and hindi-data/hindi_tokens.txt; prints rule accuracy
  python hindi.py test    speaks test sentences with the four voices and measures word errors
"""
import json, re, sys
import numpy as np

C = dict(zip("कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसहळ",
    "k kʰ ɡ ɡʰ ŋ c cʰ ɟ ɟʰ ɲ ʈ ʈʰ ɖ ɖʰ ɳ t tʰ d dʰ n p pʰ b bʰ m j ɾ l ʋ ʃ ʂ s h ɭ".split()))
C.update({"क़": "q", "ख़": "x", "ग़": "ɣ", "ज़": "z", "ड़": "ɽ", "ढ़": "ɽʰ", "फ़": "f", "य़": "j"})
V = {"अ": "ʌ", "आ": "aː", "इ": "ɪ", "ई": "iː", "उ": "ʊ", "ऊ": "uː", "ऋ": "ɾɪ", "ए": "eː", "ऐ": "ɛː", "ओ": "oː", "औ": "ɔː", "ऑ": "ɔ", "ऍ": "æ"}
M = {"ा": "aː", "ि": "ɪ", "ी": "iː", "ु": "ʊ", "ू": "uː", "ृ": "ɾɪ", "े": "eː", "ै": "ɛː", "ो": "oː", "ौ": "ɔː", "ॉ": "ɔ", "ॅ": "æ"}
NUK = {"क": "क़", "ख": "ख़", "ग": "ग़", "ज": "ज़", "ड": "ड़", "ढ": "ढ़", "फ": "फ़", "य": "य़"}
DIGITS = "शून्य एक दो तीन चार पाँच छह सात आठ नौ".split()


def rules(word):
    """Syllable units [consonants, vowel, nasal]; then delete the silent 'a' and mark the main stress."""
    import unicodedata
    w = unicodedata.normalize("NFD", word)
    u, i = [], 0
    while i < len(w):
        c = w[i]
        if i + 1 < len(w) and w[i + 1] == "़" and c in NUK: c = unicodedata.normalize("NFC", NUK[c]); c = NUK[w[i]]; i += 1
        if c in C: u.append([C[c], "ə", ""])
        elif c in V: u.append(["", V[c], ""])
        elif c in M and u: u[-1][1] = M[c]
        elif c == "्" and u: u[-1][1] = ""
        elif c in "ंँ" and u: u[-1][2] = "ं"
        elif c == "ः" and u: u[-1][2] = "h"
        i += 1
    n = len(u)
    if n > 1 and u[-1][1] == "ə" and not u[-1][2] and not (n > 1 and u[-2][1] == ""): u[-1][1] = ""
    k = n - 2
    while k > 0:  # schwa between two vowel-bearing syllables drops
        if u[k][1] == "ə" and not u[k][2] and u[k - 1][1] and u[k + 1][1] and u[k][0]: u[k][1] = ""; k -= 1
        k -= 1
    vow = [j for j in range(n) if u[j][1]]
    heavy = [j for j in vow if "ː" in u[j][1]]
    st = (heavy[0] if heavy and heavy[0] != vow[-1] else vow[0]) if vow else -1
    out = ""
    for j, (c, v, m) in enumerate(u):
        if v == "ə" and j == st: v = "ʌ"
        if j == n - 1 and v in ("iː", "uː") and len(vow) > 1: v = v[0]
        nas = ""
        if m == "ं":
            nx = u[j + 1][0] if j + 1 < n else ""
            if not nx or j + 1 < n and False: v = v.replace("ː", "") + "̃"
            else: nas = "ŋ" if nx[0] in "kɡ" else "ɲ" if nx[0] in "cɟ" else "ɳ" if nx[0] in "ʈɖ" else "m" if nx[0] in "pbm" else "n"
            if "ː" in v and not nas.strip("n") and nx: pass
        out += c + ("ˈ" if j == st else "") + v + nas + ("h" if m == "h" else "")
    return out


def fix(ps):
    """espeak (tie ^) -> the symbols Kokoro was trained on."""
    for a, b in [("a^ɪ", "I"), ("a^ʊ", "W"), ("d^z", "ʣ"), ("d^ʒ", "ʤ"), ("e^ɪ", "A"), ("o^ʊ", "O"), ("ə^ʊ", "Q"), ("s^s", "S"), ("t^s", "ʦ"), ("t^ʃ", "ʧ"), ("ɔ^ɪ", "Y")]:
        ps = ps.replace(a, b)
    return ps.replace("^", "").replace("-", "").replace("r.", "ɽ").strip()


def espeak(words):
    import espeakng_loader
    from phonemizer.backend.espeak.wrapper import EspeakWrapper
    EspeakWrapper.set_library(espeakng_loader.get_library_path()); EspeakWrapper.set_data_path(espeakng_loader.get_data_path())
    from phonemizer.backend import EspeakBackend
    b = EspeakBackend("hi", preserve_punctuation=True, with_stress=True, tie="^", language_switch="remove-flags")
    return [fix(x) for x in b.phonemize(words, strip=True)]


VOCAB = json.load(open("data/kokoro/tokenizer.json", encoding="utf-8"))["model"]["vocab"]


def phon(text, table):
    out = []
    for t in re.findall(r"[ऀ-ॣ०-ॿ]+|\d|[।॥.,!?;:—-]", text):
        if t.isdigit() and len(t) == 1: t = DIGITS[int(t)]
        if t in "।॥": out.append("."); continue
        if t in ".,!?;:—-": out.append("," if t in "-" else t); continue
        out.append(table.get(t) or rules(t))
    return re.sub(r" ([.,!?;:])", r"\1", " ".join(out))


def ids(ps): return [0] + [VOCAB[c] for c in ps if c in VOCAB][:508] + [0]


TEST = ["नमस्ते, आज हम एक नई कहानी शुरू करते हैं।", "मेरा नाम आयुष है और मैं भारत से हूँ।", "कृपया अपना पासपोर्ट और दो तस्वीरें साथ लाना मत भूलिए।",
        "कल सुबह बारिश होगी इसलिए छाता लेकर जाना।", "मेरी दादी गाँव की बहुत अच्छी कहानियाँ सुनाती हैं।", "डॉक्टर ने उन्हें रोज़ तीस मिनट चलने और पानी पीने को कहा।"]

if __name__ == "__main__":
    if sys.argv[1] == "build":
        from wordfreq import top_n_list
        ws = [w for w in top_n_list("hi", 30000) if re.fullmatch(r"[ऀ-ॣ॰-ॿ]+", w)]
        corpus = open("data/indic/cmu_indic_hin_ab/etc/txt.done.data", encoding="utf-8").read()
        ws = list(dict.fromkeys(ws + re.findall(r"[ऀ-ॣ॰-ॿ]+", corpus) + [w for t in TEST for w in re.findall(r"[ऀ-ॣ॰-ॿ]+", t)] + DIGITS))
        ps = espeak(ws)
        keep = [(w, p) for w, p in zip(ws, ps) if p and "\t" not in p and " " not in w]
        plain = lambda s: re.sub("[ˈˌː̪]", "", s)
        print(len(keep), "words; rules exact %.0f%%, same sounds ignoring stress/length %.0f%%" % (100 * np.mean([rules(w) == p for w, p in keep]), 100 * np.mean([plain(rules(w)) == plain(p) for w, p in keep])))
        for w, p in keep[200:215]: print("  ", w, p, rules(w))
        print("not in vocabulary:", sorted({c for _, p in keep for c in p if c not in VOCAB and c != " "}))
        open("hindi-data/hindi_words.txt", "w", encoding="utf-8", newline="\n").write("".join(f"{w}\t{p}\n" for w, p in keep))
        open("hindi-data/hindi_tokens.txt", "w", encoding="utf-8", newline="\n").write("".join(f"{i}\t{c}\n" for c, i in VOCAB.items()))
    else:
        import jiwer, librosa, onnxruntime as ort, soundfile as sf, time
        from faster_whisper import WhisperModel
        from clean import mos, denoise
        table = dict(l.rstrip("\n").split("\t") for l in open("hindi-data/hindi_words.txt", encoding="utf-8"))
        asr = WhisperModel("large-v3-turbo", device="cpu", compute_type="int8")
        norm = lambda s: re.sub(r"[^ऀ-ॿ ]", " ", s.replace("़", "").replace("ँ", "ं").replace("।", " ")).split()
        for f in sys.argv[2:] or ["model_fp16.onnx", "model_quantized.onnx"]:
            s = ort.InferenceSession(f"data/kokoro/{f}")
            for mode in ("espeak", "mine", "rules"):
                for v in ("hf_alpha", "hf_beta", "hm_omega", "hm_psi") if mode == "mine" else ("hf_alpha", "hm_omega"):
                    st = np.fromfile(f"data/kokoro/{v}.bin", "<f4").reshape(-1, 1, 256); e = n = 0; ms = []; t0 = time.time(); au = 0; heard = []
                    for i, t in enumerate(TEST):
                        p = espeak([t])[0] if mode == "espeak" else phon(t, table if mode == "mine" else {})
                        x = ids(p); w = s.run(None, {"input_ids": np.array([x], np.int64), "style": st[len(x) - 2], "speed": np.ones(1, np.float32)})[0].ravel(); au += len(w) / 24000
                        if mode == "mine": sf.write(f"out/hi_{v}_{i}.wav", w, 24000)
                        ms.append((w, t, p))
                    gen_s = time.time() - t0
                    for w, t, p in ms:
                        h = " ".join(q.text for q in asr.transcribe(librosa.resample(w.astype(np.float32), orig_sr=24000, target_sr=16000), language="hi", beam_size=3)[0])
                        a, b = norm(t), norm(h); o = jiwer.process_words(" ".join(a), " ".join(b) or "x"); e += o.substitutions + o.deletions + o.insertions; n += len(a); heard.append(h.strip())
                    m = np.mean([mos(w) for w, _, _ in ms], 0)
                    print(f"{f} {mode} {v}: word errors {e}/{n}  overall {m[2]:.2f} background {m[1]:.2f}  speed {gen_s / au:.2f}x", heard[:2] if mode == "mine" else "", flush=True)
