"""Command line. Every command prints plain results, so people and AI agents can both use it."""
from __future__ import annotations

import argparse
import json
import shutil
import sys
from pathlib import Path

from . import __version__, packs


def main(argv: list[str] | None = None) -> int:
    for s in (sys.stdout, sys.stderr):
        if hasattr(s, "reconfigure"):
            s.reconfigure(encoding="utf-8", errors="replace")
    ap = argparse.ArgumentParser(prog="voicebox", description="Text to speech and voice cloning on your own computer.")
    ap.add_argument("--version", action="version", version=__version__)
    sub = ap.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("say", help="speak text into a WAV file")
    p.add_argument("text", nargs="?", help='the text, or "-" to read standard input')
    p.add_argument("--file", help="read the text from a UTF-8 file instead")
    p.add_argument("-v", "--voice", default="aarav")
    p.add_argument("-o", "--out", default="voicebox.wav")
    p.add_argument("--expression", default="", help="how the whole text is delivered; list: voicebox expressions")
    p.add_argument("--natural", action="store_true", help="talk like a person instead of reading (larger, slower engine)")
    p.add_argument("--calm", type=int, default=40, help="with --natural: 0 lively to 100 very calm")
    p.add_argument("--no-check", action="store_true", help="faster: do not listen back for wrong words")
    for n, t, d in (("noise", int, 70), ("clarity", int, 35), ("bass", int, 0), ("bright", int, 20), ("speed", float, 1.0), ("loudness", int, -16)):
        p.add_argument(f"--{n}", type=t, default=d)
    p = sub.add_parser("voices", help="list voices")
    p.add_argument("--json", action="store_true")
    sub.add_parser("expressions", help="list every tag that can be written in the text")
    p = sub.add_parser("clone", help="make a voice from a recording")
    p.add_argument("recording")
    p.add_argument("--name", required=True)
    p.add_argument("--i-have-permission", action="store_true", help="confirm it is your voice, or you have clear permission")
    p = sub.add_parser("delete", help="delete one of your own voices")
    p.add_argument("id")
    p = sub.add_parser("setup", help="download models now instead of on first use")
    p.add_argument("packs", nargs="*", default=["core", "check"], help="core, natural, check, clone, hindi or all")
    p = sub.add_parser("serve", help="run the local web API")
    p.add_argument("--host", default="127.0.0.1", help="use 0.0.0.0 to let other devices on your network connect")
    p.add_argument("--port", type=int, default=8808)
    sub.add_parser("key", help="create an API key")
    sub.add_parser("doctor", help="show what is installed")
    a = ap.parse_args(argv)
    try:
        return run(a)
    except KeyboardInterrupt:
        return 130
    except Exception as e:
        from .engine import Problem
        if isinstance(e, (Problem, ValueError, FileNotFoundError, RuntimeError)):
            print(f"error: {e}", file=sys.stderr)
            return 1
        raise


def run(a) -> int:
    from .engine import Problem, VoiceBox
    if a.cmd == "say":
        import soundfile as sf
        from .audio import Tone
        text = Path(a.file).read_text(encoding="utf-8") if a.file else sys.stdin.read() if a.text in (None, "-") else a.text
        vb, last = VoiceBox(), [-1]

        def tell(percent, stage):
            if int(percent) // 5 != last[0]:
                last[0] = int(percent) // 5
                print(f"\r{int(percent)}% {stage:<26}", end="", file=sys.stderr, flush=True)
        w = vb.speak(text, a.voice, a.expression, Tone(a.noise, a.clarity, a.bass, a.bright, a.speed, a.loudness), not a.no_check, progress=tell, natural=a.natural, calm=a.calm)
        out = Path(a.out)
        out.parent.mkdir(parents=True, exist_ok=True)
        sf.write(out, w, 24000)
        print(file=sys.stderr)
        print(out.resolve())
        if getattr(vb, "last_unsure", 0) and not a.no_check:
            print(f"note: {vb.last_unsure} part(s) may have a wrong word; names and unusual words can be misheard.", file=sys.stderr)
        if vb.last_ignored:
            print(f"note: not known here, left out: {' '.join(vb.last_ignored)}", file=sys.stderr)
    elif a.cmd == "voices":
        vs = VoiceBox.voices()
        print(json.dumps(vs, ensure_ascii=False, indent=1) if a.json else "\n".join(f"{v['id']:<12} {v['name']:<12} {v['about']}" for v in vs))
    elif a.cmd == "expressions":
        from .expressions import groups
        print("\n".join(f"{g}: " + " ".join(f"[{n}]" for n in ns) for g, ns in groups().items()))
    elif a.cmd == "clone":
        if not a.i_have_permission:
            raise Problem("Only clone your own voice, or one you have clear permission to use. Add --i-have-permission to confirm.")
        v = VoiceBox().clone(a.recording, a.name)
        print(f'Ready. Use it with: voicebox say "Hello" -v {v["id"]}')
    elif a.cmd == "delete":
        d = packs.home() / "voices" / a.id
        if not a.id.startswith("my_") or Path(a.id).name != a.id or not d.is_dir():
            raise Problem(f"{a.id} is not one of your own voices.")
        shutil.rmtree(d)
        print("Deleted")
    elif a.cmd == "setup":
        for pid in [p["id"] for p in packs.manifest()["packs"]] if "all" in a.packs else a.packs:
            if pid not in [p["id"] for p in packs.manifest()["packs"]]:
                raise Problem(f"No package called {pid}. Use core, natural, check, clone, hindi or all.")
            packs.ensure(pid)
        print("Ready")
    elif a.cmd == "serve":
        from .server import serve
        serve(a.host, a.port)
    elif a.cmd == "key":
        from .server import new_key
        print(new_key())
    elif a.cmd == "doctor":
        print(f"voicebox {__version__}\nfiles: {packs.home()}\ndownloads from: {packs.manifest()['base_url'] or '(not set)'}")
        for p in packs.manifest()["packs"]:
            print(f"{p['id']:<8} {'installed' if packs.installed(p['id']) else 'not installed':<14} {sum(f['size'] for f in p['files']) // 10**6} MB  {p['about']}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
