# Physical-phone QA: instructions and results

Phone: the owner's DOOGEE N55 Pro, **QA app only** ("MultiLingo QA", package com.multilingo.app.qa), debug build.
A result is written here only after the test was done on the phone. "Not run" means not done yet.

## QA menu (QA app only)

**Me → QA menu.** Builds made with `-PqaApp` have it, debug and release; the real app does not.

- Filter by type (Learn, Listening, Speaking, Review, Checkpoint, Level test) and by level.
- Tap a lesson or test to open it, even when the course still locks it. Finishing it counts as usual.
- **Mark done**, **Complete unit** and **Complete 1–N** finish lessons without playing them: no XP, no Sparks, no streak day.
  There is no undo, only the full reset in Settings.
- **Reward previews** plays every unlock, the level-up, both leaderboard movements and each haptic with sample data. Nothing is saved.
- **Sample leaderboard** (inside Reward previews) works without a server: made-up learners, buttons to earn XP, let two others pass you, or reset. It keeps its own state in a QA-only file, so leaving and coming back must not replay a movement. Your real progress is not touched.
  To feel the haptics, the phone's own vibration and touch feedback must be on (Android Settings → Sound & vibration).

To try the real leaderboard on a USB phone: start the server on the PC, `adb reverse tcp:8000 tcp:8000`, and install a debug build made
with `-PqaApp -PapiBaseUrl=http://127.0.0.1:8000`. It then appears under Me. Release builds have no server address yet, so they hide it.

## 1. Real microphone (Android on-device recognizer, no scripts)

Prepared: scripted speech removed (files/qa_speech absent), debug logs for ready / voice / quiet / partial / final / error
with times, phone log recorded to the PC from 2026-12-07.

1. Open MultiLingo QA. On Home, scroll to Level 2 → Unit 2 "About me" → **Introduce yourself** (completed; a replay
   earns no XP). Tap it, then Start.
2. **Test A**, first sentence "J'ai vingt ans.": tap **Tap and speak**, wait for the small buzz, say the sentence once,
   naturally, in one breath. Wait for the result. Note what the slots did while you spoke.
3. Continue to the next speaking question, "J'habite à Lyon.".
4. **Test B**: tap **Tap and speak**, wait for the buzz, say it with a clear pause (about one second) between words:
   "J'habite … à … Lyon". Note what happened at each pause.
5. Optional: "Votre numéro de téléphone, s'il vous plaît ?" with pauses, for a long sentence.
6. Tell Claude when you are done; Claude reads the recorded log.

Run by the owner on 2026-12-07 23:23–23:24, Level 1 "Introduce yourself" (not the Level 2 lesson named above), real
microphone, on-device recognizer. Times are from the moment listening started (log: Speech tag).

| # | Sentence | What was said | Voice | Partials (time: text) | Listening ended | Final |
|---|---|---|---|---|---|---|
| 1 | Je m'appelle Léa. | one breath | 2.5–3.8 s | 3.60 je · 3.60 je m'appelle · 4.24 je m'appelle lé · 4.27 je m'appelle Léa | 4.25 s | 4.27 s, right |
| 2 | Enchanté, je m'appelle Paul. | with short pauses | 1.5–5.3 s, quiet gaps of about 0.6 s | 2.78 en · 3.44 enchanté · 4.08 enchanté je m'appelle · 4.72 … Paul | 5.33 s | 5.34 s, right |
| 3 | Je m'appelle Léa, et toi ? | pause at the comma | 2.1–3.1 s, then silence | 3.40 je m'appelle · 4.03 je m'appelle Léa | **4.04 s, at the pause** | "je m'appelle Léa": et toi missing |
| 4 | same sentence, 3 s later | retry: only the missing words | 1.5–2.8 s | 2.14 et · 2.17 et toi | no "end" event | 4.26 s: "et toi", completing the sentence |

| Question | Answer from the log |
|---|---|
| Partial results while speaking, or only a final one? | **Partials, while speaking.** The first comes 0.6–1.1 s after the voice starts, then new ones every 0.4–0.7 s; the final follows within 30 ms of the end of speech. |
| Words appear one by one? | **In small groups**: "je" and "je m'appelle" 1 ms apart, then the next word about 0.6 s later. A word may first come half-written ("lé", "en", "enchant") and is corrected 20–600 ms later. |
| Heard words stay filled, missing ones stay empty? | Shown by test 3 → 4: the retry contained only "et toi" and completed the sentence, so the earlier words stayed filled. The screen itself was not recorded. |
| Does a pause end listening? | A pause of about 0.6 s did not (test 2). About 0.9 s of silence did (test 3): the recognizer treated the sentence as finished at the comma. |
| Difference between one breath and pauses | One breath: all words in 0.7 s of partials, result 0.5 s after speaking. Short pauses: words arrive pause by pause. A long pause cuts the try short; the retry then asks only for the rest. |

