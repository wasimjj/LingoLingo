# Character voices

| Status | Tina, Sarah, James, David (option D), Lucas, Kami |
|---|---|
| Voice chosen by the owner | yes, all six (2026-11-30) |
| Technically integrated | yes (M4.3d) |
| Speech-recognition tested | yes |
| Native French listener reviewed | **no, outstanding** |
| Finally approved | **no, waits for that review** |

**Two different things.** *Word recognition*: a machine understood the right words. It forgives a foreign accent, an odd rhythm or a wrong liaison.
*Pronunciation quality*: a French person finds sounds, accent, rhythm and naturalness right. Only people can judge that, and nobody has yet.
[voice-review-fr.html](voice-review-fr.html) is ready for them: every recording, four marks and a remark, answers as a text to send back.

Listen: [what the app plays](character-voices-app.html) · [first proposal](character-voices.html) · [options for David](character-voices-david.html)

## In the app

- `assets/voices/voices.json`: cast member → voice id (tina.v1, sarah.v1, james.v1, **david.v2**, lucas.v1, kami.v1), and who reads the tutor and the lessons
  (`"device"`: the phone). `assets/voices/fr.json`: cast member + text → file. Another learning language is one more json and folder.
- `audio/CharacterVoices.kt`: `CharacterVoices` decides (recording of exactly this text by exactly this cast member, else the phone; never another character),
  `ClipPlayer` plays (own thread, one at a time, only the playing file is open, audio focus, stops with the screen and the app, errors fall back once).
- Conversations: `castFor(scenario, person)` → voice. The scenario's name plays no part: Paul is James's voice in both of his conversations.
- AI tutor, AI conversations, lessons, vocabulary: the phone's voice, as before. An AI conversation uses the phone for its first, scripted line too, so nobody
  changes voice half-way. Lucas and Kami have no scripted lines yet; Settings → Character voices lets all six be heard.
- No model and no download on the phone: 174 recordings, 1.8 MB of Opus inside the app. The files are the cache.
- Approved references are locked by SHA-256 in `tools/voice/voices.json` and in a test. A new take is a new id; `david.v1` was never used.

## Making recordings

`tools/voice/record.py make fr`, then `pack fr`; `recordings-fr.json` lists how each line was made and measured. Every take must have a voice in every stretch
(whispers are rejected), the right words (compared as sounds), and be closest to its own character. 168 of 168 lines have one. Changed or new lines: run it again;
until then the phone says them, and a test fails if more than 5 % have no recording.

## Audit before M4.3d

- `audio/Audio.kt`: one `Speaker` around Android text-to-speech; one voice per language, chosen by the phone. Every screen calls `AppViewModel.speak`.
- No recordings ship. Nobody has an identity: a 65-year-old waiter and a child sound the same, and differently on every phone.
- If the phone lacks the language, listening exercises are left out and the buttons are off.

## Candidates

Licence, language and maintenance from each model's own card or repository, read 2026-11-29. "Tried" means run on this PC.

| Engine | Licence | French | Six identities | Verdict |
|---|---|---|---|---|
| **VoxCPM2** 2B ([card](https://huggingface.co/openbmb/VoxCPM2)) | Apache 2.0, card: "free for commercial use" | yes, 30 languages | yes: designed from text, then kept from a reference | **Selected for speaking.** Tried: 5.8 GB, 1.8 × real time, 48 kHz |
| **Qwen3-TTS** 1.7B ([card](https://huggingface.co/Qwen/Qwen3-TTS-12Hz-1.7B-VoiceDesign)) | Apache 2.0 | yes, 10 languages | yes | Tried: 4.4 GB, 3.1 × real time, 24 kHz. Women and child pitched too high; some reference takes are better and are used |
| Kokoro 82M ([voices](https://huggingface.co/hexgrad/Kokoro-82M/blob/main/VOICES.md)), the installed skill | Apache 2.0; its French voice CC BY | one voice, female, grade B- | no | Tried as the baseline: five of six would be English voices reading French |
| Piper ([voices](https://huggingface.co/rhasspy/piper-voices/tree/main/fr/fr_FR)) | engine GPL-3.0; voices each their own: siwis and mls CC BY 4.0, upmc CC BY-SA, tom AGPL, gilles CC0 | yes | no: no child, no designed identity | Not tried. Candidate for a small voice on the phone later |
| Chatterbox Multilingual | MIT | yes | only by copying a recording of somebody | Not tried: needs voices of real people |
| Coqui XTTS-v2 | Coqui Public Model Licence, not for commercial use | yes | copying only | Rejected: licence |
| Kyutai TTS, Pocket TTS | CC BY 4.0 (Pocket: gated download) | yes | fixed voices or copying | Not tried |
| CosyVoice 3, MOSS-TTS | Apache 2.0 | yes | copying mainly | Not tried |

## Workflow

1. `voices.json` describes each character (age, timbre, pace, personality). Two engines make five takes each from the description. No real person is copied.
2. `judge.py` measures every take; `cast.py` picks the six that fit their characters and differ most. Only takes in which every word was understood may be picked.
3. The six takes are the **voices**: `tools/voice/references/`. VoxCPM2 speaks every further line from them, in every language. Exact model versions are pinned.
4. Quality gates reject takes (see above). Final quality approval needs a listener.

## Measured

Results of the final set are in the report to the owner and on the page. What the numbers mean:

- Speech recognition (Whisper large-v3, MIT) finds wrong or missing words and the wrong language. Checked with controls: wrong text 100 % errors, cut audio
  43 %, an English engine reading French is heard as English. It does **not** prove a native accent. **A native French listener is needed before release.**
- Speaker similarity (ECAPA, Apache 2.0): cosine of two voices; 1 = the same.
- Single words ("Merci") are the weak spot of every such engine: identity is less stable and takes are sometimes whispered. Words should be recorded inside
  a carrier sentence and cut out, or stay with the phone's voice.

## Architecture as proposed

| Part | Design |
|---|---|
| Voice id | `james.v1`, belongs to the cast member. Paul is Paul, plays with `castFor(scenario, waiter)` = james, speaks with `james.v1`. A new take is `james.v2`; nothing changes by itself |
| Metadata | manifest: id, engine, model version, languages, clips (language + text → file) |
| Choice | 1. the character's recording of exactly this text · 2. the phone's voice in the right language · 3. text only. Never another character's voice |
| Playback | recordings play next to the existing `Speaker`, which stays as step 2; slow speed by playback parameters that keep the pitch |
| Packaging | made on the development PC, Opus 32 kbit/s, inside the content pack of the level, downloaded and verified by the existing pack storage. No model on the phone |
| Caching | files by content hash; only the line being played is in memory |
| AI replies (tutor, AI conversations) | text is new every time, so it cannot be recorded: the phone's voice, until a server voice is decided. **The main limit of this proposal** |
| Label | the model card asks to label AI-made speech: one line in Settings and in the notices |

Size of the French course: 159 conversation lines, 172 sentences and 222 words, about 13,000 characters: an estimated 15–20 minutes of sound, 4–5 MB, and about
35 minutes of work for this PC. Lessons keep the phone's voice; a narrator would be one word in voices.json plus recordings, if the owner wants one.

