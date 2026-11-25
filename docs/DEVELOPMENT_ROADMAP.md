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
- App interface strings are English (`ui_lang` is stored but not used yet).
- Urdu overlays and guides are not written.
- Recorded native audio is not available; audio uses device TTS.
- Speaking needs a device speech recognizer.
- Scenario and tutor screens need the server for AI mode.
- Spanish and German have no IPA or pronunciation guides yet.

### M3 — Real-life scenarios · L
- **Scenario engine.** Objectives, branches, success criteria and scoring.
- **Scripted demo mode** that works offline and is labelled as scripted.
- **AI roleplay** through the orchestrator with structured turns, plus dynamic difficulty A1–B1.
- **Voice turns.** Device STT → SSE → TTS.
- **The 30 MVP scenarios,** all reviewed.

### M4 — AI tutor · L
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
- **Scale-up.** Levels 21–100 and 300+ scenarios.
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
- **Infrastructure.** Hosting chosen with the owner, backups, monitoring.
- **Release.** Release signing, Play listing, privacy policy and GDPR flows.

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
| Local LLM quality (`llama3.2` 3B gives weak corrections) | Tutor feels unreliable | Benchmark free 7–9B models in M4. Claude only after approval. Clear "AI tutor" labelling. |
| Pronunciation scoring accuracy for L2 speech | Learner trust | Calibration set, coarse bands, honest wording. |
| LLM cost once paid models are enabled | Unit economics | Cost-effective default tier, caching, budgets, metering (already in place). |
| Character consistency with diffusion on 8 GB VRAM | Off-model art | Reference-edit workflow, a LoRA if needed, int8 model. |
| GDPR (voice, children) | Legal | Consent records and account deletion are in M1. Retention rules come in M5. |
| Similarity to Duolingo | Brand and legal | Original mascot and palette. The first probe render was green, so the art directions will avoid a predominantly green mascot. Distinct path layout. |
| Snapshot sync can resurrect a mistake cleared on only one device | Minor annoyance | Per-event sync with tombstones in M2. |
