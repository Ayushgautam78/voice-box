# Voice Box: guide for AI agents

Someone gave you this repository so you can make speech on **their own computer**. Windows, macOS and Linux, CPU only, no account, no cloud.

## Run it

With [uv](https://docs.astral.sh/uv/) nothing needs installing first:

```
uvx --from git+https://github.com/Ayushgautam78/voice-box voicebox say "Hello there." -v aarav -o hello.wav
```

Without uv, with Python 3.10 or newer:

```
python -m pip install git+https://github.com/Ayushgautam78/voice-box
voicebox say "Hello there." -v aarav -o hello.wav
```

The last line printed on standard output is the full path of the WAV file. Progress goes to standard error.

**Tell the person before the first run:** it downloads about 700 MB once (voice engine 552 MB, word checker 145 MB). Cloning adds 278 MB and Hindi 166 MB, only when used. `voicebox doctor` shows what is installed and where.

## Commands

| Task | Command |
|---|---|
| Speak | `voicebox say "text" -v VOICE -o out.wav` |
| Speak a long text | `voicebox say --file script.txt -v VOICE -o out.wav` |
| List voices | `voicebox voices --json` |
| Clone a voice | `voicebox clone sample.wav --name "My voice" --i-have-permission` |
| Delete a cloned voice | `voicebox delete my_...` |
| Local web API | `voicebox serve` (this computer) or `voicebox serve --host 0.0.0.0` (other devices, with a key) |

Two ways to speak English: the standard engine reads clearly; **`--natural`** talks like a person, with real pauses, and is the better choice for voiceovers, stories and conversation. It downloads a further 473 MB once and takes longer. `--calm 0..100` (default 40) sets how slow and composed it is.

Options for `say`: `--expression` (how the whole text is delivered, such as `excited`), `--noise 0..100`, `--clarity 0..100`, `--bass -100..100`, `--bright -100..100`, `--speed 0.6..1.6`, `--loudness -28..-10`, `--no-check` (faster, less accurate).

Tags can be written inside English or Hindi text, with the tag itself in English: reactions `[laughs] [sighs] [gasps]`, sound effects `[doorbell] [rain]`, delivery `[whispers] [excited] [slowly]`, and `[short pause] [long pause]`. A delivery lasts until the next one, `[normal]` or a new line. `[very sad]` and `[slightly angry]` work. `voicebox expressions` lists them all; unknown tags are skipped.

## Rules

- **Cloning needs consent.** `--i-have-permission` is the person's statement that it is their own voice or that they have clear permission. Ask them first; never add the flag on your own.
- English voices read English only. Hindi voices (`hf_alpha`, `hf_beta`, `hm_omega`, `hm_psi`) read Devanagari only. Nothing else is supported.
- Speaking is slower than real time on many computers. Expect from seconds to a few minutes per paragraph and allow a long timeout.
- If `say` prints `note: N part(s) may have a wrong word`, tell the person; names and unusual words can be misheard.
- Do not use it to impersonate someone or to deceive.

## From Python

```python
from voicebox import VoiceBox, Tone
import soundfile as sf
vb = VoiceBox()
sf.write("out.wav", vb.speak("Hello there.", "ananya", tone=Tone(noise=80)), 24000)
```

## Web API

`GET /v1/voices` · `POST /v1/speech` `{"text", "voice", "expression"?, "speed"?, "noise"?, "style"?: "natural", "calm"?...}` returns a WAV · `POST /v1/jobs`, then `GET /v1/jobs/ID` (percent) and `GET /v1/jobs/ID/audio` · `POST /v1/audio/speech` follows the OpenAI shape with `response_format: "wav"`. The phone app serves the same addresses on port 8808. Other devices send `Authorization: Bearer vb_...` (`voicebox key` makes one).
