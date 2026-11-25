# Technical architecture

## 1. Overview

```
┌──────────────────────── Android app (Kotlin / Compose) ────────────────────────┐
│ UI feature modules: path · vocab · studio · scenarios · chat · call · grammar ·│
│   notebook · progress · challenges · profile · placement                       │
│ Domain (pure Kotlin): step engine · grader · SRS (FSRS) · streak · XP ·        │
│   achievements · difficulty                                                    │
│ Data: Room DB (progress, SRS, notebook, history) · content packs (JSON+media) · │
│   ApiClient                                                                    │
│ Device services: TTS (Android) · STT (SpeechRecognizer) · AudioRecord ·        │
│   avatar renderer                                                              │
└───────────────┬────────────────────────────────────────────────────────────────┘
                │ HTTPS (JSON + SSE streaming), JWT
┌───────────────▼─────────────────── Backend (Python / FastAPI) ─────────────────┐
│ auth · profiles/family · sync · content API + pack builder · scenarios ·       │
│ tutor orchestrator · speech (STT, pronunciation) · TTS cache ·                 │
│ gamification (leagues, challenges) · analytics · admin CMS (server-rendered)   │
│ Provider adapters: LlmProvider · SttProvider · TtsProvider · PronunciationScorer│
│   · AvatarProvider                                                             │
└──────┬──────────────┬──────────────────┬──────────────────┬───────────────────┘
   PostgreSQL     Object storage     LLM APIs / local     Local models (GPU/CPU):
 (SQLite in dev)  (local disk in dev) (Claude, Ollama…)   faster-whisper, wav2vec2
                                                          phoneme CTC, Piper TTS

Offline tooling (dev machine): content compiler (validate → G2P/IPA → respell → packs),
ComfyUI asset pipeline (workflows → batch → optimize → app resources / packs).
```

## 2. Architecture decisions (ADRs)

