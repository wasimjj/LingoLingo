# AI features

Rule: **no simulated AI.** Every AI feature calls a real provider through the backend. When none is reachable, the UI says "Tutor offline" and offers the closest offline activity: a scripted scenario walkthrough, flashcards or listening. Offline scripted dialogue is labelled as scripted, never as AI.

## 1. Tutor orchestrator

One backend service powers chat, scenarios, interviews and the video call. They differ only in configuration.

```
TutorSession(
  persona,                      # personality, voice, speaking style
  mode,                         # learning | immersion | interview | scenario
  cefr_band,                    # from level progress plus a running estimate
  native_lang,
  scenario?,                    # objectives, success criteria, branches, required vocabulary
  learner_memory,               # known vocabulary sample, recurring error tags, interests and job
  speed                         # target words/minute for TTS and LLM sentence length
)
```

Each turn the LLM returns **structured output** (JSON schema, validated):

```json
{ "reply": "Bien sûr ! Vous le voulez sur place ou à emporter ?",
  "reply_translation": null,
  "corrections": [{"learner": "je veux un café", "better": "je voudrais un café",
                   "why": "‘voudrais’ is the polite form used when ordering",
                   "severity": "style", "tag": "register.conditional_politeness"}],
  "hint": null,
  "new_vocab": ["à emporter"],
  "goal_progress": {"ordered_drink": true, "asked_price": false},
  "end": false }
```

- **Learning mode:** every correction is shown inline.
- **Immersion mode:** only `severity: "blocking"` is shown live. The rest go to the end-of-session recap.
- `hint` is produced only when the learner is stuck: long silence, "je ne sais pas", a request for help, or two failed attempts.
- Translations only appear on request. A tap on any tutor sentence translates it.

Prompt structure, ordered for prompt caching:
1. Fixed system policy (teacher behaviour, safety, output schema).
2. Persona.
3. Scenario.
4. A learner summary that refreshes only between sessions.
5. The conversation so far.
6. The new learner turn.

## 2. Memory and personalization

- `learner_memory` is updated after each session by a cheap summarization call. It holds interests, job, goals, and the top 10 error tags with counts.
- Known vocabulary is a sample of mastered SRS items at the learner's level. The tutor is told to reuse 3–5 of them and to introduce at most 2–3 new words per exchange (A1–A2) or more at higher levels.
- After each session: corrections go to `mistake` (skill-tagged), and new vocabulary goes to SRS as new cards. A recommendation picks the next lesson by mapping weak error tags to the grammar and units that teach them.

## 3. Personalized exercise generation

Input: the learner's mistakes, their interests and the target grammar. Output: steps that fit the existing step-type schema, validated by the same content validator as authored steps.

Generated items are marked `generated` and are never added to the shared course. A self-check pass makes sure each answer is accepted by `AnswerChecker`.

## 4. Dynamic difficulty

| Band | Tutor behaviour |
|---|---|
| A1 | ≤ 8-word sentences, present tense, one question at a time, the learner's known words only + ≤ 1 new word, slow TTS (0.8×), offers 2–3 tappable reply suggestions. |
| A2 | ≤ 12 words. Adds choices and simple follow-ups, past tense (passé composé) and near future. Reply suggestions on request. |
| B1 | Natural speed. An unexpected complication (out of stock, wrong order). Opinions. No suggestions. |
| B2 | Ambiguity, idioms, faster speech, indirect requests, polite disagreement, register switches. |
| C1 | Natural, nuanced, cultural references, implicit meaning, interruptions. Expects precise register. |

The running estimate moves the band within a session:
- Two consecutive turns with no blocking errors → +0.5 sub-band.
- A turn with a blocking error or a hint request → −0.5.
- It is clamped to ±1 band from the learner's level.

## 5. Speech

**STT**
- Conversation turns use Android `SpeechRecognizer` (target-language locale, partial results shown live).
- Voice messages and the fallback use server `faster-whisper` (small or medium, int8). The GPU is used locally and the CPU in a basic deployment.

**TTS**
- Interactive speech uses Android TTS.
- Vocabulary and example audio is pre-rendered with Piper voices into packs (normal and 0.75× speed) and covers several accents where voices exist (fr_FR, and fr_CA later).
- An optional premium adapter is available for tutor voices.

