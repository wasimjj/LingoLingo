# MultiLingo

An original language-learning platform:
- an **offline-first Android app** (Kotlin, Jetpack Compose);
- an optional **backend** (Python FastAPI, PostgreSQL, Redis) for accounts, sync and AI;
- **content tooling**: YAML courses compiled into packs;
- a **ComfyUI art pipeline**.

It can teach any language from any language. Today it ships:
- **French** for English speakers: 5 levels, 88 lessons, 222 words, 30 real-life conversations;
- the earlier **Spanish** and **German** starter courses.

The design was informed by a static analysis of a commercial language app ([docs/REFERENCE_ANALYSIS.md](docs/REFERENCE_ANALYSIS.md)). No code, art, audio, text or branding was copied.

## Quick start

```powershell
Copy-Item .env.example .env          # set JWT_SECRET and POSTGRES_PASSWORD (docs/SETUP.md §3)
.\scripts\dev-server.ps1 -Setup      # Postgres + Redis (Docker), migrations, content packs, API on :8000
.\scripts\dev.ps1                    # emulator + build + install + launch (second terminal)
```

Lessons, word pages and scripted conversations work with **no server and no internet**. An optional free account adds sync between devices, the AI tutor and AI-voiced characters. The AI runs on a **free local model** (Ollama, `qwen2.5:7b`) unless you configure a paid provider.

Everything else: [docs/SETUP.md](docs/SETUP.md) covers installation, every environment variable, commands and deployment.

## What the app does

| Area | Details |
|---|---|
| Onboarding | Welcome, then the learning language, native language, starting level and daily goal. Every option comes from the content index, so new languages appear without code changes. |
| Home | Streak, daily goal, "continue" (next lesson or level test), daily spaced-repetition review, mistake notebook, a suggested conversation, tutor shortcut, course switcher. |
| Learn | Levels with CEFR bands and progress. The level screen has units, lessons (learn, practice, listening, speaking, review, checkpoint), grammar explanations, vocabulary, conversations and the level test. Passing the test unlocks the next level. |
| Lessons | 8 exercise types: picture choice, translation choice, match pairs, word bank, typing, listening, fill the blank, speaking. Accent and typo tolerance, retries, combo, results with XP and achievements. |
| Words | IPA, a pronunciation guide written for the learner's language, syllables and stress, normal and slow audio (device text-to-speech, labelled as such), gender, plural and feminine forms, register, usage, examples, related words, and your memory state. |
| Practice | 30 conversations in 8 categories, Pre-A1 to B1.1. Scripted mode works offline (free text, hints, scoring). AI-character mode is labelled, and objectives are always judged against reviewed answers. |
| Tutor | Learning, immersion and interview modes. It knows your languages, level, current lesson and frequent mistakes. Corrections are marked "verified" (checked against the course) or "AI suggestion". |
| Me | Streaks, XP, a 7-day chart, CEFR progress, 18 achievements, all four language roles, courses, account and sync, settings. |
| Sync | Per-record sync. Newer changes win, deletions are kept as markers, and XP is never lost or doubled. Data from the M1 app is migrated automatically. |
| Accessibility | TalkBack labels, live regions, 48 dp targets, text size, high contrast, reduce motion, haptics, and a skip option for listening and speaking. |

## Repository layout

```
app/                     Android app (Kotlin, Compose)
  src/main/java/com/multilingo/app/
    data/                packs (format 3), records (SQLite), sync, languages, migration
    domain/              exercises, grading, progression, SRS, achievements, scenarios
    net/                 API client (no HTTP library)
    ui/                  navigation, design system, screens
server/                  FastAPI backend + Alembic migrations + tests
content/                 courses: languages.yaml, fr/ (format 3), es/, de/ (converted)
content-packs/build/     compiled packs (generated, bundled into the APK)
tools/content/           compiler/validator, scenario validator, IPA checker, v1 converter
tools/comfy/             ComfyUI workflows, styles, manifests, batch runner, exporter
docs/                    plan, architecture, setup, content format, game design, AI, assets
```

## Tests

```powershell
.\scripts\dev-server.ps1 -Test        # server (44) + content compiler (10) tests
.\gradlew.bat testDebugUnitTest       # Android unit tests (50), needs compiled content packs
.\gradlew.bat lintDebug
```

## Honest limitations

- The app's own interface text is English. The interface-language setting is stored and will be used once strings are translated.
- Course content is AI-drafted and marked `draft`. It needs review by a native speaker before publishing.
- Audio is device text-to-speech, not recorded native speakers.
- Speaking exercises use the device's speech recognizer; they can be skipped where none is available.
- The local AI model is useful but imperfect. Its corrections are labelled unverified.

See [docs/DEVELOPMENT_ROADMAP.md](docs/DEVELOPMENT_ROADMAP.md) for status and next steps.
