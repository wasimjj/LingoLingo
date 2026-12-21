# Setup, configuration and deployment

Everything runs on one Windows PC during development. No paid service is required.

## 1. Prerequisites

| Tool | Used for | Install |
|---|---|---|
| JDK 17 | Android build | Bundled with Android Studio, or Temurin 17 |
| Android SDK, platform 35 | Android build | Android Studio, or `sdkmanager "platforms;android-35"` |
| Android emulator AVD `MultiLingo_API_34` | Running the app | Already created. See README → Emulator dev loop |
| Python 3.12+ (3.13 tested) | Backend, content and asset tools | python.org |
| Docker Desktop | PostgreSQL 17 and Redis 7 | docker.com. Start it before the backend |
| Ollama (optional, free) | Local AI tutor | ollama.com, then `ollama pull llama3.2` |
| ComfyUI (optional) | Art pipeline | Already installed in `.tools/ComfyUI`. See §6 |

## 2. First-time setup

```powershell
Copy-Item .env.example .env            # then edit .env (see §3)
.\scripts\dev-server.ps1 -Setup        # creates server\.venv, installs dependencies, starts the backend
```

`.env` is git-ignored. Generate secrets with:

```powershell
python -c "import secrets; print(secrets.token_urlsafe(48))"
```

## 3. Environment variables (`.env` at the repository root)

| Variable | Default | Purpose |
|---|---|---|
| `ENV` | `development` | Environment name |
| `JWT_SECRET` | *(required, ≥ 32 chars)* | Signs access tokens. Changing it signs everyone out |
| `CORS_ORIGINS` | empty | Comma-separated browser origins (the admin UI later) |
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | `multilingo` / `multilingo` / *(required)* | Used by `docker-compose.yml` to create the database |
| `DATABASE_URL` | SQLite file | SQLAlchemy URL, e.g. `postgresql+psycopg://multilingo:<pw>@127.0.0.1:5432/multilingo` |
| `REDIS_URL` | none | Shared rate limits and caching. Without it, limits are per-process (fine for one dev server) |
| `LLM_PROVIDER` | `auto` | `auto` uses Anthropic if a key **and** a model are set, else the hosted API if `OPENAI_API_KEY` is set, else Ollama. Also `anthropic`, `openai`, `ollama` or `none` |
| `OPENAI_BASE_URL` / `OPENAI_API_KEY` | Groq / empty | Any OpenAI-compatible API. Groq's free tier needs no card; the key stays on the server |
| `OPENAI_MODELS` | `openai/gpt-oss-120b,llama-3.3-70b-versatile,openai/gpt-oss-20b,llama-3.1-8b-instant` | First is used; the next take over when a model is rate limited or withdrawn |
| `LLM_MODEL_DEFAULT` | empty | Model ID for everyday tutoring (Anthropic). Never hard-coded |
| `LLM_MODEL_STRONG` | empty | Model ID for complex reasoning and content drafting. Falls back to the default |
| `LLM_EFFORT` | `low` | Anthropic effort level for tutor turns (`low`, `medium` or `high`) |
| `ANTHROPIC_API_KEY` | empty | Only on the server. Leave empty until paid use is approved |
| `OLLAMA_URL` / `OLLAMA_MODEL` | `http://127.0.0.1:11434` / `llama3.2` (set `qwen2.5:7b` in `.env`; recommended) | Local model: `ollama pull qwen2.5:7b` |
| `LLM_TRUSTED_CORRECTIONS` | `false` | `true` only for a model you trust for grammar. Otherwise AI corrections are shown as unverified |
| `AI_DAILY_TOKEN_BUDGET` | `200000` | Per-account AI tokens per rolling 24 h |
| `RATE_LIMIT_PER_MINUTE` / `AUTH_RATE_LIMIT_PER_MINUTE` | `120` / `10` | Per-IP limits |
| `CONTENT_PACKS_DIR` | `content-packs/build` | Where the compiled content packs are served from |

### Enabling Claude later (paid)

1. Create a key at console.anthropic.com, and set a spending limit there.
2. Put it in `.env` as `ANTHROPIC_API_KEY=...`, never in app code or git.
3. Choose models. For example, `LLM_MODEL_DEFAULT=claude-haiku-5-5` (low cost) and `LLM_MODEL_STRONG=claude-sonnet-5-5` or `claude-opus-5-5`.
4. Restart the API. `GET /health` shows the active provider.

## 4. Daily commands

```powershell
.\scripts\dev-server.ps1           # backend: Postgres + Redis + migrations + content + API (hot reload)
.\scripts\dev-server.ps1 -Test     # backend and content tests (uses Postgres for migrations, SQLite for tests)
.\scripts\dev.ps1                  # Android: start emulator if needed, build, install, launch
.\gradlew.bat testDebugUnitTest    # Android unit tests
.\gradlew.bat lintDebug            # Android lint
```

