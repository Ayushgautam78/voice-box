"""Comparing what was said with what was asked for."""
import re

_UNITS = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split()
_TENS = "twenty thirty forty fifty sixty seventy eighty ninety".split()
_SHORT = {"i'm": "i am", "don't": "do not", "it's": "it is", "we'll": "we will", "can't": "cannot", "i'll": "i will", "you're": "you are", "we're": "we are",
          "that's": "that is", "let's": "let us", "i've": "i have", "won't": "will not", "doesn't": "does not", "didn't": "did not", "isn't": "is not", "they're": "they are", "okay": "ok"}
_NOISE = re.compile(r"(ha)+h?|he(he)+|oh|ooh|ah|aah|hm+|huh|ugh|sh+|ahem")


def words(s: str) -> list[str]:
    """Lower-case words without tags or punctuation; numbers become digits and sound-alikes become equal."""
    s = re.sub(r"\[[a-z ,'-]+]|\([a-z ]+\)", " ", s.lower().replace("’", "'"))
    s = re.sub(r"[^a-z0-9' ]", " ", re.sub(r"(?<=\d),(?=\d)", "", s))
    out: list[str] = []
    for w in (x.replace("'", "") for t in s.split() for x in _SHORT.get(t, t).split()):
        if not w:
            continue
        if w in _TENS:
            out.append(str((_TENS.index(w) + 2) * 10))
        elif w in _UNITS[1:10] and out and out[-1] in [str((i + 2) * 10) for i in range(8)]:
            out[-1] = str(int(out[-1]) + _UNITS.index(w))
        elif w in _UNITS:
            out.append(str(_UNITS.index(w)))
        else:
            out.append({"to": "2", "too": "2", "for": "4"}.get(w, w))
    return out


def errors(want: str, got: str) -> int:
    """Wrong, missing or extra words. A performed laugh heard as "haha" is not a mistake when the text asked for it."""
    a, b = words(want), words(got)
    if "[" in want:
        a, b = ([w for w in x if not _NOISE.fullmatch(w)] for x in (a, b))
    if "".join(a) == "".join(b):
        return 0
    row = list(range(len(b) + 1))
    for i, x in enumerate(a, 1):
        nxt = [i]
        for j, y in enumerate(b, 1):
            nxt.append(min(row[j] + 1, nxt[j - 1] + 1, row[j - 1] + (x != y)))
        row = nxt
    return row[-1]
