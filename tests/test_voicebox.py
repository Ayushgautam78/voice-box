"""Fast checks that need no model download. Run: python -m pytest, or python tests/test_voicebox.py"""
import http.server
import json
import os
import sys
import tempfile
import threading
import urllib.error
import urllib.request
from pathlib import Path

import numpy as np

sys.path.insert(0, str(Path(__file__).parent.parent))
os.environ["VOICEBOX_HOME"] = tempfile.mkdtemp()
from voicebox import Problem, Tone, VoiceBox, audio, packs, server  # noqa: E402
from voicebox.engine import Natural, chunks  # noqa: E402
from voicebox.words import errors  # noqa: E402


def test_words():
    assert errors("I am at platform number seven [laugh], near the river bank.", " I'm at platform number 7 near the riverbank") == 0
    assert errors("Twenty five people paid 1,200 rupees", "25 people paid 1200 rupees.") == 0
    assert errors("The quick brown fox", "The quit brown fox") == 1
    assert errors("rice and milk today", "rice today") == 2
    assert errors("[laugh] hello there", "Hahaha, hello there") == 0


def test_chunks_keep_every_word():
    t = "One two. Three four! " + "word " * 120 + "end. [laugh] Last one?"
    assert " ".join(chunks(t)).split() == t.split() and all(len(c) <= 240 for c in chunks(t))


def test_natural_pacing():
    assert Natural.pause("Really?", 40) > Natural.pause("Stop.", 40) and Natural.pause("word " * 30 + ".", 40) > Natural.pause("Stop.", 40)
    assert Natural.pause("Hi.", 100) > Natural.pause("Hi.", 0) and Natural.speed(0) == 1 > Natural.speed(100) > 0.8
    t = "A short one. " * 30
    assert " ".join(chunks(t, Natural.CHUNK)).split() == t.split()


def test_sound():
    tone = (0.4 * np.sin(2 * np.pi * 220 * np.arange(48000) / 24000)).astype(np.float32)
    for s in (0.7, 1.4):
        y = audio.stretch(tone, s)
        hz = np.sum((y[:-1] < 0) & (y[1:] >= 0)) / (len(y) / 24000)
        assert abs(len(y) - 48000 / s) < 3 and abs(hz - 220) < 6
    out = audio.finish(tone, Tone(noise=0), None)
    assert abs(audio.loudness(out, 24000) + 16) < 1 and np.abs(out).max() < 1
    for bad in (dict(noise=200), dict(speed=9)):
        try:
            Tone(**bad)
            raise AssertionError("accepted")
        except ValueError:
            pass


def test_voices_and_problems():
    vb = VoiceBox(quiet=True)
    vs = vb.voices()
    assert len(vs) >= 30 and len({v["id"] for v in vs}) == len(vs)
    assert all(v.get("hindi") or (packs.DATA / "voices" / v["id"] / "voice.bin").exists() for v in vs)
    en, hi = vb.find("Aarav"), next(v for v in vs if v.get("hindi"))
    assert vb.problem(en, "Hello") is None and vb.problem(hi, "नमस्ते") is None
    assert "Hindi" in vb.problem(en, "नमस्ते") and vb.problem(hi, "Hello") and vb.problem(en, "  ")
    try:
        vb.find("nobody")
        raise AssertionError
    except Problem:
        pass


def test_download_resumes_and_rejects_damage(monkeypatch=None):
    data = np.random.default_rng(1).bytes(300_001)
    import hashlib
    seen = []

    class H(http.server.BaseHTTPRequestHandler):
        def do_GET(self):
            a = int(self.headers.get("Range", "bytes=0-")[6:-1])
            seen.append(a)
            self.send_response(206 if a else 200)
            self.send_header("Content-Length", str(len(data) - a))
            self.end_headers()
            self.wfile.write(data[a: a + 100_000] if len(seen) == 1 else (b"x" + data[a + 1:]) if len(seen) == 2 else data[a:])

        def log_message(self, *a):
            pass
    s = http.server.ThreadingHTTPServer(("127.0.0.1", 0), H)
    threading.Thread(target=s.serve_forever, daemon=True).start()
    real, sleep = packs.manifest, packs.time.sleep
    packs.manifest = lambda: {"base_url": f"http://127.0.0.1:{s.server_port}", "packs": [{"id": "t", "name": "T", "files": [{"name": "t.bin", "size": len(data), "sha256": hashlib.sha256(data).hexdigest()}]}]}
    packs.time.sleep = lambda x: None
    try:
        assert (packs.ensure("t", True) / "t.bin").read_bytes() == data
        assert seen[0] == 0 and seen[1] == 100_000 and seen[2] == 0  # cut, resumed with damage, fetched afresh
    finally:
        packs.manifest, packs.time.sleep = real, sleep


def test_server_access():
    class Fake(VoiceBox):
        def speak(self, text, *a, progress=None, **k):
            progress(50, "x")
            return np.zeros(2400, np.float32)

    def call(port, m, p, body=None, **h):
        r = urllib.request.Request(f"http://127.0.0.1:{port}{p}", method=m, data=json.dumps(body).encode() if body is not None else None, headers=h)
        try:
            with urllib.request.urlopen(r) as x:
                return x.status, x.read()
        except urllib.error.HTTPError as e:
            return e.code, e.read()
    local = server.make("127.0.0.1", 0, Fake(quiet=True))
    threading.Thread(target=local.serve_forever, daemon=True).start()
    p = local.server_port
    assert call(p, "POST", "/v1/speech", {"text": "hi"})[1][:4] == b"RIFF"
    assert call(p, "GET", "/v1/voices", Origin="https://evil.example")[0] == 403
    assert call(p, "GET", "/v1/voices", Host="evil.example")[0] == 403
    assert call(p, "POST", "/v1/speech", {"text": "hi", "speed": "x"})[0] == 400 and call(p, "POST", "/v1/speech", {"text": "hi", "style": "x"})[0] == 400 and call(p, "POST", "/v1/speech", {"text": "hi", "style": "natural", "calm": 300})[0] == 400 and call(p, "POST", "/v1/speech", [1])[0] == 400
    assert call(p, "POST", "/v1/speech", {"text": "नमस्ते"})[0] == 422
    open_ = server.ThreadingHTTPServer(("127.0.0.1", 0), server.handler(server.App(Fake(quiet=True), True)))
    threading.Thread(target=open_.serve_forever, daemon=True).start()
    p, k1, k2 = open_.server_port, server.new_key(), server.new_key()
    assert call(p, "GET", "/v1/voices")[0] == 401 and call(p, "GET", "/v1/voices", Authorization="Bearer vb_no")[0] == 401
    j = json.loads(call(p, "POST", "/v1/jobs", {"input": "hi"}, Authorization=f"Bearer {k1}")[1])
    assert call(p, "GET", f"/v1/jobs/{j['id']}", Authorization=f"Bearer {k2}")[0] == 404
    assert call(p, "GET", f"/v1/jobs/{j['id']}", **{"x-api-key": k1})[0] == 200


if __name__ == "__main__":
    for n, f in list(globals().items()):
        if n.startswith("test_"):
            f()
            print("ok", n)