To run the server tests against Postgres instead of SQLite:

```powershell
$env:TEST_DATABASE_URL = "postgresql+psycopg://multilingo:<pw>@127.0.0.1:5432/multilingo_test"
server\.venv\Scripts\python -m pytest server\tests
```

- API docs: <http://127.0.0.1:8000/docs>
- Health: <http://127.0.0.1:8000/health>
- The **emulator** reaches the PC at `http://10.0.2.2:8000`, which is the debug build's default.
- For a **USB phone**, run `adb reverse tcp:8000 tcp:8000`, then build with `.\gradlew.bat installDebug -PapiBaseUrl=http://127.0.0.1:8000`.

Release builds have online features switched off (`API_BASE_URL` is empty) until a production HTTPS URL exists.

## 5. Content

```powershell
server\.venv\Scripts\python tools\content\compile.py          # validate + build packs
server\.venv\Scripts\python tools\content\compile.py --check  # validate only
```

The format is described in [CONTENT_FORMAT.md](CONTENT_FORMAT.md).

Optional IPA cross-check (free dev tool): `winget install eSpeak-NG.eSpeak-NG`, then
`server\.venv\Scripts\python tools\content\check_ipa.py fr`.

Android unit tests read the compiled packs from `content-packs/build`, so compile the content before running `gradlew testDebugUnitTest`.
The Android build copies the packs into the APK automatically (Gradle task `bundleContentPacks`); it fails with a clear message if they haven't been compiled.

Converting an M1 (format 1) course: `server\.venv\Scripts\python tools\content\convert_v1.py es de`. For a rewritten curriculum (French), map the old items by text: `… convert_v1.py --map-only fr`.

## 6. ComfyUI

- Start: `start-comfyui.bat` → <http://127.0.0.1:8188>.
- Data (models, inputs, outputs, user settings) lives in `.tools/comfy-data/`, which is git-ignored.
- Project workflows and manifests live in `tools/comfy/` and are tracked in git.
- Batch run: `server\.venv\Scripts\python tools\comfy\run_batch.py tools\comfy\manifests\smoke_test.yaml`.

See [ASSET_PIPELINE.md](ASSET_PIPELINE.md).

## 7. Deployment (later; nothing is deployed yet)

The backend is a stateless container plus PostgreSQL and Redis:

1. Build: `docker build -t multilingo-api server`. The image runs `alembic upgrade head`, then uvicorn on port 8000.
2. Provide the env vars from §3 through the host's secret store. Use managed PostgreSQL and Redis, or the compose services with volumes and backups.
3. Put it behind a TLS reverse proxy (Caddy, nginx or a cloud load balancer). Set the app's release `API_BASE_URL` to the HTTPS URL.
4. GPU services (speech scoring, faster-whisper, ComfyUI) run as separate services and are reached over HTTP. They are not inside the API container. They can move to a GPU host later without app changes.
5. Before production:
   - replace the debug signing key;
   - set `ENV=production`;
   - rotate `JWT_SECRET`;
   - configure backups and monitoring;
   - publish a privacy policy (GDPR).

`docker compose --profile api up -d` runs the whole stack in containers locally, as a dress rehearsal.

## 8. Troubleshooting

| Symptom | Fix |
|---|---|
| `Docker is not running` | Start Docker Desktop and wait for "Engine running" |
| App shows "Server not reachable" | Start the backend. The emulator must use `10.0.2.2`. For a phone, use `adb reverse` |
| Health shows `ai.available: false` with "model not pulled" | `ollama pull llama3.2` (or the model in `OLLAMA_MODEL`) |
| "Please sign in again" in the app | The refresh token expired or was reused. Sign in again |
| ComfyUI can't find models | Check that `start-comfyui.bat` passes `--base-directory .tools\comfy-data` |

## 9. Testing rules (QA isolation)

Automated UI runs must never touch a person's account, progress or achievements.

- Start every emulator run with `.\scripts\qa-emulator.ps1 -Reset` (clears the app).
- If a sign-in is needed, use a throwaway account from `.\scripts\qa-emulator.ps1 -NewAccount` (`qa-…@qa.example.com`, local dev server only). Remove it afterwards with `-Cleanup`.
- The script refuses to run unless `ENV=development` and an emulator (not a phone) is connected.
- `tools/qa/autoplay.py` plays the open lesson by reading the screen. It is a QA tool and refuses to run without an emulator.
- Screenshots and exported test data go in `qa-evidence/` (git-ignored).
