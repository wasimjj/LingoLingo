# Product requirements

Working name: **MultiLingo**. The name, mascot and visual identity are original, and the design must stay clearly distinct from Duolingo's owl, green palette and path UI.

## 1. Vision

A language app that gets people **speaking in real situations**. It combines structured courses (levels, units, grammar), an AI tutor that teaches rather than chats, pronunciation feedback down to the sound level, and hundreds of realistic roleplays. Gamification serves learning and never gates it.

## 2. Target users (initial)

| Persona | Need |
|---|---|
| Newcomer to France (A0–B1) | Survive and integrate: landlord, préfecture, France Travail, bank, doctor, school. |
| Job seeker | Interviews, professional emails, workplace speech, DELF/DALF preparation. |
| Traveller | Short practical courses: cafés, transport, hotels, emergencies. |
| Native speakers of Urdu, Arabic, Hindi and others | Pronunciation guides written in their own script, not only in English. |
| Families | Separate child and parent profiles under one account. |

**Recommended MVP language pair:** French as the target, with English and Urdu as native languages. Spanish and German stay as they are today and are upgraded later. The France-specific scenario list in the brief is the reason for this choice.

## 3. Design principles (from common learner complaints)

These are widely reported complaints about gamified apps. Mining real store reviews is a Milestone 9 task, so this list is the starting hypothesis, not research.

1. **Never block learning behind a mistake counter.** No hearts paywall. Mistakes requeue (as today). An *optional* "Challenge mode" with 3 lives earns bonus XP.
2. **Explain grammar.** Every unit links to a short grammar page with examples, and the tutor can expand on it.
3. **Speak early and often.** Speaking steps from level 1, and roleplay from stage 1.
4. **Teach useful language.** No absurd sentences. Every item is tied to a real situation.
5. **Make competition optional.** Leagues are opt-in. Streak freezes and "streak repair" exist so a missed day is not punishing.
6. **Respect time.** Daily goals in minutes as well as XP. Sessions of 3, 5, 10 or 20 minutes.
7. **No fake AI.** If the backend is unreachable, AI features say so and offer offline alternatives. They never fake a response.

## 4. Functional requirements

### 4.1 Course structure
- 10 stages × 10 levels = 100 levels per target language. Each level has 3–5 units, and each unit has 5–10 steps.
- CEFR mapping (see GAME_DESIGN.md §2). Each level states its CEFR sub-band and its can-do statements.
- A revision checkpoint ends every level. A stage exam ends every stage. Passing a stage exam awards a certificate.
- Placement test: adaptive, about 15–25 items, places the learner at a level. The learner can also test out of a stage.

### 4.2 Step types
Learn vocabulary · listen and identify · match image–word · translate · fill the blank · build a sentence · grammar challenge · listen and repeat · speak to the AI · roleplay · reading comprehension · listening comprehension · pronunciation assessment · daily revision · level exam.
The seven types that exist today are kept as-is.

### 4.3 Vocabulary page (every word)
Word · translation(s) · **respelling in the learner's native language and script** · IPA · audio at normal and slow speed (plus accent variants where available) · syllables with the stress marked · gender and article · plural · part of speech · 2–3 examples with audio · common mistakes · related words · expressions · register (formal or informal) · personal stats (SRS strength, next review).

### 4.4 Pronunciation studio
Record a word or sentence, then score: overall, per phoneme, stress, rhythm (duration ratios), intonation (pitch contour against a reference), rate, and missing or substituted sounds. Show a mouth and tongue tip for each weak phoneme. Play the learner's recording against the reference. Keep a history graph. Recording requires explicit consent (§6).

### 4.5 Scenarios
Pilot: 30 fully built (Milestone 3). Target: 300+ (Milestone 8). Each has: title · CEFR band · objectives · required vocabulary · useful expressions · character · location · 2+ dialogue branches · the success criteria that define "goal reached" · voice and text modes · corrections · a review of the vocabulary used · a score. Difficulty adapts A1→C1 (see AI_FEATURES.md §4).

### 4.6 AI chat tutor
Text, voice messages, live voice. **Learning mode** (corrects and explains everything) and **Immersion mode** (corrects only errors that block understanding, and keeps a recap for the end). Interview mode. It remembers learned vocabulary and recurring mistakes, generates exercises, and recommends the next lesson.

### 4.7 AI video tutor
A call-style screen with an animated 2D character, live subtitles, mic controls, repeat-after-me, speed and difficulty controls, 7 personalities, and a session summary. Phase 1 is a lip-synced animated avatar. The architecture allows a photoreal or video avatar provider to be added later. The UI must make clear that this is an AI character, not a human.

### 4.8 Other features
Spaced repetition (FSRS) · mistake notebook by skill (speaking, writing, grammar, vocabulary, listening) with generated practice · custom goals (live in France, DELF A2/B1/B2, job interview, travel, work, family) · writing assistant · culture notes · analytics (words, speaking minutes, pronunciation trend, grammar/listening accuracy, CEFR progress, weakest skills) · achievements · daily challenges · weekly opt-in leagues · family profiles · offline packs · admin CMS.

### 4.9 Accessibility
Everything that exists today, plus a dyslexia-friendly font option (OpenDyslexic, OFL licence) · line-spacing control · subtitles on all audio · audio speed 0.5–1.5× · colour-blind-safe feedback (icons as well as colours).

## 5. Non-functional requirements

| Requirement | Target |
|---|---|
| Cold start to path | < 1.5 s on a mid-range device |
| Tutor first token (text) | < 1.5 s p50 |
| Voice round trip (speech end → tutor audio starts) | < 2.5 s p50 in turn-based mode |
| Pronunciation score | < 2 s after recording ends, for clips ≤ 5 s |
| AI cost | Measured per session. Budget alert above a configurable ceiling per user per day. |
| Offline | All lesson content in downloaded packs works with no network. AI features degrade with a clear message. |
| Devices | Phone and tablet (portrait and landscape). Admin CMS in a desktop browser. |

## 6. Privacy and security

The likely first market is France, so **GDPR applies**.

- Voice recordings are opt-in, with separate consents for "process to score" and "keep to track progress". Retention defaults to 30 days, and users can delete them.
- No API keys in the app. All AI calls go through the backend, which has per-user rate limits and daily cost caps.
- Data export and account deletion.
- Child profiles: no leaderboards and no free-form AI chat without parental opt-in. Tutor safety prompt and output moderation.

## 7. Out of scope (for now)

Human tutors, social feeds and friends' chat, ads, real payments (a subscription can be designed later), iOS and web learner apps. The backend API is client-agnostic, so those clients stay possible.
