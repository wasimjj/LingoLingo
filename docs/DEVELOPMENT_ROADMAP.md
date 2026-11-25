# Development roadmap

Each milestone ends with: the app runnable, tests green, docs updated and a git commit (with a tag `m1`, `m2`, …).
Complexity uses S/M/L/XL, where XL means several weeks of focused work even with AI assistance. **Content and art reviews by humans are on the critical path.** Code is not the bottleneck.

## MVP scope (recommended)

**French for English and Urdu speakers, Android, stages 1–2 (levels 1–20), 30 scenarios, AI chat + roleplay, pronunciation studio, SRS, mistake notebook, optional account.**

The MVP proves the core claim, "speak in real situations with real feedback", before the content scale-up. The video tutor, 300 scenarios, leagues, family and CMS follow.

## Milestones

### M1 — Foundation · L
1. `git init`. Ignore the build, ComfyUI data (`models/`, `input/`, `temp/`, `user/`, `*.log`), `.tools/`, `assets-src/` and `.env`. Initial commit of the current working app.
2. Toolchain bump: SDK 35/36 platform, AGP, Kotlin, Compose BOM. Re-run all tests.
3. App restructure: `navigation-compose`, an `AppContainer`, per-feature ViewModels, Room with migration from `profile_v1`, and a design-system package (tokens, typography including the dyslexia font option, components).
4. Content schema v2 (stages, levels, units, steps, rich vocabulary, grammar) + `tools/content` compiler and validator (Python). Today's lessons are converted into stage 1 so nothing is lost.
5. `server/` skeleton:
   - FastAPI, SQLAlchemy and Alembic, with SQLite in development.
   - Auth: register, login, refresh, profiles, family profiles.
   - `/health`, `/content/packs`, `/sync`.
   - Provider interfaces with Anthropic and Ollama LLM adapters.
   - pytest.
6. App: optional sign-in screen, and an API client with offline fallback.

Tests: Room migration, content compiler, auth (register, login, refresh, revoke), sync conflict rules.

### M2 — Learning engine · XL
100-level structure in the engine and UI (stage map, level screen, checkpoints, exams) · step types for grammar challenge, reading and listening comprehension · FSRS scheduler + daily revision · mistake notebook by skill · vocabulary page (IPA, respelling, syllables, stress, gender, plural, examples, related words, audio at normal and slow speed) · respelling engine: IPA → native-language rules (English and Urdu first) + a human override file · Piper pre-rendered audio in packs · achievements, daily challenges, certificates, skill radar, challenge mode · placement test.

Content: French stages 1–2 fully reviewed. The level and unit skeleton for all 100 levels is a draft.

Tests: SRS scheduling, placement convergence, respelling rules (golden files), XP and achievement rules.

### M3 — Real-life scenarios · L
Scenario engine (objectives, branches, success criteria, scoring) · scripted demo mode (offline) · AI roleplay via the orchestrator with structured turns · dynamic difficulty A1–C1 · voice turns (device STT → SSE → TTS) · the first **30 scenarios** (categories A–D plus key France-specific ones), all human-reviewed.

Tests: scenario schema, the near-duplicate detector, difficulty-band prompts (fixtures), and orchestrator tests with a recorded-response provider. The recorded provider is a test double only, never used in production.

### M4 — AI tutor · L
Chat tutor (text, voice messages, live voice), learning and immersion modes, interview mode · learner memory · corrections into the notebook · personalized exercise generation · next-lesson recommendation · session summaries · `ai_usage` cost and latency metering · rate limits and budgets.

### M5 — Pronunciation studio · XL
Recording with consent · wav2vec2 phoneme scorer + alignment + prosody · per-phoneme report UI · mouth tips · A/B playback · progress history · calibration on a labelled set, with the accuracy measured and documented.

### M6 — AI video tutor · L
Call-style UI, Compose avatar rig renderer, viseme lip-sync, live subtitles, repeat-after-me, speed and difficulty controls, 7 personas, and the `AvatarProvider` seam for future video avatars. Optional: LiveKit full-duplex spike.

