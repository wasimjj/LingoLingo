# Character voices: investigation and proposal

**Status (2026-11-30): Tina, Sarah, James, Lucas and Kami approved. David: new options in [character-voices-david.html](character-voices-david.html), waiting for the owner.** Nothing is in the app yet: the release build has no recordings and `audio/Audio.kt` is unchanged.
Listen and decide in [character-voices.html](character-voices.html).

## Audit of today's audio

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
4. A quality gate makes a clip again if it has no voice in it. Nothing ships without it, without speech recognition and without a listener.

## Measured

Results of the final set are in the report to the owner and on the page. What the numbers mean:

- Speech recognition (Whisper large-v3, MIT) finds wrong or missing words and the wrong language. Checked with controls: wrong text 100 % errors, cut audio
  43 %, an English engine reading French is heard as English. It does **not** prove a native accent. **A native French listener is needed before release.**
- Speaker similarity (ECAPA, Apache 2.0): cosine of two voices; 1 = the same.
- Single words ("Merci") are the weak spot of every such engine: identity is less stable and takes are sometimes whispered. Words should be recorded inside
  a carrier sentence and cut out, or stay with the phone's voice.

## Proposed architecture (not built; a debug prototype exists)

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
35 minutes of work for this PC. Lessons would use one narrator voice (proposal: Sarah), conversations the cast, tips Kami.

Prototype: `app/src/debug/…/VoiceDemo.kt`, six clips (about 0.2 MB), debug builds only.
