<img src="logo.svg" width="96" alt="">

# Voice Box

Text to speech and voice cloning that runs on your own phone or computer. No account, no subscription, no cloud. Made by Ayush.

- **32 voices:** Indian English, Marathi, Bengali, Punjabi, Gujarati, Tamil, Telugu and Kannada speakers, other English voices, and four Hindi voices
- **Natural talking:** an optional larger engine that talks like a person, with real pauses and a calmness control, instead of reading
- **Your own voice** from 10 to 20 seconds of speech
- **Word checking:** it listens back and redoes lines with missing or wrong words
- **Noise removal** and sound controls, on by default
- **109 expression tags** you can write in the text: `[laughs]`, `[whispers]`, `[excited]`, `[long pause]`, `[doorbell]` and more
- **100 games** in the phone app to play while a recording is made
- **A local API** for your other devices and AI agents

## On a computer

Paste this repository's link to your AI agent and ask it to make speech; it will read [AGENTS.md](AGENTS.md). Or run it yourself:

```
uvx --from git+https://github.com/Ayushgautam78/voice-box voicebox say "Hello there." -v aarav -o hello.wav
```

Add `--natural` to make it talk instead of read (a further 473 MB, and slower).

The first run downloads about 700 MB of models. After that it works offline. Needs Python 3.10 or newer ([uv](https://docs.astral.sh/uv/) brings its own).

## On an Android phone

1. Download **VoiceBox.apk** (about 17 MB) from the [latest release](https://github.com/Ayushgautam78/voice-box/releases/latest) and install it. Android will ask you to allow installs from your browser or file manager.
2. Open it and choose the voice packages to download. They download once, continue after a lost connection, and then work offline.

Android 8 or newer, 64-bit ARM. Plan for 6 GB of RAM (8 GB for Natural talking) and about 2 GB of free storage.

## Know before you use it

- English voices read English only; Hindi voices read Devanagari only. Hinglish words may be mispronounced.
- Speaking is slower than real time on many devices.
- Accuracy is measured, not perfect: on 32 test clips (8 sentences, 4 voices) judged by a separate recogniser, 0.5% of words were wrong after checking. Names and unusual words are harder.
- Natural talking takes about 6 to 10 seconds per second of speech on a mid-range laptop and was not trained on Indian accents. Voices cloned with an earlier app version must be cloned again to use it.
- Expression tags change speed, pitch, intonation, loudness and breath. They are not acting. Reactions such as `[laughs]` are short ready-made sounds; with English voices, most are spoken again in the voice itself.
- Only clone your own voice, or one you have clear permission to use. Do not impersonate or deceive. Output carries no watermark.

## Build it

- Computer version: [voicebox/](voicebox). Tests: `python tests/test_voicebox.py`
- Android app: [android/](android). Open in Android Studio, or `gradle assembleRelease`
- Model conversion and measurement scripts: [android/tools/](android/tools)

## Licence

Code: [Apache-2.0](LICENSE). Models and voices keep their own licences: [THIRD_PARTY.md](THIRD_PARTY.md).
