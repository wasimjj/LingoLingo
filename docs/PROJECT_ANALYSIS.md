# Project analysis

Audit of `d:\MultiLingo` as of 2026-11-25, before the AI-platform work starts.

## 1. What exists

| Area | State |
|---|---|
| Platform | One Android app. Kotlin 2.1, Jetpack Compose (BOM 2024.09, Material 3), AGP 8.10, Gradle 8.13, JDK 17. minSdk 26, target/compile 34. |
| Architecture | Single activity, one `AndroidViewModel`, route-state navigation (`Onboarding`, `Home`, `Lesson`, `Result`), four home tabs. The `domain` package is pure Kotlin. |
| Dependencies | AndroidX core-ktx, activity-compose, Compose UI, Material 3, material-icons-core. Tests use JUnit 4 and org.json. No network, DI, database or image library. |
| Content | 3 courses (Spanish 3 units, French 2, German 2; 3 lessons per unit; about 150 words and 100 sentences in all), stored as JSON under `app/src/main/assets/courses`. Lessons are data-driven: adding a course needs no code change. |
| Learning engine | `ExerciseGenerator` builds 7 exercise types from a lesson's words and sentences. `LessonSession` requeues wrong answers (up to 2 retries). `AnswerChecker` tolerates accents and typos. |
| Gamification | XP (10 per lesson, +5 for perfect), streak with freezes, daily goal, 7-day chart, results screen. |
| Review | Mistakes list (add when missed, clear when answered correctly), mistakes session, and a random "practice learned words" session. |
| Audio | On-device Android TextToSpeech (normal and slow), tone-based sound effects. |
| Persistence | `UserProfile` serialized as one JSON string in SharedPreferences (`profile_v1`). |
| Accessibility | TalkBack labels, live regions, headings, 48dp targets, text scale, high contrast, reduce motion, haptics toggle. |
| Auth / backend | None. The app has no internet permission. |
| Tests | 27 JVM unit tests (grading, streaks, session engine, codec, content validation). All passed on the last run. |
| Tooling | `scripts/dev.ps1` (emulator + install + launch). AVD `MultiLingo_API_34` with WHPX acceleration. |
| ComfyUI | v0.46.0 at `.tools/ComfyUI`. Python 3.13 venv, PyTorch 2.14 + CUDA 13, RTX 3080 Laptop (8 GB VRAM), 64 GB RAM. Models: `flux3-image-klein-int8-convrot` (diffusion), two Qwen text encoders (`qwen3vl_4b_int8`, `qwen3.5_9b_flux3_prompt_upsampler_int8`), `flux2-vae`. No LoRAs or upscalers. Started by `start-comfyui.bat`. |
| Version control | **Not a git repository.** |

## 2. What can be reused

- **Domain engine** (`AnswerChecker`, `StreakCalculator`, `ExerciseGenerator`, `LessonSession`). It is pure Kotlin and tested. It becomes the step engine inside each unit and grows new step types without being rewritten.
- **Content-as-data approach and the validator test.** The format grows (levels, units, grammar, IPA, respellings), and the principle stays.
- **UI components and theme** (`ChunkyButton`, `OptionCard`, `ProgressBar`, `Centered`, the accessibility locals). These become the start of the design system.
- **Onboarding, path, review and progress screens.** They are extended, not replaced.
- **`Speaker` TTS wrapper.** It sits behind a new `TtsProvider` interface as the offline default.

## 3. Gaps against the new brief

| Brief area | Gap |
|---|---|
| 100 levels / 10 stages / CEFR | There is no level or stage layer, only units → lessons. Content is a tiny fraction of what is needed. |
| Vocabulary pages | Words have only `t` and `n`. No IPA, respelling, syllables, stress, gender, plural, category, examples or related words. |
| Pronunciation assessment | No recording, STT or scoring. |
| Scenarios / roleplay | Nothing exists. |
| AI chat / video tutor | No network, no LLM, no avatar. |
| Spaced repetition | Mistakes are a flat list. There is no per-item memory model or schedule. |
| Accounts, sync, family, leaderboards | No backend. |
| Achievements, daily challenges, certificates, placement test | Missing. The "I know some basics" step is the only placement. |
| Grammar library | The per-unit "tip" text is the only grammar content. |
| Admin / CMS | None. Content is edited by hand in JSON. |
| Character art / animation | Vector icons only. No mascot. |

## 4. Technical debt and risks in the current code

1. **Profile stored as one JSON blob.** Fine for today. It will not scale to thousands of SRS items, conversation history and analytics, because every save rewrites the whole document on the main thread. → Move to Room (SQLite), with a one-time migration from `profile_v1`.
2. **One ViewModel for the whole app.** It is already the largest UI file. Each new feature area (scenarios, tutor, studio) needs its own ViewModel and repository.
3. **No dependency injection.** Manual construction is fine at this size. Use a small manual `AppContainer` rather than adding Hilt, which keeps the dependency count down.
4. **Route-state navigation** will strain with 15 screens and deep links. → Adopt `androidx.navigation:navigation-compose`. This is a justified new dependency.
5. **Exercise generation is random per lesson.** There is no difficulty model, so later stages need generator inputs to depend on level (sentence length, distractor similarity, audio speed).
6. **Not under version control.** It must be initialized before any milestone work, because the rules require commits per milestone.
7. **ComfyUI uses the project root as its base directory.** As a result `models/` (many GB), `input/`, `temp/`, `user/`, `comfyui.log` and `comfyui-error.log` sit in the repo root. They must be git-ignored, or the base directory moved to `.tools/comfy-data`.
8. **Pinned to SDK 34.** Play Store policy now requires a newer targetSdk for new apps. Installing platform 35 or 36 and bumping AGP, Kotlin and Compose is part of Milestone 1.
9. **Release signing uses the debug key.** This is documented, but it must change before distribution.

## 5. Performance notes

- Cold start: assets are parsed with org.json on a background coroutine. With about 250 items this is instant. With 100 levels × 3+ languages, parsing everything at start would be too slow. → Load per course and per level, and index in Room.
- Compose: `PathTab` renders every node in a `LazyColumn` with stable keys, which is fine. A 100-level map needs a lazy per-stage layout and image caching for illustrations.
- APK size: currently small. Bundled illustrations and pre-rendered audio for full courses would push it past 150 MB. → Ship stage 1 in the APK and the rest as downloadable content packs.
