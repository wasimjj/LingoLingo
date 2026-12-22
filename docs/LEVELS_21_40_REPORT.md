# French Levels 21–40 · report for owner review

Status: **drafted, checked and committed** on `m5-crossword-sounds-qa` (last commit 54d33ad). You asked me to build up to B2 without stopping, so I committed as I went. Everything is an AI draft (`draft_ai`). Nothing has been reviewed by a native speaker.

**Update 2026-12-18:** you approved every learning goal of Levels 21–40 (merged in #2) and answered the six questions below. Release builds now stop after Level 20; Levels 21–40 stay in debug and QA builds. The full content for the native reviewer is in [LEVELS_21_40_REVIEW.md](LEVELS_21_40_REVIEW.md).

The course now runs **Pre-A1 → B2** in 40 levels and 4 stages:

| Stage | Title | Levels | CEFR |
|---|---|---|---|
| 1–2 | (unchanged) | 1–20 | Pre-A1 → B1.1 |
| 3 | Intermediate | 21–30 | B1.2 |
| 4 | Upper Intermediate | 31–40 | B2.1 (31–36), B2.2 (37–40) |

Each level follows the Level 1–20 pattern: 4 units. Each unit has 2 learn lessons, then a third lesson (listening, speaking, review, speaking), then a checkpoint. A level test with an 80% pass mark ends each level.

| Level | Title | CEFR | Words | Sentences | Extra glossed forms | Grammar (one page per unit) |
|---|---|---|---|---|---|---|
| 21 | Telling a story | B1.2 | 24 | 23 | 21 | passé composé vs imparfait · en train de / venir de · story order · reacting |
| 22 | People and feelings | B1.2 | 24 | 22 | 15 | reflexive verbs in the past · feelings · ne… rien / personne / plus · sharing news |
| 23 | Life at home | B1.2 | 24 | 24 | 15 | le / la / les · lui / leur · commands with pronouns · house rules |
| 24 | Choosing and buying | B1.2 | 25 | 25 | 22 | ce qui / ce que · lequel / celui-là · le mien · complaining politely |
| 25 | In the news | B1.2 | 26 | 25 | 23 | plus-que-parfait · indirect questions · selon / il paraît que · checking facts |
| 26 | Our planet | B1.2 | 27 | 24 | 24 | il faut que + subjunctive · irregular subjunctives · pour que · ce serait bien que |
| 27 | Work and careers | B1.2 | 25 | 28 | 24 | subjunctive with wishes and feelings · formal email · interview |
| 28 | Learning | B1.2 | 24 | 24 | 24 | gerund · avant de / après avoir · se mettre à · plus… plus |
| 29 | Places I love | B1.2 | 24 | 24 | 12 | où · dont · superlatives · il vaut mieux |
| 30 | Celebrations | B1.2 | 24 | 22 | 15 | cause · result · afin de / que · tout / tous |
| 31 | Society | B2.1 | 24 | 22 | 14 | doubt + subjunctive · bien que / même si · pros and cons · getting involved |
| 32 | What if… | B2.1 | 24 | 24 | 26 | si + imparfait · au cas où / à condition de · et si on… · si seulement |
| 33 | Regrets | B2.1 | 24 | 24 | 29 | conditionnel passé · si + plus-que-parfait · apologising · looking back |
| 34 | He said that… | B2.1 | 24 | 24 | 29 | reported speech, present and past · reported questions · passing on messages |
| 35 | How it's made | B2.1 | 24 | 24 | 21 | passive · passive in news · se faire + infinitive · explaining a process |
| 36 | Tomorrow's world | B2.1 | 23 | 22 | 23 | futur antérieur · probability · c'est… qui · de plus en plus |
| 37 | Business | B2.2 | 24 | 23 | 20 | malgré / pourtant · alors que / quand même · negotiating · figures |
| 38 | Arts and culture | B2.2 | 24 | 22 | 19 | avec lequel · auquel / duquel · ce à quoi · shades of opinion |
| 39 | Formal and informal | B2.2 | 24 | 24 | 16 | formal linking words · turning verbs into nouns · registers · formal requests |
| 40 | Making your case | B2.2 | 24 | 24 | 16 | indicative vs subjunctive by certainty · persuading · building an argument · looking back |

"Extra glossed forms" are conjugated or plural forms used in sentences (for example *convainc* and *prenons*). Each one gets a tappable meaning, so no untaught word reaches the learner.

## Checks

| Check | Result |
|---|---|
| Compiler | 20 packs, 0 errors, 239 warnings (the same 239 as before Level 21) |
| Content tests | 42 of 42 pass. The coverage test now expects B1 for Levels 21–30 and B2 for 31–40 |
| Android unit tests | 266 of 266 pass (forced rerun, all 4 stages) |
| Word meanings | 0 words and 0 answer tiles without a meaning (WordLookupTest, and the new quick script `tools/content/lookup_check.py`) |
| Audio | 1,572 new clips for Levels 21–40 (a147d11), recorded locally for free. 4,655 clips in the app. About 49 short texts (mostly one-syllable tiles) keep failing the automatic check and use the phone's own voice. Human-checked: 0 |
| Phone (QA app) | 2026-12-17: Level 21 lesson 1 and Level 40 lesson 1, 3 problems fixed (353b3a5). 2026-12-19: Levels 20–40, 63 lessons (listening, speaking, review, checkpoints, every level test). No crash, no app error. See below |
| Native review | Not done (needs a native French speaker) |

## New tools

- `tools/content/levelgen.py`: write one short spec per level (`content/fr/drafts/levels/lNN.yaml`) and it generates every course file. It refuses a word that no sentence teaches, and it refuses ids that clash with earlier levels. This is how 20 levels were built in one day. Use it for edits too: change the spec and run it again.
- `tools/content/lookup_check.py`: the WordLookupTest check in about 2 seconds instead of about 9 minutes.

## Not done yet (my next steps unless you say otherwise)

1. A quick listen check of the new clips.
2. ~~More of Levels 21–40 on the phone~~ Done 2026-12-19, see "Phone pass Levels 20–40".
3. Kami News episodes and conversations for Levels 21–40. These levels have none yet.

## Phone check (2026-12-17, QA app on the Doogee N55 Pro)

QA data was backed up first and restored afterwards (database checksum identical). The real app was not touched.

| Check | Result |
|---|---|
| Home after Levels 1–20 | Opens on "Level 21 · Telling a story", with unit and lesson titles |
| Level 21, lesson 1 (B1.2) | 13 of 13 steps: word choice, tile sentences, typed translation, listening, fill in the blank, pairs. Recorded clips play (not the phone voice) |
| Level 40, lesson 1 (B2.2) | 12 steps, two wrong on purpose. Subjunctive sentence built from tiles; retry of a missed question works |
| Lesson end screen | As you asked: XP, streak dots, accuracy, Continue. With mistakes, only a "See 2 mistakes" link; no practice button |
| Typed answers | **Fixed:** "It is obvious that the situation has changed" was marked wrong because the answer leaves out "that". A "that" after another word is now optional. A "that" at the start ("That proves…") is still required |
| Grammar tables | **Fixed:** tables were wrapped monospace text and hard to read. They now show as columns with a bold header |
| Speed (release build) | **Fixed:** with 640 lessons, Home spent about 1 s working out lesson states (debug build). Now Home ↔ Learn: median frame 10 ms, 99th percentile 29 ms, the same as with 20 levels. App start 0.3 s |
| Long sentences | 9-word sentences fit, but the spare tiles below need a scroll ("Show more"). Usable; worth a closer look if B2 sentences feel crowded |

## Phone pass Levels 20–40 (2026-12-19, QA app on the Doogee N55 Pro)

A script played the lessons on the phone and answered from the course files; speaking used the debug build's typed-in speech. QA data was backed up first and restored afterwards (database checksum identical); the QA release build is reinstalled. The real app was not touched.

Per level: one listening, speaking or review lesson (rotating), one checkpoint (rotating unit) and the level test. 63 lessons, every one reached "Lesson complete!".

| Level | 3rd lesson | Checkpoint | Level test |
|---|---|---|---|
| 20 | Listening 100% | Unit 3 100% | 100% |
| 21 | Speaking 100% | Unit 4 100% | 95%* |
| 22 | Review 100% | Unit 1 100% | 100% |
| 23 | Speaking 100% | Unit 2 100% | 95%* |
| 24 | Listening 100% | Unit 3 100% | 100% |
| 25 | Speaking 100% | Unit 4 100% | 100% |
| 26 | Review 100% | Unit 1 100% | 100% |
| 27 | Speaking 100% | Unit 2 100% (2 parts) | 100% |
| 28 | Listening 100% | Unit 3 100% | 100% |
| 29 | Speaking 87%* | Unit 4 100% | 100% |
| 30 | Review 100% | Unit 1 100% | 100% |
| 31 | Speaking 75%* | Unit 2 100% | 100% |
| 32 | Listening 86%* | Unit 3 100% | 95%* |
| 33 | Speaking 100% | Unit 4 94%* | 100% |
| 34 | Review 100% | Unit 1 100% | 100% |
| 35 | Speaking 100% | Unit 2 100% (2 parts) | 100% |
| 36 | Listening 100% | Unit 3 100% | 100% |
| 37 | Speaking 100% | Unit 4 100% | 100% |
| 38 | Review 100% | Unit 1 100% | 100% |
| 39 | Speaking 100% | Unit 2 100% | 100% |
| 40 | Listening 100% | Unit 3 100% | 100% |

\* Every mistake was the script's, not the app's: it skipped the second copy of a repeated word ("Tu … tu", "le … le", "on … on"), or in the L33 crossword it typed COURS for "the lesson" where LEÇON was meant. Sessions rerun after the script was fixed all scored 100%. No answer was marked wrong that should have been right.

Also checked:
- Two-part checkpoints (L27, L35): Part 1 is saved, Part 2 resumes after leaving, XP comes at the end ("2 of 2 parts done").
- Level 40 test ends the course: "Keep your memory fresh with daily reviews and scenarios".
- Phone voice instead of a recording: only "eu" (L21 test) and "ans" (L27), both already on the list of ~49 short texts.
- Logcat: no crash, no ANR in any lesson.

Findings for you:
1. **Long sentences hide needed tiles.** In about 18 B1/B2 tile sentences (mostly "Tap what you hear"), a word the answer needs sits behind "Show more", sometimes the first word ("Je", "On"). Example: "Les ventes sont en hausse de dix pour cent." hides "dix pour". A learner has to know to open "Show more". Suggestion: never hide answer tiles, only spare ones.
2. **Crossword clue with two answers.** "the lesson" fits both COURS and LEÇON (5 letters each). The crossing letters decide, so it is solvable, but a different clue would be clearer.
3. QA menu only: the last row (Unit 4 checkpoint) sits on the bottom edge of the screen with no padding.

## Fixes and new stories (2026-12-20)

- Findings 1 and 2 above are fixed (4d610d6): no answer tile is hidden any more, and a crossword clue with two possible answers shows the letter that tells them apart.
- Four new conversations, with voices: "A long story about an arm" (Level 21, Tina), "My back hurts" (Level 22, David), "Ten minutes before closing" (Level 24, Sarah), "Everyone brings a dish" (Level 30, James). Cast approved by the owner. Texts are AI drafts and still need the native review. Each was played to the end on the QA app, with the recorded voice on all 20 lines.
- 116 words recorded again because the automatic sound check doubted them. A machine made and checked them; nobody has listened to them yet.
- Still spoken by the phone's own voice (no recording passed): bu, œufs, eu. On 2026-12-20, "y", "queue" and "août" passed after the engine was given another spelling of the same sound ("I", "Keu", "Oute"; the app still shows the word). "ans" and "ont" play David's "an" and James's "on", which sound the same. 30 more words got better takes.
- The sound check had its own mistakes: it expected "y" as "i grec", misread "œ" and expected English "wifi" and "maths". Fixed in `tools/voice/phonemes.py`.
- In the app, but the sound check still doubts them: erreur, fort, joindre, fier, heureuse, heureux, leurs, parts, ait, offre, on, tien, an, bord, peintre, ranges, un, and 31 sentences (entries with "rejected" in `tools/voice/recordings-fr.json`). Speech recognition heard the right words in these. Many short words fail the same way (a final "r" or a nasal vowel not heard), which may be the checker's ear rather than the voice. A person needs to listen.

## Your answers (2026-12-18)

| # | Question | Decision | What changed |
|---|---|---|---|
| 1 | Informal words in Level 39 (*le boulot, bosser, le mec, la bagnole, le fric, crevé*) | Keep, labelled informal, as "fine with friends, never in a formal email". Register awareness is part of B2 | Nothing |
| 2 | Stage split | Keep 4 stages of 10: stage 3 = Levels 21–30 (B1.2), stage 4 = Levels 31–40 (B2) | Nothing |
| 3 | Lesson size (about 24 words per level) | Keep for now. Each level also glosses 12–29 extra word forms. Add words to a single level if it feels thin when played | Nothing |
| 4 | "Say it another way" | Yes, as a new exercise type inside existing lessons (Levels 33–35 and 39), not a new lesson kind. Built on 2026-12-18 at the owner's request, before the native review | Built: 15 sentences with another form (Levels 34 reported speech, 35 passive, 39 formal). In their lessons one question shows the other form and the learner builds the sentence from tiles. Sentences take `from` and `how` in the level spec |
| 5 | Release scope | Release Levels 1–20 first; Levels 21–40 follow as an update after native review | `release_levels: 20` in `content/fr/course.yaml`: release packs stop at Level 20 (test `test_release_stops_at_release_levels`). Debug and QA builds keep all 40 |
| 6 | Native review | A native French speaker reviews [LEVELS_21_40_REVIEW.md](LEVELS_21_40_REVIEW.md), after Levels 9–20 ([LEVELS_09_20_REVIEW.md](LEVELS_09_20_REVIEW.md)). Who: your choice of a French-speaking friend or teacher (free) or a paid reviewer (needs your approval first) | Review document generated |
