# Third-party notices

## Handy

Source: https://github.com/cjpais/Handy (v0.10.2, `src-tauri/src/managers/model/download.rs`). Adapted to Kotlin in
`app/src/main/java/com/multilingo/app/data/PackFiles.kt`: the rules for verifying and safely storing a downloaded file.

No Handy speech model, library or other code is included.

```text
MIT License

Copyright (c) 2025 CJ Pais

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

```

## Character voices

The recordings in `app/src/main/assets/voices` are made by AI on the development PC. They are not recordings or copies of real people. The models are not part of the app.

| Model | Used for | Licence |
|---|---|---|
| VoxCPM2 (OpenBMB) | speaking every line; design of Tina, Sarah, James, Lucas | Apache 2.0. The model card asks to label AI speech (Settings → Character voices, About) and forbids impersonation |
| Qwen3-TTS 1.7B VoiceDesign (Alibaba) | design of David and Kami | Apache 2.0 |
| Whisper large-v3 (OpenAI), ECAPA-TDNN (SpeechBrain), wav2vec2-lv-60-espeak-cv-ft (Meta) | checks during production only | MIT, Apache 2.0, Apache 2.0 |
