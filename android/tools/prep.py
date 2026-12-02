"""Turn Common Voice Indian-accent parquet shards into training items for Nano's T3.

  python prep.py data/cv/train-00000.parquet data/prep/shard0.pt [max_clips]

Each item: speaker id, text, S3 speech tokens (25/s), voice-encoder embedding.
"""
import io
import sys
import time

import librosa
import numpy as np
import pyarrow.parquet as pq
import torch
from safetensors.torch import load_file

from chatterbox.models.s3gen import S3Gen
from chatterbox.models.voice_encoder import VoiceEncoder

SR = 16000


def main() -> None:
    src, dst = sys.argv[1], sys.argv[2]
    limit = int(sys.argv[3]) if len(sys.argv) > 3 else None
    torch.set_num_threads(6)
    s3 = S3Gen(meanflow=True)
    s3.load_state_dict(load_file("models/nano/s3gen_meanflow.safetensors"))
    tok = s3.tokenizer.eval()
    ve = VoiceEncoder()
    ve.load_state_dict(load_file("models/nano/ve.safetensors"))
    ve.eval()

    t = pq.read_table(src, columns=["client_id", "audio", "sentence", "up_votes", "down_votes", "duration_ms"]).to_pylist()
    # Clean clips only: validated by listeners, none rejected, sensible length.
    rows = [r for r in t if r["down_votes"] == 0 and r["up_votes"] >= 2 and 2000 <= r["duration_ms"] <= 12000]
    print(f"{len(t)} clips, {len(rows)} pass the quality filter")
    rows = rows[:limit]

    items, skipped, t0 = [], 0, time.time()
    for i, r in enumerate(rows):
        try:
            wav, _ = librosa.load(io.BytesIO(r["audio"]["bytes"]), sr=SR)
            wav, _ = librosa.effects.trim(wav, top_db=35)
            if len(wav) < SR * 1.5:
                raise ValueError("too short after trim")
            with torch.inference_mode():
                speech, _ = tok.forward([torch.from_numpy(wav)])
                emb = ve.embeds_from_wavs([wav], sample_rate=SR)[0]
        except Exception as e:  # a few clips are corrupt; skip them rather than stop
            skipped += 1
            continue
        items.append({"spk": r["client_id"], "text": r["sentence"],
                      "speech": speech[0].to(torch.int16), "emb": torch.from_numpy(np.asarray(emb, dtype=np.float32))})
        if (i + 1) % 200 == 0:
            print(f"{i + 1}/{len(rows)}  {(time.time() - t0) / (i + 1):.2f}s per clip")
    torch.save(items, dst)
    print(f"saved {len(items)} items ({skipped} skipped) to {dst}")


if __name__ == "__main__":
    main()
