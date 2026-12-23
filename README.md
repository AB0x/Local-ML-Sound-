# Local ML Sound · معمل الصوت المحلي

An educational Android app that speaks, listens and clones voices **entirely on the phone**, in Arabic and English.

**[Download the latest APK](https://github.com/AB0x/Local-ML-Sound-/releases/latest/download/LocalMLSound.apk)** (Android 9 or newer, 64-bit ARM; made for the Pixel 8)

| Tab | What it does |
|---|---|
| Speak | Text to speech, with live signal chain, automatic tashkeel and technical numbers |
| Listen | Live transcription while you speak, or audio or video to text, with timestamps and SRT subtitles |
| Clone | A voice from a 5 to 15 second sample. Works for Arabic and English |
| Files | Saved files, and recent tests that delete themselves: trim, cut, fade, volume, speed, noise removal, join, share, export |
| Models | 23 models with size, license, measured mistakes and Hugging Face links |
| Learn | Ten hands-on lessons with quizzes, and a glossary |
| About | Language, theme, device details, licenses |

The whole interface is available in Arabic and English.

## How it runs

| Part | Runs on |
|---|---|
| Most models | CPU, through [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) |
| Kokoro 82M (GPU) | GPU for the vocoder and CPU for the rest, through Google MediaPipe / LiteRT |
| Voice changer (OpenVoice V2) | CPU, through ONNX Runtime |

The internet is used only to download models.

## Measured results

`tools/bench.py` runs the models on a 4-core server. Listening models are scored on 20 recorded sentences per language from Google FLEURS; speaking models by transcribing their speech with Whisper turbo. The numbers appear in the app next to each model.

## Build

`gradle assembleRelease` with JDK 17. The build downloads the speech engine and two tiny helper models. Every push is built and tested on an Android emulator with real models (`.github/workflows/build.yml`).

The signing key in `signing/` is public, so that anyone can build an update that installs over this app. Install the app only from this repository.

## License

GPL 3.0 (the app includes espeak-ng). Each model keeps its own license, shown in the app.