**Lip-sync:** text → phonemes (espeak-ng phonemizer, at build time or on the server) → 12 visemes, timed by TTS word-boundary callbacks (`UtteranceProgressListener.onRangeStart`) and the audio envelope.

## 6. Pronunciation assessment

The pipeline (server):

1. **Audio.** 16 kHz mono and ≤ 10 s. Check the noise floor and reject silence or clipping with a helpful message.
2. **Phoneme posteriors.** A multilingual wav2vec2 phoneme CTC model (espeak IPA output, Apache-2.0).
3. **Expected phonemes.** Taken from the content IPA, with human corrections.
4. **Alignment.** CTC forced alignment of the expected phonemes. Each phoneme gets a GOP-style score (mean log-posterior ratio), mapped to 0–100 with per-language calibration.
5. **Errors.** A free decode is compared with the expected sequence (Needleman–Wunsch) to find substitutions, deletions and insertions, for example nasal /ɔ̃/ → /ɔn/.
6. **Prosody.**
   - Stress: energy, duration and pitch peaks on the expected syllable.
   - Rhythm: the nPVI of syllable durations against the reference.
   - Intonation: a DTW distance between normalized pitch contours (librosa pyin).
   - Rate: syllables per second.
7. **Report.**
   ```json
   {"overall": 78, "phonemes": [{"ipa":"b","score":96,"verdict":"good"},
     {"ipa":"ɔ̃","score":52,"verdict":"improve","heard":"ɔn","tip_id":"fr.nasal_on"}, ...],
    "stress": {...}, "rhythm": 0.82, "intonation": 0.7, "rate_sps": 4.1}
   ```
8. **Tips.** `phoneme.mouth_tip` content, written per native language, plus an illustration of the mouth position.

**Honesty:** phoneme scoring of L2 speech is approximate. Scores are calibrated against a small labelled set (Milestone 5), shown as bands (Good / Close / Practise), and never framed as exact. Accuracy is reported in the docs once measured.

## 7. Provider choice and cost

Owner decision: a **cost-effective default tier**, with stronger models only for complex reasoning, content generation and advanced tutoring. Model IDs are set in `.env`, never in code. Development runs on the **free local provider (Ollama)** until paid use is approved. The Anthropic adapter (official SDK) uses streaming, prompt caching and a configurable effort level. The figures below are estimates for one **15-turn tutor session**. They assume about 4k cached prefix tokens, about 350 new input tokens and about 400 output tokens per turn, including thinking.

| Model | Input / output per 1M tokens | Est. per session | Notes |
|---|---|---|---|
| `claude-opus-5-5` | $4 / $20 (cache read $0.20) | ≈ $0.18 | Best teaching quality. |
| `claude-sonnet-5-5` | $2 / $10 (cache read $0.10) | ≈ $0.09 | Strong. Probably enough for A1–B1 chat. |
| `claude-haiku-5-5` | $0.10 / $0.50 | ≈ $0.005 | Candidate for summaries, memory updates and hint generation. |
| Local (Ollama, e.g. a 7–9B instruct model) | $0 | $0 (GPU time) | Development and offline experiments. Weaker corrections. |

Prices come from Anthropic's published table (cached 2026-11-03). Cache writes are billed at a premium, so check the live pricing page. Real cost is **measured** per session in `ai_usage` from Milestone 4 on and replaces these estimates.

STT, pronunciation and Piper TTS are self-hosted with no per-call fee.

Cost controls:
- Prompt caching.
- A cap on history (summarize older turns).
- A daily per-user token budget.
- A separate cheap model for summaries.
- Batch API for offline content drafting (50% cost).

## 8. AI-assisted content authoring

Drafting 100 levels and 300 scenarios needs LLM help, but **drafts are not finished content**:

1. A generator script writes YAML in the schema with `review_status: draft_ai`.
2. The validator checks schema rules, CEFR vocabulary limits, the duplicate/near-duplicate scenario detector (embedding or keyword overlap) and answerability.
3. A human (ideally a native speaker) reviews and marks it `reviewed` in the CMS.
4. Only `published` content ships by default.

This keeps "do not create 300 copies of similar conversations" testable.

## 9. Safety

- System policy: stay in the tutoring role and refuse off-topic harmful requests.
- Child profiles get a stricter policy and no free chat without parental opt-in.
- Moderation of learner input on child profiles.
- No storage of transcripts beyond the conversation record the user can delete.
- The UI always states that the tutor is an AI.