### Pause test after the change (1.5 s silence setting, automatic resume, no provisional wrong marks)

Scripted check by Claude, 2026-12-07 23:32, through adb: "je m'appelle", then a stop, then "léa". Listening resumed on its
own, the words were kept, and the result was "Great job!" on the first try.

Owner, real microphone, 2026-12-08 15:54, "Je m'appelle Léa, et toi ?" with a pause at the comma:

| Time from listening start | Event |
|---|---|
| 1.47 s | speech began |
| 2.77 s | the recognizer marked "speech ended", then speech began again at once |
| 3.40 s | quiet (sound-level samples come only about every 0.6 s) |
| 3.42–4.66 s | partials: je · je m'appelle · je m'appelle lé · je m'appelle Léa · … Léa et · … Léa et toi |
| 5.33 s | speech ended |
| 5.79 s | final: "je m'appelle Léa et toi" (one listen, no automatic resume needed) |

Before the change, the same sentence was cut at the comma (test 3 above). This time the recognizer kept listening across the
pause and returned the whole sentence in one result. The log cannot show the exact length of the pause, because the
sound-level samples are too far apart. The automatic resume was **not** triggered by a real voice, so only the scripted
check above covers it.

Same session, "Comment vous appelez-vous ?": the first listen ended with error 7 ("no match") 0.26 s after speech began.
The app showed its "didn't catch that" message, and this did not count as a try. The next listen heard the whole
sentence.

## 2. Crossword

Crosswords come in checkpoint and review lessons. Replay a finished one: Home → Level 2 → Unit 1 → **Checkpoint**
(completed), Start, answer until "Fill in the crossword" (part 1).

| # | Step | Expected | Result |
|---|---|---|---|
| 2.1 | Tap a clue | its cells turn blue, the cursor is on its first cell, the keyboard opens, the clue shows above the grid | Pass 2026-12-08 (Claude via adb, part 3 crossword DOUZE/NOM/ONZE): cells blue, keyboard opened, "the name · le ___" above the grid |
| 2.2 | Type the word in lower case, with or without accents | capitals appear cell by cell; accents are dropped | Pass for lower case: "nom" shows as N O M. Accents not tested (adb cannot type é) |
| 2.3 | Type one wrong letter on purpose, then backspace | the wrong letter is removed; the cursor steps back | Pass: N X _ → backspace → N _ _ |
| 2.4 | Tap a cell where two words cross, twice | first tap picks one word, second the other | Pass: taps on the shared O switch between 1 down and 2 across |
| 2.5 | Hide the keyboard, tap **Show a letter of word N** | one right letter appears (greyed); typing skips it; the button disappears after half the word | Pass: hint button sits below the clues (scroll); DOUZE got D then U (muted colour), then the button went away |
| 2.6 | Leave one word wrong, fill all cells, Check | Check is enabled only when every cell is filled; "Not quite", the wrong word listed as the correct answer; its cells show the right letters in the warm colour, right words green | Pass: "OMZE" → Not quite, correct answer onze with a listen button; ONZE row warm, wrong N darker, DOUZE and NOM green |
| 2.7 | After checking, tap a clue | the word is said (with its article) | Pass: clue taps played voices/fr clips "douze" and "le nom" (log + fr.json) |
| 2.8 | Complete a crossword with no mistakes | "Nice!" or similar, all green | Done 2026-12-07 by Claude through adb on this phone: DIX / DEUX / UN typed via keyboard, Check, all green, "Nice!" |
| 2.9 | Finish the lesson | the checkpoint score counts the crossword as one question; a wrong word comes back in mistake practice as a single question | Pass: result said "1 mistake"; mistake practice was one question (onze). Found: Time showed 357:16, wall-clock time of parts left open. Fixed: the lesson time now counts active time only (gaps over 1 min capped); parts saved before the fix keep their old time |

## 3. TalkBack

Turn TalkBack on: Settings → Accessibility → TalkBack (or hold both volume keys if the shortcut is set). Swipe right to move,
double-tap to activate. Screens: Home, Level, lesson intro, a choice question, speaking, crossword, result and the level
sequence (debug preview: `adb shell am start -n com.multilingo.app.qa/com.multilingo.app.debug.ResultPreviewActivity --es page level`),
Learn → Sounds to know.

| # | Check | Expected | Result |
|---|---|---|---|
| 3.1 | Focus order on each screen | top to bottom: title, content, then the main button; no focus on decoration (confetti, Kami) | Not run |
| 3.2 | Home journey rows | each lesson read as "<title>, completed / available / locked"; level headers read as headings | Not run |
| 3.3 | Progress bars (level segments, lesson parts) | read as a percent or "Part X of N" | Not run |
| 3.4 | Buttons | every button and icon button has a name (speaker: "Hear: …"; Sounds: "Hear … at normal speed") | Not run |
| 3.5 | Answer feedback | "Correct" / "Not quite" / "You said it on try N" announced without moving focus | Not run |
| 3.6 | Speaking slots | the word slots read as one item; "Listening" announced when the mic opens | Not run |
| 3.7 | Crossword | clue rows read "1 across, two: D E _ _"; typing announces the word so far; the grid itself is skipped | Not run |
| 3.8 | Result and level sequence | XP and Sparks read once with the final number, not while counting up; Skip and Continue reachable | Not run |
| 3.9 | Next part countdown | does not start by itself when TalkBack is on | Not run |

