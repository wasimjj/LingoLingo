# French Levels 21–40 · report for owner review

Status: **drafted, checked and committed** on `m5-crossword-sounds-qa` (last commit 54d33ad). You asked me to build up to B2 without stopping, so I committed as I went. Everything is an AI draft (`draft_ai`). Nothing has been reviewed by a native speaker, and no learning outcome is approved.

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
| Phone (QA app) | Level 21 lesson 1 and Level 40 lesson 1 played to the end; 3 problems found and fixed (353b3a5), see below |
| Native review | Not done (needs a native French speaker) |

## New tools

- `tools/content/levelgen.py`: write one short spec per level (`content/fr/drafts/levels/lNN.yaml`) and it generates every course file. It refuses a word that no sentence teaches, and it refuses ids that clash with earlier levels. This is how 20 levels were built in one day. Use it for edits too: change the spec and run it again.
- `tools/content/lookup_check.py`: the WordLookupTest check in about 2 seconds instead of about 9 minutes.

## Not done yet (my next steps unless you say otherwise)

1. A quick listen check of the new clips.
2. More of Levels 21–40 on the phone (listening, speaking, checkpoints, level test).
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

## Questions for you

1. **Informal words in Level 39.** The unit teaches *le boulot, bosser, le mec, la bagnole, le fric, crevé*, labelled informal. Keep them, or teach recognition only?
2. **Stage split.** Stage 3 = Levels 21–30 (B1.2), stage 4 = Levels 31–40 (B2). Fine, or do you want 5 stages of 8?
3. **Lesson size.** These levels have about 24 words each, against 27–47 in Levels 9–20. I chose fewer words and more grammar because B2 is about structures. More words?
4. **A new lesson kind to learn faster.** My recommendation: a *"Say it another way"* lesson, where the learner rewrites a sentence (active → passive, direct → reported speech, informal → formal). It practises the B2 grammar directly. Should I build it?
5. **Release scope.** The MVP plan was Levels 1–20. Ship 21–40 later as an update, or hold the release until they are reviewed?
6. **Native review** of Levels 21–40. Who will do it, and when?
