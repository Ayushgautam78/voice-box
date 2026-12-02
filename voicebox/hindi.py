"""Devanagari to the phonemes Kokoro was trained on: a pronunciation list for common words, rules for the rest."""
import re
import unicodedata

C = dict(zip("कखगघङचछजझञटठडढणतथदधनपफबभमयरलवशषसहळ",
    "k kʰ ɡ ɡʰ ŋ c cʰ ɟ ɟʰ ɲ ʈ ʈʰ ɖ ɖʰ ɳ t tʰ d dʰ n p pʰ b bʰ m j ɾ l ʋ ʃ ʂ s h ɭ".split()))
C.update({"क़": "q", "ख़": "x", "ग़": "ɣ", "ज़": "z", "ड़": "ɽ", "ढ़": "ɽʰ", "फ़": "f", "य़": "j"})
V = {"अ": "ʌ", "आ": "aː", "इ": "ɪ", "ई": "iː", "उ": "ʊ", "ऊ": "uː", "ऋ": "ɾɪ", "ए": "eː", "ऐ": "ɛː", "ओ": "oː", "औ": "ɔː", "ऑ": "ɔ", "ऍ": "æ"}
M = {"ा": "aː", "ि": "ɪ", "ी": "iː", "ु": "ʊ", "ू": "uː", "ृ": "ɾɪ", "े": "eː", "ै": "ɛː", "ो": "oː", "ौ": "ɔː", "ॉ": "ɔ", "ॅ": "æ"}
NUK = {"क": "क़", "ख": "ख़", "ग": "ग़", "ज": "ज़", "ड": "ड़", "ढ": "ढ़", "फ": "फ़", "य": "य़"}
DIGITS = "शून्य एक दो तीन चार पाँच छह सात आठ नौ".split()


def rules(word):
    """Syllable units [consonants, vowel, nasal]; then delete the silent 'a' and mark the main stress."""
    w = unicodedata.normalize("NFD", word)
    u, i = [], 0
    while i < len(w):
        c = w[i]
        if i + 1 < len(w) and w[i + 1] == "़" and c in NUK: c = NUK[c]; i += 1
        if c in C: u.append([C[c], "ə", ""])
        elif c in V: u.append(["", V[c], ""])
        elif c in M and u: u[-1][1] = M[c]
        elif c == "्" and u: u[-1][1] = ""
        elif c in "ंँ" and u: u[-1][2] = "ं"
        elif c == "ः" and u: u[-1][2] = "h"
        i += 1
    n = len(u)
    if n > 1 and u[-1][1] == "ə" and not u[-1][2] and u[-2][1] != "": u[-1][1] = ""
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
            if not nx: v = v.replace("ː", "") + "̃"
            else: nas = "ŋ" if nx[0] in "kɡ" else "ɲ" if nx[0] in "cɟ" else "ɳ" if nx[0] in "ʈɖ" else "m" if nx[0] in "pbm" else "n"
        out += c + ("ˈ" if j == st else "") + v + nas + ("h" if m == "h" else "")
    return out


def phonemes(text, table):
    out = []
    for t in re.findall(r"[ऀ-ॣ॰-ॿ]+|[0-9०-९]|[।॥.,!?;:—-]", text):
        if len(t) == 1 and t.isdigit():
            t = DIGITS[int(t)]
        out.append("." if t in "।॥" else "," if t == "-" else t if t in ".,!?;:—" else table.get(t) or rules(t))
    return re.sub(r" ([.,!?;:])", r"", " ".join(out))


def ids(ps, vocab):
    return [0] + [vocab[c] for c in ps if c in vocab][:500] + [0]
