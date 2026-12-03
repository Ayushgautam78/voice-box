"""Local web API with the same addresses as the phone app, for several devices at once."""
from __future__ import annotations

import hashlib
import hmac
import io
import json
import secrets
import threading
import time
import uuid
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

from . import packs
from .audio import Tone
from . import expressions
from .engine import Problem, VoiceBox

MAX_WAITING, MAX_BODY, MAX_TEXT = 12, 65536, 5000


def _keys() -> Path:
    return packs.home() / "api_keys.txt"


def new_key() -> str:
    """Only the SHA-256 is stored; the key itself is shown once."""
    k = "vb_" + secrets.token_hex(24)
    with open(_keys(), "a", encoding="utf-8") as f:
        f.write(hashlib.sha256(k.encode()).hexdigest() + "\n")
    return k


def owner(key: str | None) -> str | None:
    if not key or not _keys().exists():
        return None
    h, found = hashlib.sha256(key.encode()).hexdigest(), None
    for line in _keys().read_text(encoding="utf-8").split():
        if hmac.compare_digest(line, h):
            found = line[:12]
    return found


class HttpError(Exception):
    def __init__(self, code, msg):
        super().__init__(msg)
        self.code = code


class Job:
    def __init__(self, who):
        self.id, self.owner = str(uuid.uuid4()), who
        self.percent, self.stage, self.wav, self.error, self.code, self.done, self.cancelled = 0, "Waiting in line", None, None, 500, 0.0, False

    def tell(self, percent, stage):
        if self.cancelled:
            raise InterruptedError
        self.percent, self.stage = max(self.percent, min(99, int(percent))), stage

    def state(self):
        s = "done" if self.wav else "failed" if self.error else "working"
        return {"id": self.id, "status": s, "percent": 100 if self.wav else self.percent, "stage": self.error or ("Done" if self.wav else self.stage), **({"error": self.error} if self.error else {})}


class App:
    def __init__(self, vb: VoiceBox, need_key: bool):
        self.vb, self.need_key, self.jobs, self.waiting, self.lock, self.turn = vb, need_key, {}, 0, threading.Lock(), threading.Lock()

    def enqueue(self, body: dict, who: str) -> Job:
        text = str(body.get("text") or body.get("input") or "").strip()
        if not text:
            raise HttpError(400, '"text" is empty')
        if len(text) > MAX_TEXT:
            raise HttpError(413, f'"text" is over {MAX_TEXT} characters')
        if body.get("response_format", "wav") != "wav":
            raise HttpError(400, "Only wav audio is available; send response_format wav")
        try:
            v = self.vb.find(str(body.get("voice", "aarav")))
        except Problem as e:
            raise HttpError(404, f"{e}".replace("Run: voicebox voices", "See GET /v1/voices"))
        if why := self.vb.problem(v, text):
            raise HttpError(422, why)
        ex = str(body.get("expression", ""))
        if ex and expressions.find(ex) is None:
            raise HttpError(400, "Unknown expression. See GET /v1/expressions")
        try:
            tone = Tone(**{k: (float if k == "speed" else int)(body[k]) for k in ("noise", "clarity", "bass", "bright", "speed", "loudness") if k in body})
        except (TypeError, ValueError) as e:
            raise HttpError(400, str(e))
        style, calm = body.get("style", "standard"), body.get("calm", 40)
        if style not in ("standard", "natural"):
            raise HttpError(400, '"style" must be natural or standard')
        if isinstance(calm, bool) or not isinstance(calm, (int, float)) or not 0 <= calm <= 100:
            raise HttpError(400, '"calm" must be from 0 to 100')
        with self.lock:
            if self.waiting >= MAX_WAITING:
                raise HttpError(429, f"Busy: {MAX_WAITING} requests are already waiting. Try again shortly")
            self.waiting += 1
            now = time.time()
            for j in [j for j in self.jobs.values() if j.done and now - j.done > 600]:
                del self.jobs[j.id]
            while len(d := sorted((j for j in self.jobs.values() if j.done), key=lambda j: j.done)) > 8:
                del self.jobs[d[0].id]
            job = Job(who)
            self.jobs[job.id] = job

        def work():
            import soundfile as sf
            try:
                with self.turn:
                    w = self.vb.speak(text, v["id"], ex, tone, progress=job.tell, natural=style == "natural", calm=calm)
                b = io.BytesIO()
                sf.write(b, w, 24000, format="WAV", subtype="PCM_16")
                job.wav = b.getvalue()
            except InterruptedError:
                job.code, job.error = 499, "Cancelled"
            except Problem as e:
                job.code, job.error = 422, str(e)
            except Exception as e:
                job.error = f"Could not make the speech: {e}"
            finally:
                job.done = time.time()
                with self.lock:
                    self.waiting -= 1
        threading.Thread(target=work, daemon=True).start()
        return job