2026-12-08, owner with TalkBack on: French words were read with the English voice. Fixed: learning-language text (TapWords prompts and sentences, French answer choices) now carries a French locale span, so TalkBack can switch voice. Not verified by ear. Still English: speaker buttons ("Hear: …"), word tiles ("Add …") and crossword clues, whose labels mix English and French. The rest of §3 is not run: it needs someone used to TalkBack.

Static check by Claude (code reading, not a TalkBack test): the crossword clue rows were read as "1 right arrow two";
fixed on 2026-12-07 to "1 across, two: …". Install that build before running 3.7.

## 4. Level test retake (2026-12-08, Claude via adb)

Level 1 test, retake (already passed): 21 questions, 95%, time 8:22.

| Check | Result |
|---|---|
| Listening, choice, fill-the-blank, word tiles, typing and crossword questions all grade correctly | Pass |
| A wrong answer comes back once at the end, with "You had this one before" | Pass |
| Time shows active time (8:22 for about 8 minutes), not hours | Pass (the lesson time fix works on the phone) |
| Retake awards nothing again and shows no level-completion sequence | Pass (sequence is first pass only, AppViewModel `firstPass`) |
| Level-completion sequence after a first pass | Not run: needs the Level 2 test, after 6 more Level 2 lessons |

Findings (fixed 2026-12-08, regression tests added):
- "Moi, c'est Karim." accepted "I'm Karim." but not "I am Karim.". The grader now treats English contractions and their
  full forms as the same answer (AnswerChecker.canonical; AnswerCheckerTest). "I'd" and a possessive "'s" are not expanded.
- Crossword: typing over a clue overwrote a letter the crossing word had filled. Crossing letters are now locked for the
  other word: typing the same letter passes through it, any other letter goes to the next open cell (CrosswordInputTest).

## 5. Level 2 test, first pass (2026-12-08, Claude via adb, isolated test data)

Data protection: the QA app's data (databases, files, shared_prefs) was backed up to the PC first; a debug-only hook
(QaProbe `qa_complete_level`, `.qa` package only) marked Level 2's lessons done without XP or Sparks; after the run the
backup was restored and checked (database checksum identical, Level 2 back to 66 %, 1960 XP). The QA app is not signed in,
so nothing synced. The real app (com.multilingo.app) was not touched.

Test: 21 questions, all right (100 %). The first attempt was restarted to install the crossword fix (see below); nothing was
saved from it.

| Screen | What it shows | Result |
|---|---|---|
| 1 Level complete | Kami, "Level 2 is complete", "Numbers and dates", "Level test score: 100%", a 4-segment unit bar all filled, "Level 3 · Family and friends is open now.", Continue and Skip | Pass |
| 2 XP earned | "+300 XP", tag "3× boost · 100 XP before the boost", "Total: 2260 XP" (1960 + 300); TalkBack label "+300 XP. Total: 2260 XP" (final number once) | Pass; the boost tag nearly touches the Total line |
| 3 Sparks earned | "+50 Sparks", "You have 509 Sparks" | Pass (level test pays 50 once) |
| 4 Your course | waving Kami, "Your course", "39% of the course done" (35 of 88 lessons), a 5-level bar with 2 filled, "Level 3 · Family and friends is open now.", Continue only | Pass |
| After | Home with Level 2 "Completed" | Pass |

Screenshots: scratchpad `l2/1.png` to `l2/5-after.png` (not in the repository).

Found during the run, fixed: in the first build of the crossword fix, typing a whole word across a locked crossing letter
shifted the letters (LUNDI down, typing "jeudi" across gave JEUUD). Fixed as described in §4; covered by
CrosswordInputTest.typingTheWholeWordPassesThroughTheCrossingLetter. Not yet seen on the phone: no crossword came up in the
second run.

## 6. Account deletion (2026-12-22, Claude via adb, QA app, local server)

QA debug app on the N55 Pro, built with `-PqaApp -PapiBaseUrl=http://127.0.0.1:8000`, with `adb reverse tcp:8000 tcp:8000` to
a local server that has the three free AI services.

| Step | Result |
|---|---|
| Me → Profile and languages → Create account (new test email) | Signed in; the server accepts that login |
| Delete account | The confirmation names what is deleted and says progress on the phone stays |
| Delete for good | "Account deleted. Your progress stays on this device."; Create account shows again |
| Log in to the server with the deleted account | Refused |

Not tested on the phone: deletion without network. A unit test covers it: the app stays signed in and nothing changes.
