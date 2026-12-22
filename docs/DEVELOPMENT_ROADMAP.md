# Development roadmap

Each milestone ends with: the app runnable, tests green, docs updated and git commits. Complexity uses S/M/L/XL, where XL means several weeks of focused work.
**Human review of content and art is on the critical path.** Code is not the bottleneck.

## Owner decisions (2026-11-25)

| Topic | Decision |
|---|---|
| MVP | French for English and Urdu speakers. **Levels 1–20 spanning A1 → B1 threshold.** 30 complete interactive scenarios. English and Urdu translations and pronunciation guides. Architecture ready for 100 levels, 300+ scenarios and more languages. |
| Backend | Python FastAPI, PostgreSQL, Redis (rate limits and caching now; queues and real-time later). Modular, API-driven, replaceable AI/STT/TTS providers. |
| AI | Cost-effective default. Model IDs only in configuration. Stronger model only for complex work (`LLM_MODEL_STRONG`). No API key assumed. The local provider (Ollama) works out of the box. **No paid API or hosting spend without approval.** |
| ComfyUI | Data moved to `.tools/comfy-data/`. Workflows in git, models not. Establish a consistent premium visual identity. |
| Hosting | Local PC for now, deployment-ready. No GPU server required. GPU services kept separable. |
| Process | Build the first complete learning journey before expanding content. Test real functionality after each milestone and report honestly. |

## MVP scope

French (English and Urdu explanations), Android, levels 1–20 (A1 → B1.1), 30 scenarios, AI chat + roleplay, pronunciation studio, spaced repetition, mistake notebook, optional account and sync.

## Where things stand (2026-12-22)

The milestone sections below keep their original wording. This table is the current status.