### M7 — Graphics and characters · L (mostly art review)
ComfyUI workflows and batch runner → 3 directions → **owner picks one** → character bible → expressions and poses → rig parts → badges, vocabulary cards for stages 1–2, scenario backgrounds for the 30 scenarios.

**Note:** an early part of M7 (the direction spike) should run **in parallel with M2**, so the UI is built around the chosen style.

### M8 — Content expansion · XL (content-bound)
300+ scenarios, the full 100 levels for French, grammar library, listening content with accents and noise, admin CMS (Jinja/HTMX) with draft → reviewed → published flow, more native languages (Arabic, Hindi, Spanish, French as native) and Spanish and German upgraded to schema v2.

### M9 — Advanced features · M
Analytics dashboard, offline pack manager, personalized paths by goal (DELF, France life, interview), writing assistant, culture notes, opt-in weekly leagues, family dashboard, user-review research to re-prioritize.

### M10 — Production · L
Performance passes (startup, memory, APK size), security review, load tests, Postgres deployment, object storage, backups, monitoring, release signing, Play Store listing, privacy policy and GDPR flows.

## Dependencies

```
M1 ─► M2 ─► M3 ─► M4 ─► M6
       │      └────► M5 ─┘
       └─(parallel) M7-direction spike ─► M7 full
M2+M3 ─► M8 ─► M9 ─► M10
```

## Risks

| Risk | Impact | Mitigation |
|---|---|---|
| Content scale: about 3,500 items, 150 grammar points and 300 scenarios per language | Quality and schedule | Template-driven units, an LLM-draft + human-review workflow, a validator, and shipping stage by stage. |
| No native-speaker reviewer | Wrong or unnatural content | Owner review for French (likely possible); budget for paid review of Urdu, Arabic and Hindi respellings. |
| Pronunciation scoring accuracy for L2 speech | Learner trust | Calibration set, coarse bands, honest wording, and a server-side model choice that can be upgraded. |
| LLM cost per active user | Unit economics | Caching, history summarization, budgets, a cheap model for side tasks, cost metering from M4. |
| Latency of the voice loop | Feels unnatural | Device STT, streamed output, sentence-by-sentence TTS, and a later full-duplex upgrade. |
| Character consistency with diffusion, and 8 GB VRAM | Off-model art | Reference-edit workflow, a character LoRA if needed, int8 model, 1024 px max with an upscale pass. |
| Rig part separation is manual | Art schedule | A small number of rigged characters (mascot + 3 personas first). |
| GDPR (voice data, children) | Legal | Consent model, retention defaults, deletion and export, child policy, all built in M1–M5. |
| Similarity to Duolingo (trade dress) | Legal and brand | Original mascot, palette, path layout (stage map, not a single zig-zag) and copy. Reviewed at M7. |
| Licences: espeak-ng is GPL-3 (build-time tool only), model licences | Distribution | GPL tools are not shipped in the app; their *outputs* are data. Licences are recorded per model and asset. |
| Project root polluted by ComfyUI data | Accidental multi-GB commits | M1 step 1 (ignore rules or move the base directory). |

## Decisions needed from the owner before M1

1. Approve the **MVP scope** (French for English and Urdu speakers, stages 1–2, 30 scenarios).
2. **Backend:** Python FastAPI (recommended) or something else.
3. **Default LLM:** `claude-opus-5-5` (recommended for quality), or a cheaper default (`claude-sonnet-5-5`, `claude-haiku-5-5`, local Ollama). Is an `ANTHROPIC_API_KEY` available for development?
4. **ComfyUI data location:** move it to `.tools/comfy-data/` (recommended; I would update `start-comfyui.bat` and move the model files), or leave it and git-ignore it.
5. **Hosting target** for the backend after development (a VPS with a GPU, a CPU-only VPS, or local only for now).
