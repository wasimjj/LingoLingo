# MultiLingo

An original, offline language-learning app for Android, built with Kotlin and Jetpack Compose.
It teaches Spanish, French and German to English speakers in short lessons, with a learning path,
seven kinds of exercises, streaks, daily goals, mistake review and accessibility options.

The design was informed by a static structural analysis of a commercial language app. See
[docs/REFERENCE_ANALYSIS.md](docs/REFERENCE_ANALYSIS.md). No code, art, audio, text or branding was
copied. The name, logo, colors, course content and implementation are all original.

## Requirements

- JDK 17
- Android SDK with platform `android-34`. The build uses build-tools 35, which AGP installs if missing.
  Point Gradle at the SDK with the `ANDROID_HOME` environment variable, or with a `local.properties`
  file containing `sdk.dir=C\:/path/to/Android/Sdk`.
- A device or emulator running Android 8.0 (API 26) or later.

## Build, test and run

PowerShell or cmd on Windows:

```powershell
.\gradlew.bat assembleDebug          # app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat testDebugUnitTest      # JVM unit tests
.\gradlew.bat lintDebug              # Android Lint
.\gradlew.bat installDebug           # install on the connected device or emulator
adb shell am start -n com.multilingo.app/.MainActivity
```

macOS, Linux or Git Bash: use `./gradlew` with the same tasks.

### Emulator dev loop (Windows)

An Android 14 (API 34) emulator `MultiLingo_API_34` (Pixel 6, x86_64, host keyboard on) is set up and
uses Windows Hypervisor Platform for acceleration. One command starts it if needed, then builds,
installs and launches the app:

```powershell
.\scripts\dev.ps1            # build + install + launch
.\scripts\dev.ps1 -Fresh     # also clear app data to see onboarding again
.\scripts\dev.ps1 -Logcat    # then stream the app's log
```

To start the emulator manually: `& "$env:LOCALAPPDATA\Android\Sdk\emulator\emulator.exe" -avd MultiLingo_API_34`.
Android Studio also lists it in Device Manager.

`.\gradlew.bat assembleRelease` builds a minified release APK. It is signed with the debug key so it
can be installed locally. Replace the `signingConfig` in `app/build.gradle.kts` before publishing.

## Features

| Area | What it does |
|---|---|
| Onboarding | Welcome, then pick a course, starting level ("I'm new", or skip to unit 2), daily goal and comfort settings, then start the first lesson or explore. |
| Learn (path) | Units with headers and a tips page each. Lessons unlock in order and show as locked, available or completed. Completed lessons can be replayed. The path scrolls to your next lesson. A daily-goal card has a "Continue" shortcut. |
| Lessons | About 12–16 generated exercises. A wrong answer brings the exercise back at the end of the lesson, up to 2 more times. Progress bar, combo counter, quit confirmation. |
| Exercise types | Picture select, select translation (both directions), match pairs, word bank (build the target-language or English sentence), type the translation, listen and tap (with a slow-playback button), fill the blank. |
| Grading | Ignores case, punctuation and spacing. Accepts listed alternative answers. A missing accent or a small typo counts as correct, with a note. |
| Results | XP, accuracy, time, best combo, streak extended or saved by a freeze, daily goal reached, course completed. |
| Review | Mistakes collect automatically and can be practiced. Answering an item correctly in any session clears it, and you can remove items by hand. "Practice learned words" mixes items from completed lessons. Empty states explain what to do next. |
| Progress | Current and longest streak, freezes, total XP, a ring for today's goal, a 7-day XP chart, and per-course progress with word counts. |
| Profile and settings | Name, daily goal, sound effects, haptics, listening exercises, auto-play audio, speech rate, theme (system, light or dark), text size, high contrast, reduce motion, voice-data install shortcut, and reset progress (with confirmation). |
| Offline | All lessons ship in `app/src/main/assets/courses`. The app requests no internet permission. |
| States | Loading screen. An error screen with retry if no course can be parsed. A warning banner if only some courses fail. Clear messages when no speech voice is available. |
| Accessibility | TalkBack labels on icon buttons, path nodes, stats and charts. Spoken feedback through live regions. Headings. Touch targets of at least 48dp. Text size multiplies the system font scale. Layouts are scrollable and width-limited, so they work in landscape and on tablets. |

## Project layout

```
app/src/main/
  assets/courses/       index.json + one JSON file per course (content)
  java/com/multilingo/app/
    data/               models, course parser, progress model + JSON codec, repositories
    domain/             answer checking, streak rules, exercise generator, lesson session engine
    audio/              text-to-speech wrapper, tone-based sound effects
    ui/                 AppViewModel, root navigation, theme, components, screens
      onboarding/ home/ lesson/
app/src/test/           JVM unit tests (grading, streaks, session engine, codec, content validation)
docs/                   reference analysis
```

The app has a single activity, Compose UI and one `AndroidViewModel`. Navigation is a small route
state (`Onboarding`, `Home`, `Lesson` or `Result`) plus bottom-bar tabs. The ViewModel survives rotation.
The `domain` package is plain Kotlin and covered by unit tests. Dependencies are AndroidX core,
activity-compose, Compose UI, Material 3 and Material icons core, plus JUnit and org.json for tests.

## Adding content

Add a course file to `assets/courses/` and list it in `index.json`. The format is:

```json
{ "id": "it", "title": "Italian", "nativeTitle": "Italiano", "locale": "it-IT", "flag": "🇮🇹",
  "units": [ { "id": "it-u1", "title": "…", "description": "…", "tip": "…",
    "lessons": [ { "id": "it-u1-l1", "title": "…",
      "words": [ { "t": "ciao", "n": "hello", "e": "👋", "nAlt": ["hi"] } ],
      "sentences": [ { "t": "Ciao, Marco", "n": "Hello, Marco", "nAlt": ["Hi, Marco"], "tAlt": [] } ] } ] } ] }
```

`t` is the target language, `n` is English, `e` is an optional emoji for picture cards, and `nAlt`/`tAlt`
are accepted alternatives. Lesson IDs must be unique and each lesson needs at least 2 words.
`CourseContentTest` validates every bundled course and checks that each generated exercise accepts
its own correct answer. Run it after editing content.

## Rules MultiLingo defines (not taken from the reference)

- **XP**: 10 per lesson, plus 5 for 100% first-try accuracy. 5 per review or practice session.
- **Streak**: grows by one per day with at least one finished session. Each missed day uses a
  streak freeze if one is available, otherwise the streak restarts. You earn a freeze every 7 streak
  days and can hold at most 2.
- **Unlocking**: lessons unlock in order. "I know some basics" opens unit 2 and keeps unit 1 open.
- **Mistakes**: items missed in a session are added (with a miss count). Items answered correctly
  on the first try are removed.

## Assumptions and limitations

- Audio uses the device's text-to-speech. If no voice is installed for a language, listening
  exercises are left out of new lessons and can be skipped in the current one. Settings links to the
  system's voice-data installer.
- Speaking, handwriting, stories, leagues, friends, accounts, cloud sync, ads and subscriptions are
  not implemented. The reference has them, but they need servers or speech grading, or they fall
  outside this app's goals.
- Reminder notifications are not implemented, because they would need a scheduling dependency.
- Leaving a lesson discards that lesson's progress, as the quit dialog says. If Android kills the
  process during a lesson, the app reopens on Home.
- Course content is a small, original starter set: 3 units in Spanish, 2 each in French and German.
- Versions are pinned to what builds on SDK 34 (AGP 8.10, Kotlin 2.1, Compose BOM 2024.09). Lint
  notes newer versions are available. Upgrading needs SDK platform 35 or later.
