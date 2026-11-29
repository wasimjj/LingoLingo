# M4.0 — "App isn't responding": cause, fixes, evidence

## Two separate problems

Android's own records on the development emulator held 7 ANRs of this app. They fall into two groups.

**A. The app froze its own main thread** (28 Nov 21:56). The emulator was idle (10 % CPU, no memory pressure). The main thread was in
`LevelScreen tap → AppViewModel.startLesson → ExerciseGenerator.selectTranslation → AnswerChecker.normalize`.

**B. The emulator's graphics stopped answering** (the six ANRs of 27 Nov; four in the debug animation gallery, two at the app's start). The main
thread was waiting in `HardwareRenderer.setStopped` or idle; the render thread was blocked in `qemu_pipe_read`. The graphics composer
and allocator took 60–80 % CPU, all in the kernel. SystemUI, the launcher and system_server hung in the same minutes.

## Causes found in the app

| Cause | Measured on the old build | Fix |
|---|---|---|
| Every question normalised all course words again, on the tap | 2.4 s per lesson start | Texts prepared once per course; sessions built on a background thread; repeated taps ignored |
| Screens queried SQLite and parsed every XP record while drawing | 4.7 s Home, 5.6 s Practice | `CachedRecordStore` (reads from memory, ordered background writes); one `ProgressSnapshot` per change, off the main thread |
| Finishing a session wrote everything on the main thread, row by row | — | One background transaction; the result appears only once it is on disk |
| Text-to-speech and tone calls on the main thread | 0.8 s | Their own background threads |
| Long screens drew all items | 2.6–3.2 s level screen | `LazyScreen` for path, level and practice |
| Animated characters recomposed at every frame | 111 % CPU, about a dozen figures | Redraw only, at most 30 per second: 56 % |

Unchanged: stored format, ids, exercises, grading, XP rules, SRS, sync protocol. No migration.

## Proof

- **ANR reproduced, then gone** (`tools/qa/reproduce_anr.py --busy`: 8 quick taps on a lesson while the device is busy). Old build: 3 ANRs in
  3 attempts, freezes 8.3–8.6 s. New build: 0 in 3, longest 0.6 s. Without load: 2.4–2.5 s before, 0 after.
- **Same sequence, old and new** (`tools/qa/stability.py`, heavy user: 1,500 XP events, 394 scheduled items; sync and AI answering after 8 s):

| | Old, 1 round | New, 3 rounds |
|---|---|---|
| Freezes over 1 s | 10 | 0 |
| Freezes over 200 ms | 39 | 7, nearly all in cold starts |
| Longest | 2,605 ms | 479 ms |
| Main-thread disk operations | 351 | 34, settings files at start |
| Slowest 1 % of frames | 300 ms | 81 ms |
| Memory | 99 → 105 MB | 86 → 93 → 93 → 97 MB |
| ANR / crash | 0 / 0 | 0 / 0 |

- **Saved exactly once** (`tools/qa/completion.py`): a whole review played, the app killed when the result appeared. 1 XP event, no lost row,
  restart changes nothing.
- **Same exercises**: `GeneratorGoldenTest` fingerprints were recorded from the code before the change.
- **Same records**: `CachedRecordStoreTest` compares 3,000 random operations with the plain in-memory store.

## Problem B

Not caused by the app's data or screens. Under software rendering (`-gpu swiftshader_indirect`) a frame of the animation screen took 300–450 ms,
against 18 ms typical on the GPU, and Google Play services had an ANR while the emulator booted. Which renderer ran on 27 Nov was not
recorded, so the link to those six ANRs is well supported but not proven. What the app can do (fewer redraws, less main-thread work) is done.
Use GPU rendering for daily work; avoid software rendering and repeated screenshots of animated screens.

## Running the checks

Start the emulator with `-read-only -no-snapshot-save`; the scripts refuse anything else. They only touch `com.multilingo.app.qa`, and every
input is sent only while that app has focus.

    gradlew assembleDebug -PqaApp -PapiBaseUrl=http://10.0.2.2:8799
    python tools/qa/reproduce_anr.py <apk> [--busy]
    python tools/qa/stability.py <apk> <label> --rounds 3
    python tools/qa/completion.py <apk>

Debug builds log freezes over 200 ms (logcat tag `QaStall`) and main-thread disk or network use (StrictMode).

## Blank page after a session (phone, 2026-11-29)

Leaving a session went back twice: once on the tap, once from the fading session screen, which removed Home. The tab bar stayed over an empty
page. `stability.py` missed it because it taps a tab next, which repairs the page. Now leaving is idempotent and the last screen cannot be
popped. `finish_flow.py`: old build blank in 3 of 3, new build 0 blank (quit ×3, triple Back, full review, full lesson).

The freeze detector now runs in the QA app only; it caused most of the 8.5 % idle CPU measured on the phone.

## Known limits

- Debug cold start still blocks for 0.4 s while Compose draws its first screen.
- The release build was built and checked, but not driven through this sequence.
- A physical phone was not tested.