def handler(app: App):
    class H(BaseHTTPRequestHandler):
        protocol_version = "HTTP/1.1"
        timeout = 30

        def log_message(self, *a):
            pass

        def out(self, code, body, kind="application/json"):
            if not isinstance(body, bytes):
                body = json.dumps(body, ensure_ascii=False).encode()
            self.send_response(code)
            self.send_header("Content-Type", kind)
            self.send_header("Content-Length", str(len(body)))
            self.send_header("Connection", "close")
            if app.need_key:  # without keys, other websites must not be able to drive the engine
                self.send_header("Access-Control-Allow-Origin", "*")
                self.send_header("Access-Control-Allow-Headers", "authorization, x-api-key, content-type")
                self.send_header("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS")
            if code == 429:
                self.send_header("Retry-After", "15")
            self.end_headers()
            self.wfile.write(body)
            self.close_connection = True

        def go(self):
            try:
                self.route()
            except HttpError as e:
                self.out(e.code, {"error": str(e)})
            except (BrokenPipeError, ConnectionError):
                pass

        do_GET = do_POST = do_DELETE = do_OPTIONS = go

        def route(self):
            m, p = self.command, self.path.split("?")[0]
            if m == "OPTIONS":
                return self.out(204, b"", "text/plain")
            if not app.need_key:  # local only: refuse other sites that point their name at this computer
                if self.headers.get("Host", "").rsplit(":", 1)[0] not in ("127.0.0.1", "localhost", "[::1]"):
                    raise HttpError(403, "Use http://127.0.0.1")
                if self.headers.get("Origin") and self.headers["Origin"].split("//")[-1] != self.headers.get("Host"):
                    raise HttpError(403, "Cross-site requests need a key. Start with --host 0.0.0.0")
            if m == "GET" and p == "/":
                return self.out(200, (packs.DATA / "console.html").read_bytes(), "text/html; charset=utf-8")
            if m == "GET" and p == "/v1/health":
                return self.out(200, {"status": "ok", "app": "Voice Box", "waiting": app.waiting})
            auth = self.headers.get("Authorization", "")
            who = owner(self.headers.get("x-api-key") or (auth[7:].strip() if auth.lower().startswith("bearer ") else None))
            if not who:
                if app.need_key:
                    raise HttpError(401, "Missing or wrong API key")
                who = "local"
            if m == "GET" and p == "/v1/expressions":
                return self.out(200, {"expressions": expressions.groups(), "names": [*expressions.table(), *expressions.PLAIN]})
            if m == "GET" and p == "/v1/voices":
                return self.out(200, {"voices": [{"id": v["id"], "name": v["name"], "about": v["about"], "language": "hi" if v.get("hindi") else "en"} for v in app.vb.voices()]})
            if m == "GET" and p == "/v1/models":
                return self.out(200, {"object": "list", "data": [{"id": "voicebox", "object": "model"}]})
            if m == "POST" and p in ("/v1/speech", "/v1/audio/speech", "/v1/jobs"):
                job = app.enqueue(self.body(), who)
                if p == "/v1/jobs":
                    return self.out(202, job.state())
                while not job.done:
                    time.sleep(0.05)
                if not job.wav:
                    raise HttpError(job.code, job.error)
                return self.out(200, job.wav, "audio/wav")
            if p.startswith("/v1/jobs/"):
                parts = p[len("/v1/jobs/"):].split("/")
                job = app.jobs.get(parts[0])
                if not job or job.owner != who:
                    raise HttpError(404, "No such job for this key")
                if parts[1:] == [] and m == "GET":
                    return self.out(200, job.state())
                if parts[1:] == [] and m == "DELETE":
                    job.cancelled = True
                    return self.out(200, {"status": "cancelled"})
                if parts[1:] == ["audio"] and m == "GET":
                    if not job.wav:
                        raise HttpError(job.code if job.error else 409, job.error or "Still working")
                    return self.out(200, job.wav, "audio/wav")
            raise HttpError(404, "Not found. Use GET /v1/voices, POST /v1/speech or POST /v1/jobs")

        def body(self):
            try:
                n = int(self.headers.get("Content-Length", 0))
            except ValueError:
                raise HttpError(400, "Bad Content-Length")
            if n < 0 or n > MAX_BODY:
                raise HttpError(413, "Body larger than 64 KB")
            try:
                j = json.loads(self.rfile.read(n))
            except ValueError:
                raise HttpError(400, 'Body must be JSON, for example {"text":"Hello"}')
            if not isinstance(j, dict):
                raise HttpError(400, "Body must be a JSON object")
            return j
    return H


def make(host: str, port: int, vb: VoiceBox | None = None) -> ThreadingHTTPServer:
    need = host not in ("127.0.0.1", "localhost", "::1")
    s = ThreadingHTTPServer((host, port), handler(App(vb or VoiceBox(), need)))
    s.daemon_threads = True
    return s


def serve(host: str, port: int) -> None:
    s = make(host, port)
    if host not in ("127.0.0.1", "localhost", "::1"):
        print("Other devices on your network can connect with a key. The connection is not encrypted, so use a network you trust.")
        if not _keys().exists():
            print("Your key (shown once):", new_key())
    print(f"Voice Box is at http://{host}:{port}  (Ctrl+C to stop)", flush=True)
    s.serve_forever()
