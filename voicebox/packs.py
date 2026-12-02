"""Downloads model files on first use. Sizes and SHA-256 sums come from data/packs.json, so every file is verified."""
from __future__ import annotations

import hashlib
import json
import os
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

DATA = Path(__file__).parent / "data"


def home() -> Path:
    """Where models and your cloned voices live. Set VOICEBOX_HOME to move it."""
    if os.environ.get("VOICEBOX_HOME"):
        p = Path(os.environ["VOICEBOX_HOME"])
    elif sys.platform == "win32":
        p = Path(os.environ.get("LOCALAPPDATA", Path.home())) / "VoiceBox"
    else:
        p = Path.home() / ".cache" / "voicebox"
    p.mkdir(parents=True, exist_ok=True)
    return p


def manifest() -> dict:
    return json.loads((DATA / "packs.json").read_text(encoding="utf-8"))


def pack(pid: str) -> dict:
    return next(p for p in manifest()["packs"] if p["id"] == pid)


def installed(pid: str) -> bool:
    return all((home() / "models" / f["name"]).is_file() and (home() / "models" / f["name"]).stat().st_size == f["size"] for f in pack(pid)["files"])


def _sha(p: Path) -> str:
    h = hashlib.sha256()
    with open(p, "rb") as f:
        while b := f.read(1 << 20):
            h.update(b)
    return h.hexdigest()


def _fetch(url: str, part: Path, size: int, tell) -> None:
    have = part.stat().st_size if part.exists() else 0
    req = urllib.request.Request(url, headers={"User-Agent": "VoiceBox", **({"Range": f"bytes={have}-"} if have else {})})
    with urllib.request.urlopen(req, timeout=30) as r:
        append = r.status == 206
        n = have if append else 0
        with open(part, "ab" if append else "wb") as out:
            while b := r.read(1 << 18):
                n += len(b)
                if n > size:
                    raise OSError("the file is larger than expected")
                out.write(b)
                tell(n)


def ensure(pid: str, quiet: bool = False) -> Path:
    """Make sure a pack is on disk; a broken download continues where it stopped."""
    d = home() / "models"
    d.mkdir(exist_ok=True)
    if installed(pid):
        return d
    p, base = pack(pid), os.environ.get("VOICEBOX_PACK_URL", manifest()["base_url"]).rstrip("/")
    total = sum(f["size"] for f in p["files"])
    done = 0
    last = [0.0]

    def tell(n, f):
        if not quiet and time.time() - last[0] > 0.5:
            last[0] = time.time()
            print(f"\r{p['name']}: {100 * (done + n) // total}% of {total // 10**6} MB", end="", file=sys.stderr, flush=True)

    for f in p["files"]:
        dst, part = d / f["name"], d / (f["name"] + ".part")
        tries = bad = 0
        while not (dst.is_file() and dst.stat().st_size == f["size"]):
            try:
                if not part.exists() or part.stat().st_size < f["size"]:
                    _fetch(f"{base}/{f['name']}", part, f["size"], lambda n: tell(n, f))
            except (OSError, urllib.error.URLError) as e:
                if isinstance(e, urllib.error.HTTPError) and e.code in (401, 403, 404):
                    raise RuntimeError(f"{base}/{f['name']} is not available ({e.code}).") from e
                tries += 1
                if tries > 5:
                    raise RuntimeError(f"Download of {f['name']} failed: {e}. Run the command again to continue.") from e
                time.sleep(1.5 * tries)
                continue
            if part.stat().st_size < f["size"]:
                tries += 1
                if tries > 5:
                    raise RuntimeError(f"Download of {f['name']} keeps stopping early. Run the command again to continue.")
                continue
            if _sha(part) == f["sha256"]:
                part.replace(dst)
            else:
                part.unlink()
                bad += 1
                if bad > 2:
                    raise RuntimeError(f"{f['name']} kept arriving damaged and was discarded.")
        done += f["size"]
    if not quiet:
        print(f"\r{p['name']}: ready{' ' * 24}", file=sys.stderr)
    return d