| Area | Status |
|---|---|
| French Levels 1–40 (A1 → B2) | Built. Levels 21–40 were added on the owner's request of 2026-12-17. Release builds stop at Level 20 (`release_levels`); the QA app has all 40. The owner approved the learning outcomes of Levels 8–40 on 2026-12-18. Words, sentences, conversations and audio from Level 9 on are `draft_ai`. |
| Kami News | One optional episode per level, Levels 1–40, voiced by the cast. Levels 21–40 added 2026-12-21 (PR #6). All `draft_ai`. |
| Conversations | The 30 originals, 6 B1 drafts, and 4 new ones in Levels 21, 22, 24 and 30, voiced by the approved cast. |
| Exercises | Crosswords, "Sounds to know", "Say it another way" (Levels 34, 35, 39), level-completion screens. Lesson audio speeds up with the level. |
| Voices | Every course line, word and tile has a recorded clip except "bu", "œufs" and "eu", which use the phone's voice. All clips are AI-made; final approval needs a native French listener. |
| Phone tests | Levels 20–40 on the QA app (2026-12-19): 63 lessons, no crash, no wrong grading. Its findings were fixed. |
| AI tutor (M4) | Chat, voice calls, learning/immersion/interview modes. Hosted free models with fallback: Groq → Gemini → OpenRouter (Cerebras and ChatGPT are supported but off; free services only). Not built yet: learner memory, session summaries, cost dashboard. |
| Hosting (M10) | In progress. Oracle Always Free VM (A1.Flex, Paris) waits for capacity, with automatic retries. Google Cloud e2-micro is the backup, waiting for billing to activate. The deploy kit is ready and was tested locally in Docker: `deploy/deploy.sh <ip>` sets up Caddy HTTPS on `<ip>.sslip.io`, the API, Postgres, Redis and a daily database backup ([deploy/README.md](../deploy/README.md)). |
| Play Store (M10) | Ready in the repo: in-app account deletion, upload-key signing through `keystore.properties`, a privacy policy page at `/privacy`, Data safety answers and a listing draft ([RELEASE.md](RELEASE.md)). Owner steps: contact email in the policy, upload key, developer account (US$25), the children decision, closed test. |
| Tests | 283 Android unit tests, server and content tests green (2026-12-21). |

**Waiting on people:**
- **Native French review:** Levels 9–40 content, Kami News, conversations and voices.
- **Owner:** Kami mascot concept (M3 WP5), the 6 B1 conversation drafts.
- **Native Urdu review:** Urdu content is still future work.

**Next:** deploy once a VM exists, then the owner's Play Console steps in [RELEASE.md](RELEASE.md), so testers can use the released Levels 1–20.

## Milestones

### M1 — Foundation · L · ✅ done (2026-11-25)
Delivered:
- **Repository.**
  - git initialized, with ignores for the 20 GB of ComfyUI data, secrets and builds.
  - ComfyUI data moved to `.tools/comfy-data`. The launcher was updated and checked by a real render.
- **Backend** (`server/`, FastAPI).
  - Accounts: argon2id, JWT, rotating refresh tokens with reuse detection.
  - Family profiles and consent records. GDPR account deletion.
  - Versioned progress sync with optimistic concurrency.
  - Content packs with ETags.
  - AI tutor gateway with SSE streaming, per-user rate limit, daily token budget and usage metering.
  - Provider registry: Anthropic via the official SDK, and Ollama. Speech interfaces defined.
  - Alembic migrations. Docker Compose for Postgres 17 and Redis 7. A Dockerfile.
- **Content.** Format 2 (stages → levels → units, rich vocabulary with IPA, respellings and review status), a validator and compiler, and the v1 lessons converted.
- **Android.**
  - Target and compile SDK 35.
  - Optional sign-in, create account and sync, with a merge that never loses work. Server and AI status shown in the app.
  - HTTPS-only release network config. The token is excluded from backups.
  - Manual DI container.
- **Asset pipeline.** API-format FLUX 3 Klein workflow and a reproducible batch runner with sidecars.
- **Tests.**
  - 22 server tests, passing on SQLite and Postgres.
  - 6 content tests.
  - 33 Android unit tests.
  - Manual end-to-end on the emulator: create account, sync, wipe app, sign in, restore.

**Moved to M2** (they belong with the new learning engine): Room database, navigation-compose and the design-system package.

### M2 — Core learning experience · XL · ✅ done (2026-11-26, tag `m2`)
Scope changed by the owner's M2 brief: five complete French levels, 30 scenarios, the AI tutor and full Android navigation moved into M2. Urdu content is deferred, but the architecture is multilingual.

| WP | Delivered | Evidence |
|---|---|---|
| WP1 Multilingual engine | Language registry (BCP 47); format 3: courses hold only the learning language, with i18n/pron overlays per explanation language; packs per (course, explanation language, stage); profile language roles; enrollments; any-pair tutor | compiler tests with fr←en, partial fr←ur and en←fr fixtures; server language tests; Android reversed-pair test |
| WP2 Five levels | French levels 1–5 (Pre-A1→A2.1): 19 units, 88 lessons, 222 words, 172 sentences, 22 grammar topics; checkpoints, listening, speaking, review lessons, level tests; progression, placement, SM-2-style SRS, 18 achievements, XP rules | a perfect learner plays all 88 lessons and 5 level tests in a unit test; a failed test keeps the next level locked |
| WP3 Vocabulary and pronunciation | IPA (checked with espeak-ng; 21 reviewed exceptions), English-speaker respellings, syllables and stress, gender, plural and feminine forms, register, usage notes, examples, related words; vocabulary details screen; audio via device TTS (labelled) | `check_ipa.py`: 241 forms, 0 unreviewed differences |
| WP4 Scenarios | 30 branching scenarios (Pre-A1→B1.1, the requested category split); offline engine with free text, typo/accent tolerance, keywords, retries, hints, scoring; AI-voiced mode grounded in the script | every accepted answer leads to its own branch; all 30 play to the end; device run completed |
| WP5 AI tutor | Learning, immersion and interview modes; native, learning, explanation and interface languages, CEFR, lesson context and mistake history; verified (content) vs unverified (AI) corrections; SSE; budgets, rate limits, usage records; local qwen2.5:7b by default | server tests; live runs on qwen2.5:7b |
| WP6 Android | 15 connected screens (navigation-compose), design system, on-device record store (platform SQLite), granular sync with tombstones (fixes the M1 resurrected-mistakes bug), bundled offline packs, M1 migration, Spanish and German converted, speaking exercises | 50 Android unit tests; emulator walkthrough (lesson, scenario, tutor, vocab, progress, profile, course switch) |
| WP7 Visual identity | Three ComfyUI art directions (mascot, expressions, poses, environment, lesson-screen concept), documented workflow, export tool | see ASSET_PIPELINE.md §6. **Waiting for the owner's choice.** |
| WP8 QA and release | Server 44, content 10, Android 50 tests; migrations tested on SQLite and Postgres; docs updated | `m2` tag |

Known limits carried forward:
- App interface strings are English (`ui_lang` is stored but not used yet). *Fixed in M3 WP9a: all strings are resources and `ui_lang` drives the interface; English is still the only translation.*
- Urdu overlays and guides are not written.
- Recorded native audio is not available; audio uses device TTS.
- Speaking needs a device speech recognizer.
- Scenario and tutor screens need the server for AI mode.
- Spanish and German have no IPA or pronunciation guides yet.

### M3 — Clean redesign, characters and localisation · L · in progress
The owner's M3 brief (2026-11-26) replaced the original M3 scope: the scenario engine, scripted mode, AI roleplay and
the 30 scenarios already shipped in M2. Full plan and audit: [M3_PLAN.md](M3_PLAN.md).

Owner decisions: clean, modern Facebook/LinkedIn-style UI in light and dark themes; five generic stickman characters
(Tina, Sarah, James, David, Lucas) drawn by one rig; Kami stays as the brand mascot; the full character library waits for
approval of the comparison sheet.

| Order | WP | Status | Evidence |
|---|---|---|---|
| 1 | WP1 Serious M2 fixes (monotonic sync merge, QA isolation, scenario XP) | ✅ `8a3e563` | two-device merge tests |
| 2 | WP2 Design system (light/dark tokens, components, contrast test) | ✅ code; previews shown | `ThemeContrastTest`, `docs/design-preview/` |
| 3 | WP9a Localisation foundation | ✅ | see below |
| 4 | WP5 Stickman comparison sheet + shared rig | Humans provisionally approved (keep the shared rig); motions made more natural | `characters.jpg`, `RigTest` |
| 4b | WP5 Kami redesign: 3 concepts | ⏳ **waiting for owner choice** | `screen=kami` / `kamianim` |
| 5 | WP5 Expression and pose library | blocked on approval | — |
| 6 | WP3 Home dashboard redesign | next | — |
| 7 | WP4 Learning map and level progression | — | — |
| 8 | WP7 Lesson and conversation redesign | — | — |
| 9 | WP9b Interface translations, reviewer mode | — | — |
| 10 | WP10 Regression, tablet/landscape, docs, tag `m3` | — | — |

**WP9a delivered:**
- Every interface string is an Android resource: 404 strings and 11 plurals, with numbered placeholders.
- The domain layer returns codes, not English. `Instruction` and `GradeNote` codes cover exercise instructions and
  grading notes; achievements are ids mapped to resources.
- Network, sync and view-model messages are `UiText`, resolved when shown. Messages the server writes are shown as sent.
- Per-app interface language comes from `LanguagePrefs.ui` and is applied in `attachBaseContext` by `AppLocale`; no
  AppCompat. It is applied only when translations exist (today: English), so an untranslated choice never half-switches
  the app. Debug builds offer the `en-XA` and `ar-XB` pseudo-locales.
- The learning language, native language, explanation language and pronunciation-guide language stay independent.
  Changing the interface language reloads nothing: no course data, no progress.
- **Still English (server-generated, not interface strings):**
  - validation and authentication errors written by the server (shown as sent);
  - AI tutor replies, corrections and explanations;
  - AI scenario replies and hints.

  The tutor already receives `ui_lang` and the explanation language. Localising server messages and steering AI
  output language is WP9b. Scripted scenario lines are course content and follow the explanation language.
- Tests:
  - `HardcodedStringsTest` scans all app code with a baseline of 0;
  - `LocalizationTest` covers placeholders, plurals, unused resources, fallback, language-role independence and
    persistence;
  - `tools/qa/locale_check.py` switches to `en-XA` on the emulator, restarts the app, and checks that course data and
    progress are unchanged.

### M3+ — Learning path, FSRS review system and challenges · XL · Phase 0 plan awaiting owner review
- Full plan, audit, data models, migration and decisions: [LEARNING_ENGINE_PLAN.md](LEARNING_ENGINE_PLAN.md).
- Decisions D1–D12 confirmed 2026-11-27. Phases: 1 hierarchy and challenge resume → 2 FSRS-6 → 3 review engine →
  4 daily planner → 5 stories → 6 pronunciation and Kami B → 7 QA. R1–R6 approved 2026-11-28; Phase 1 plan in §10, Q1–Q3 approved 2026-11-28.
- WP1a done (`6095091`): unit facts, outcome review states, CEFR coverage, level 2 → A1.1. Existing ids, records and progress unchanged.
- WP1b done (`550f59b`): the app reads unit facts and review states; release packs and the release gate.
- WP1c prepared: 15 level goals and 36 unit outcomes, all `draft_ai`, wait for the owner in `docs/outcome-review.html`. Nothing is approved.

### M4 — AI tutor · L · in progress
Done: text chat, voice calls (tap to talk, phone voice, subtitles), the three modes, and free hosted models with a fallback chain across services. Open: personalization, session summaries, cost dashboard. The local-model benchmark is no longer needed for the tutor, because hosted free models replaced the local default.
- **Chat tutor.** Text, voice messages and live voice. Learning, immersion and interview modes.
- **Personalization.** Learner memory, corrections fed into the notebook, personalized exercises and next-lesson recommendations.
- **Session summaries.**
- **Cost and latency dashboard** built from `ai_usage`.
- **Better local model.** Benchmark free local models (for example 7–9B instruct models) against `llama3.2`, because 3B corrections are weak.

### M5 — Pronunciation studio · XL
- **Recording with consent.**
- **Scorer.** wav2vec2 phoneme CTC, alignment and prosody, run as a separate service.
- **Feedback.** Per-phoneme report, mouth tips, A/B playback and history.
- **Calibration.** The calibrated accuracy is documented.

### M6 — AI video tutor · L
- **Call-style UI.**
- **Avatar.** Compose cut-out rig with viseme lip-sync and live subtitles.
- **Personas.** 7 personas, with the `AvatarProvider` seam for future providers.

### M7 — Graphics and characters · L
- **Character bible** and expression/pose sheets for the chosen direction.
- **Rig parts.**
- **Illustrations.** Badges, vocabulary cards for levels 1–20 and the 30 scenario backgrounds.
- **Optimization pipeline.** WebP output in Android density buckets.

### M8 — Content expansion · XL
- **Scale-up.** Levels 21–100 and 300+ scenarios. *Levels 21–40 (to B2) were built early, on 2026-12-17; they are drafts and not in release builds.*
- **Grammar library.**
- **Admin CMS** with a draft → reviewed → published workflow.
- **More languages.** More native languages (Arabic, Hindi, Spanish, French), and Spanish and German upgraded to format 2.

### M9 — Advanced features · M
- **Analytics** and an offline pack manager.
- **Goal-based paths:** DELF, life in France, job interview.
- **Writing assistant** and culture notes.
- **Social.** Opt-in leagues and a family dashboard.
- **Review research:** mine user reviews to re-prioritize.

### M10 — Production · L
- **Performance and security.** Performance work, security review, load tests.
- **Infrastructure.** Hosting chosen with the owner, backups, monitoring. *Owner chose free hosting (2026-12-22): an Oracle Always Free VM, with Google Cloud's free e2-micro as the backup.*
- **Release.** Release signing, Play listing, privacy policy and GDPR flows.

### M4 — Stability, characters and UI redesign

- M4.0 stability: done; cause, fixes and evidence in `M4_STABILITY.md`. M3+ Phase 2 (FSRS) stays paused; outcomes still await review.
- M4.1 design system: approved 2026-11-29. Reward pages and phone fixes done.
- M4.2 characters: David plays Marc (roles are data), Kami's visible wave, vocabulary labels. Done.
- Daily goal and Home: approved 2026-11-29 (`DAILY_GOAL.md`).
- Shared components and theme on every screen: done.
- M4.3 path and level screens, XP activity type, small screens and large text: done, waiting for the owner's review (`M4_PATH.md`).
- Character roles: approved and applied to all 30 conversations.
- Not in M4 (owner, 2026-11-29): Today's plan, passport stamps.
- M4.3 fixes: lesson length, progress, mistake practice, locked conversations, alignment, transitions: done, waiting for review (`M4_FIXES.md`).
- M4.3b lesson parts, XP once per lesson: approved 2026-11-30, acceptance tests pass (`M4_SUBLEVELS.md`).
- M4.3d character voices in the conversations and, since the owner's decision of 2026-11-30, in French lessons and vocabulary (`CHARACTER_VOICES.md`).
  Final voice approval waits for a native French listener.
- M4.4a lesson and exercise screens: approved 2026-12-01, with the narrator assignment.
- M4.4b vocabulary and conversation, M4.4c tutor, profile, settings, onboarding, M4.5 final QA on the emulator: done, waiting for review (`M4_DESIGN.md`).
  Not done: testing on a physical phone, phone-call interruption, a native French listener.
- FSRS Phase 2 stays paused for all of M4. The 51 outcomes stay drafts.

## Dependencies

```
M1 ─► M2 ─► M3 ─► M4 ─► M6
       │      └────► M5 ─┘
       └─(parallel) art-direction spike ─► M7
M2+M3 ─► M8 ─► M9 ─► M10
```

## Risks

| Risk | Impact | Mitigation |
|---|---|---|
| Content scale (≈ 1,000 words, 35 grammar points and 30 scenarios for the MVP) | Quality and schedule | Template-driven units, LLM drafts plus human review, a validator, shipping level by level. |
| Native review of Urdu translations and respellings | Wrong guidance for learners | A respelling rule engine plus human overrides. The owner or a reviewer checks Urdu. Items stay `draft` until reviewed. |
| Local LLM quality (`llama3.2` 3B gives weak corrections) | Tutor feels unreliable | Free hosted models (Groq, Gemini, OpenRouter) replaced the local default. Free tiers can change or rate-limit, so the tutor falls back across services. Claude only after approval. Clear "AI tutor" labelling. |
| Pronunciation scoring accuracy for L2 speech | Learner trust | Calibration set, coarse bands, honest wording. |
| LLM cost once paid models are enabled | Unit economics | Cost-effective default tier, caching, budgets, metering (already in place). |
| Character consistency with diffusion on 8 GB VRAM | Off-model art | Reference-edit workflow, a LoRA if needed, int8 model. |
| GDPR (voice, children) | Legal | Consent records and account deletion are in M1. Retention rules come in M5. |
| Similarity to Duolingo | Brand and legal | Original mascot and palette. The first probe render was green, so the art directions will avoid a predominantly green mascot. Distinct path layout. |
| Snapshot sync can resurrect a mistake cleared on only one device | Minor annoyance | Per-event sync with tombstones in M2. |