| # | Decision | Why | Alternatives rejected |
|---|---|---|---|
| 1 | **Keep the native Android Kotlin/Compose app** and extend it. | It works, is tested and is accessible. A rewrite would throw away that value. | Flutter or React Native rewrite: costly, no gain for an Android-first MVP. |
| 2 | **Backend in Python 3.12 + FastAPI.** | The speech and ML stack (faster-whisper, wav2vec2, phonemizer, librosa) is Python. FastAPI has async, SSE and OpenAPI built in. | Ktor (shares Kotlin, but speech ML would need a Python sidecar anyway), Node. |
| 3 | **PostgreSQL 17** (Docker locally, managed later) via SQLAlchemy 2 + Alembic. **Redis 7** for shared rate limits and caching now, and for queues and real-time fan-out later. SQLite is used only for fast unit tests. | Free, scales, JSONB for flexible content. Redis is optional at runtime: limits fall back to per-process if it is down. | MongoDB (relational data dominates), Supabase (vendor lock-in, paid tiers). |
| 4 | **Room on the device** replaces the SharedPreferences JSON blob (**M2**). M1 syncs the existing profile as a versioned snapshot with a merge that never loses work. | SRS needs thousands of indexed rows and incremental writes. | DataStore (still a blob), SQLDelight (fine, but Room is the AndroidX standard). |
| 5 | **Content lives as files in git** (`content/`, YAML) and is **compiled** into versioned packs. The DB is populated from the packs. The CMS (Milestone 8) edits the DB and exports to files. | Reviewable diffs, validation in CI, no code changes to add a language. | Hand-written JSON in assets (today's approach; does not scale). |
| 6 | **Provider abstraction** for LLM, STT, TTS, pronunciation and avatar. Each is an interface, a registry and a config entry. | Swap models without app changes. Run local models for free development. | Calling one vendor's SDK from feature code. |
| 7 | **The LLM is called only from the backend.** Keys live in server env. Per-user rate limits and cost caps. | Security. "Never expose API keys in frontend code." | Calling the LLM directly from the app. |
| 8 | **Live speech recognition on the device** (Android `SpeechRecognizer`) for conversation turns. **Server faster-whisper** for voice messages and as a fallback. | Free, low latency, works with on-device models on newer phones. | Cloud-only STT (cost and latency). |
| 9 | **Pronunciation scoring on the server:** wav2vec2 phoneme CTC (multilingual espeak-phoneme model, Apache-2.0) + forced alignment against the expected IPA + pitch and duration analysis (librosa). | Open-source, phoneme-level output, runs on CPU for short clips. | Azure Pronunciation Assessment (good but paid, with data leaving the system). Kept as an optional adapter. |
| 10 | **TTS tiers:** Android TTS (offline, free, default) → Piper (open-source neural, MIT, pre-renders word and sentence audio into packs and supports several accents) → optional premium adapter (ElevenLabs etc.). | Quality for vocabulary audio without per-play cost. | Premium TTS for everything (cost). |
| 11 | **Turn-based voice first** (STT → streamed LLM → TTS). LiveKit/WebRTC full-duplex later, behind the same `ConversationTransport` interface. | Much simpler, reliable, cheap. Full duplex is a Milestone 6+ upgrade. | Starting with WebRTC: high complexity before the tutor logic is proven. |
| 12 | **Avatar = layered 2D cut-out rig drawn in Compose** (WebP part layers, bone transforms, a viseme set for the mouth) behind `AvatarRenderer`. | No dependency, small, works with ComfyUI-generated parts. Lip-sync is driven by viseme timings from the text plus the audio envelope. | Rive (great runtime, but assets need the Rive editor; kept as a future adapter), Spine and Live2D (commercial licences). |
| 13 | **Admin CMS is server-rendered** (Jinja2 + HTMX) inside FastAPI. | No separate JS build. Usable in a desktop browser. | A separate React app (more tooling). |
| 14 | **Navigation:** `navigation-compose` (M2). **DI:** a manual `AppContainer` (done). **Network:** platform `HttpURLConnection` + `org.json` (done, no new library). | Fewest dependencies. Revisit OkHttp when streaming (SSE) and audio upload arrive in M3/M4. | Hilt, Retrofit (not needed at this size). |
| 15 | **SRS = FSRS-style scheduler** in the Kotlin domain module, with the same algorithm on the server for sync and analytics. | A modern, open algorithm that beats SM-2 on retention per review. | Random review (what exists today). |
| 16 | **Auth:** guest-first (fully offline), optional account. Email + password (argon2id) + rotating refresh tokens. Google Sign-In later. Family = one account, several profiles. | Offline learners never need an account. Accounts unlock sync, AI, leagues and family. | Mandatory login. |

## 3. Provider interfaces (backend)

```python
class LlmProvider(Protocol):
    async def stream(self, req: ChatRequest) -> AsyncIterator[ChatEvent]: ...   # text deltas, usage
    async def complete_json(self, req: ChatRequest, schema: type[T]) -> T: ...  # structured output

class SttProvider(Protocol):
    async def transcribe(self, audio: AudioClip, lang: str, hint: str | None) -> Transcript: ...

class TtsProvider(Protocol):
    async def synthesize(self, text: str, voice: VoiceId, rate: float) -> AudioAsset: ...  # cached by hash

class PronunciationScorer(Protocol):
    async def score(self, audio: AudioClip, expected: ExpectedUtterance) -> PronunciationReport: ...

class AvatarProvider(Protocol):   # future: photoreal or video avatars
    async def open_session(self, persona: PersonaId) -> AvatarSession: ...
```

Planned adapters: `AnthropicLlm` (official `anthropic` SDK), `OllamaLlm` (free local development), `OpenAiLlm` (optional); `FasterWhisperStt`, `DeviceStt` (the client does the work); `PiperTts`, `PremiumTts`; `Wav2Vec2Scorer`, `AzureScorer` (optional).

**Model choice is configuration only** (`LLM_PROVIDER`, `LLM_MODEL_DEFAULT`, `LLM_MODEL_STRONG`). Feature code asks for a *tier* (`DEFAULT` for everyday turns, `STRONG` for complex reasoning and content drafting), never a model name. Per the owner's decision, the default tier is a cost-effective model. With no `ANTHROPIC_API_KEY`, `auto` selects local Ollama. Paid models are enabled only with the owner's approval (docs/SETUP.md §3).

## 4. Repository layout (target)

```
app/                      Android app (existing)
server/                   FastAPI backend
  multilingo/api/ …/domain/ …/providers/ …/admin/ …/db/
  tests/
content/                  source content (YAML), per target language
  fr/levels/stage-01/level-01.yaml …
  fr/vocab/*.yaml   fr/grammar/*.yaml   fr/scenarios/<category>/<id>.yaml
  shared/personas/*.yaml   shared/respelling/<target>-<native>.yaml
tools/
  content/                compiler + validator (Python)
  comfy/workflows/*.json  ComfyUI API-format workflows
  comfy/manifests/*.yaml  batch jobs
  comfy/run_batch.py  optimize_assets.py
assets-src/               raw generated art (git LFS or ignored; see ASSET_PIPELINE.md)
docs/
```

## 5. Data flow examples

**Roleplay turn (voice):**
1. The device STT returns a partial transcript, then the final one.
2. `POST /scenarios/{id}/turns` (SSE).
3. The orchestrator builds the prompt from the scenario state, the learner's level and their known vocabulary.
4. The LLM streams a structured turn `{reply, correction?, hint?, goal_progress}`.
5. The server streams text deltas to the client.
6. The client starts TTS on each sentence boundary, and the avatar takes visemes from that text.
7. The turn and its corrections are stored, and mistakes go to the notebook.

**Pronunciation attempt:**
1. Record 16 kHz mono with AudioRecord.
2. `POST /pronunciation/score` with the audio and the expected item id.
3. Wav2vec2 phoneme posteriors are aligned to the expected IPA. GOP-style scores per phoneme, plus pitch and duration features.
4. The response is a report JSON.
5. The client renders the per-phoneme feedback and tips from content (`phoneme_tips` per language).

## 6. Security

- JWT access tokens (15 min) and refresh tokens (30 days, rotating, stored hashed).
- Rate limits per user and per IP (slowapi). LLM token budget per user per day.
- Upload limits (audio ≤ 30 s, size checked). Input validation with Pydantic.
- CORS locked to the admin origin. Admin routes require an `admin` role.
- Secrets only in server env. `.env` is git-ignored.
- Audio stored encrypted at rest when retention is on.
- Logs carry no transcripts unless the user opts in.

## 7. Observability

Structured logs. Per-request timing for LLM, STT, TTS and scoring. Token usage and cost per session written to an `ai_usage` table. A simple admin dashboard page shows latency and cost percentiles (PRODUCT_REQUIREMENTS §5).

## 8. Multilingual model (M2 · WP1)

Any learning language can be combined with any native language. The parts are separated:

- **Language registry:** `content/languages.yaml` uses BCP 47 codes and records script, direction, TTS locale and pronunciation system. It is compiled into `index.json`. The server serves it at `GET /v1/content/languages` and validates every language code against it.
- **Course = learning language.** Source content (vocab, sentences, grammar structure, levels, scenarios) contains no translations.
- **Overlays per explanation language:** `i18n/<lang>/` holds translations, glosses, titles, grammar explanations and scenario instructions. `pron/<lang>/` holds pronunciation guides written for speakers of that language.
- **Packs per (course, explanation language, stage)**, with coverage tracking. Only complete packs are offered for enrollment.
- **Independent learner roles:** native, interface, translation and pronunciation languages on `profile`. Learning languages are `enrollment` rows (`course_id`, `explain_lang`, `start_level`).
- **Exercise engine:** packs are adapted into the existing `Course` model. Exercises only see "target text" and "native text", and per-language answer rules (`LanguageRules`, for example optional articles) come from the language code. Writing-system limits: word-bank tokenization assumes space-separated languages. Japanese and Chinese courses will need a tokenizer per script, which is noted for a later milestone.
- **AI tutor** receives language *names* from the registry, so prompts work for any pair.

## 9. Device data, offline content and sync (M2 · WP6)

- **Content:** compiled packs are bundled into the APK (`bundleContentPacks`), so every lesson, word page and scripted scenario works offline. `PackRepository` prefers newer packs downloaded from `/v1/content/packs`, checked against their SHA-256.
- **Progress:** stored as granular records in the platform SQLite database (`SqliteRecordStore`). There is one table, `record(kind, key, data, deleted, ts, dirty)`. Kinds: lesson, level_test, xp, srs, mistake, achievement, scenario, pref, enrollment. Totals such as XP, streak and stats are always derived from records, never stored.
- **Sync** (`POST /v1/profiles/{id}/sync`):
  - The client pushes dirty records and pulls changes since its cursor.
  - Each record resolves independently: the later client timestamp wins.
  - Deletions are tombstones, so a cleared mistake cannot come back.
  - XP events are append-only with unique keys, so they are never lost or doubled.
  - Repeating a sync is harmless.
  - The M1 snapshot endpoint stays for old app versions.
- **Migration:** on first launch, the M1 profile document is converted into records (`LegacyMigration`, idempotent). Old lesson and item ids are mapped through `content/<course>/v1-map.json`. The old document stays as a backup.
- **AI grounding:**
  - The server reads the same packs (`PackStore`).
  - Scenario objectives are judged by a Python port of the app's matcher.
  - Tutor corrections derived from course content are marked verified; model corrections are marked unverified unless `LLM_TRUSTED_CORRECTIONS=true`.
