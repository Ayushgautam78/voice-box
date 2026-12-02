---
name: voicebox
description: Make speech or clone a voice on the user's own computer, offline, with Voice Box. Use when the user asks for text to speech, a voiceover, narration, or a spoken WAV file in English or Hindi, or to clone their own voice.
---

Read `AGENTS.md` at the root of this repository (https://github.com/Ayushgautam78/voice-box/blob/main/AGENTS.md) and follow it.

Short version: `uvx --from git+https://github.com/Ayushgautam78/voice-box voicebox say "text" -v aarav -o out.wav`

Tell the user the first run downloads about 700 MB. Never pass `--i-have-permission` for cloning unless the user has said it is their own voice or that they have permission.
