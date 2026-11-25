---
name: kokoro-character-voices
description: Generate spoken game-character dialogue, barks, alerts, and narration as WAV files with the local Kokoro TTS setup.
---

# Kokoro character voices

Use this project-local Kokoro setup for spoken character audio. It creates speech from text; it does not create nonverbal sound effects such as footsteps, impacts, or ambience.

## Generate one line

From the project root, run:

```powershell
.\kokoro_env\.venv\Scripts\python.exe .\scripts\generate_kokoro_voice.py --text "Your line here" --voice af_heart --output .\assets-src\audio\character-voices\hero_001.wav
```

Use a different Kokoro voice preset for each character and keep that character's preset consistent. Check `python scripts/generate_kokoro_voice.py --list-voices` for available presets. WAV files are mono, 24 kHz.

## Character direction

For expressive delivery, vary punctuation and sentence wording. The generator exposes `--speed`; use modest changes and preview lines before batching. Do not claim voice cloning or identity matching: voice presets are the available synthetic voices. Keep each line in a separate WAV named with character and line IDs. Ask for the exact dialogue, character-to-voice mapping, and desired output folder if these are missing.

## Runtime

The isolated environment is `kokoro_env/.venv`. Kokoro currently requires a compatible Python runtime; if the environment is absent, use `scripts/install_kokoro.ps1` and follow its prerequisite message. Do not install packages into the app's Android/Gradle Python or global Python environment.
