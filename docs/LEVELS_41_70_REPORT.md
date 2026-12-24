# French Levels 41–70 · report for owner review

Status: **drafted, checked, committed and pushed** on `m5-crossword-sounds-qa` (Levels 41–70: 62bb178 → 8e01e0b, part of PR #8). You asked me to build Levels 41–70 after the local-server switch. Everything is an AI draft (`draft_ai`). No native speaker has reviewed it. Release builds still stop at Level 20 (`release_levels: 20`). Levels 41–70 are only in debug and QA builds.

The course now runs **Pre-A1 → C1** in 70 levels and 7 stages:

| Stage | Title | Levels | CEFR |
|---|---|---|---|
| 1–4 | (unchanged) | 1–40 | Pre-A1 → B2 |
| 5 | Advanced | 41–50 | C1.1 |
| 6 | Advanced in Depth | 51–60 | C1.1 (51–55), C1.2 (56–60) |
| 7 | Proficient | 61–70 | C1.2 |

Each level keeps the pattern of Levels 1–40:
- 4 units, each with 2 learn lessons, a third lesson (listening, speaking, review or a free task) and a checkpoint.
- 24 words and 24 sentences per level.
- A level test with an 80% pass mark at the end.

| Level | Title | CEFR | Glossed forms | Grammar (one page per unit) |
|---|---|---|---|---|
| 41 | Speaking with nuance | C1.1 | 19 | softening with the conditional · plutôt, tout juste, guère · disagreeing politely · common ground |
| 42 | Under pressure | C1.1 | 24 | avoir beau · quitte à, au risque de · faute de, à force de · workload |
| 43 | Causes and consequences | C1.1 | 23 | formal causes · si bien que, de sorte que · d'autant plus que · verbs of cause and effect |
| 44 | Fears and precautions | C1.1 | 25 | de peur que + ne explétif · à moins que, avant que, sans que · warnings · risks |
| 45 | Looking back | C1.1 | 25 | past subjunctive · ayant fini, étant arrivé · future in the past · memories |
| 46 | Health and care | C1.1 | 26 | symptoms · se faire + infinitive · health idioms · the French health system |
| 47 | Law and rights | C1.1 | 40 | rights and courts · être tenu de, être censé, se voir · contracts · formal demands |
| 48 | Science and discovery | C1.1 | 39 | describing research · à supposer que, pour peu que · presenting results · discoveries |
| 49 | Media and truth | C1.1 | 32 | conditional in the news · fake news · bias · social media |
| 50 | Living abroad | C1.1 | 27 | settling in · comparing with nuance · paperwork · social codes |
| 51 | Books and stories | C1.1 | 30 | passé simple (recognise) · story · style · recommending |
| 52 | Cinema and series | C1.1 | 28 | ce qui… c'est · making a film · watching · verdicts |
| 53 | History | C1.1 | 32 | historical time · great events · rise and fall · remembrance |
| 54 | Money and the economy | C1.1 | 29 | the economy · loans and debt · saving · tant que, du moment que, dès lors que |
| 55 | Technology and ethics | C1.1 | 23 | inversion after peut-être, sans doute, ainsi · privacy · screens · regulation |
| 56 | Politics | C1.2 | 30 | elections · parties and polls · quand bien même · institutions |
| 57 | Big questions | C1.2 | 24 | abstract nouns · si… que · quoi que, quel que soit · philosophical argument |
| 58 | Feelings and relationships | C1.2 | 32 | complex feelings · plus… que je ne pensais · empathy · making peace |
| 59 | City life | C1.2 | 29 | housing · transport · inequality · pourvu que, à condition que |
| 60 | Speaking in public | C1.2 | 24 | opening · structuring · delivery · questions and closing |
| 61 | Idioms | C1.2 | 45 | body · animal · food · mood and weather idioms |
| 62 | Street French | C1.2 | 15 | familiar words · verlan · casual reactions · casual spoken grammar |
| 63 | Humour | C1.2 | 25 | joking · wordplay · irony and second degré · telling a joke |
| 64 | French around the world | C1.2 | 28 | francophonie · Belgian and Swiss French · Québec French · borrowings |
| 65 | Academic French | C1.2 | 27 | the dissertation · or, certes, dès lors · impersonal style · citing and rephrasing |
| 66 | Negotiation and diplomacy | C1.2 | 35 | give and take · sous réserve de, le cas échéant · diplomacy · mediation |
| 67 | Environment and policy | C1.2 | 42 | subjunctive in demands · figures and statistics · climate risks · solutions and rules |
| 68 | Art and aesthetics | C1.2 | 16 | describing art · adjectives that change meaning by position (2 units) · judging art |
| 69 | Elegant French | C1.2 | 34 | à peine… que · imperfect subjunctive (recognise) · ne… point, nul · the formal letter |
| 70 | Mastery | C1.2 | 32 | summarising · c'est-à-dire, à savoir, soit · looking back · next steps |

"Glossed forms" are conjugated, plural or elided forms used in the sentences, such as *réduisions* and *n'êtes*. Each one gets a tappable meaning, so the learner never meets an untaught word without help.

## Checks

| Check | Result |
|---|---|
| Compiler | 32 packs, 0 errors, 239 warnings (the same 239 as before Level 41) |
| Content tests | 43 of 43 pass. The coverage test expects C1 from Level 41. The release test now counts levels instead of assuming 40 |
| Android unit tests | 286 of 286 pass |
| Word meanings | 0 words and 0 answer tiles without a meaning (`lookup_check.py`, run after every level) |
| Vocabulary overlap | Each new word was checked against Levels 1–40 first. No word is taught twice |
| Audio | Recorded locally, for free, and packed on 2026-12-23, six more sentences on 2026-12-24. Five very short words still use the phone's voice when said alone: *eu, bu, œufs, taux, quo*. The voice engine says them wrong on their own (*taux* comes out as "tout"). Nobody has listened to the new clips yet |
| Phone (QA app) | Done 2026-12-24: 90 of 90 sessions passed, see "Phone pass Levels 41–70" |
| Native review | Not done (needs a native French speaker at C1 level) |

## Phone pass Levels 41–70 (2026-12-23 and 24, QA app on the Doogee N55 Pro)

A script played the lessons on the phone and answered from the course files. Speaking used the debug build's typed-in speech, not a real microphone. The phone was locked to portrait for the second night. QA data was backed up first and restored afterwards (database checksum identical). The real app was not touched.

Per level: one listening, speaking or review lesson (rotating), one checkpoint (rotating unit) and the level test. That is 90 sessions, and every one was completed. Learn lessons were not part of this pass.

| Level | 3rd lesson | Checkpoint | Level test |
|---|---|---|---|
| 41 | Speaking 100% | Unit 4 100% | 100% |
| 42 | Review 100% | Unit 1 100% | 100% |
| 43 | Speaking 100% | Unit 2 100% | 100% |
| 44 | Listening 100% | Unit 3 100% | 100% |
| 45 | Speaking 100% | Unit 4 100% | 100% |
| 46 | Review 100% | Unit 1 100% | 100% |
| 47 | Speaking 100% | Unit 2 100% | 100% |
| 48 | Listening 100% | Unit 3 100% | 100% |
| 49 | Speaking 100% | Unit 4 100% | 100% |
| 50 | Review 100% | Unit 1 100%* | 100% |
| 51 | Speaking 100% | Unit 2 100% | 100% |
| 52 | Listening 100% | Unit 3 100% | 100% |
| 53 | Speaking 100% | Unit 4 100% | 100% |
| 54 | Review 100% | Unit 1 100% | 100% |
| 55 | Speaking 100% | Unit 2 100% | 100% |
| 56 | Listening 100% | Unit 3 100% | 100% |
| 57 | Speaking 100% | Unit 4 100% | 100% |
| 58 | Review 100% | Unit 1 100% | 100% |
| 59 | Speaking 100% | Unit 2 100% | 100% |
| 60 | Listening 100% | Unit 3 100% | 100% |
| 61 | Speaking 100% | Unit 4 100% | 100% |
| 62 | Review 100% | Unit 1 100% | 100% |
| 63 | Speaking 100% | Unit 2 100% | 100% |
| 64 | Listening 100% | Unit 3 100% | 100% |
| 65 | Speaking 100% | Unit 4 100%* | 100% |
| 66 | Review 100% | Unit 1 100% | 100% |
| 67 | Speaking 100% | Unit 2 100% | 100% |
| 68 | Listening 100% | Unit 3 100% | 100% |
| 69 | Speaking 100% | Unit 4 100% | 100% |
| 70 | Review 100% | Unit 1 100% | 100% |

\* First try 93% (Level 50) and 94% (Level 65), one crossword mistake each. Both were the script's: when two words fit a clue ("nevertheless" is *toutefois* or *néanmoins*), the app shows a letter that tells them apart, and the script ignored it. Replayed after the script was fixed: 100%.

Also checked:
- **Grading:** no right answer was marked wrong.
- **Crashes:** none in the app. Android's exit history shows only app updates. The crash lines in the phone log come from Android's screen-reading tool, which the script uses.
- **Short freezes:** 12 in about 1 hour 40 minutes of play, each 0.2–0.3 s, in this slower debug build. They were not measured on a release build.
- **Voices:** the first night ran on an app built before the new clips were packed. 185 texts used the phone's voice there, and 183 of them have a clip now. In the 21 lessons played on the new build, only one line used it.
- **Lines seen without a clip:** *J'ai plus de thune.* (Level 62), *Ce meuble ancien date du dix-huitième siècle.* (Level 68) and the single word *taux*. The two sentences got their clips after the pass.

No app bug was found, so there is nothing new for you to decide from this pass.

## Questions for you

1. **Learning goals.** Do you approve the goals of Levels 41–70, as you did for Levels 21–40? The table above lists them, and each spec in `content/fr/drafts/levels/l41.yaml`–`l70.yaml` has them in full.
2. **Recognise-only grammar.** The passé simple (L51) and the imperfect subjunctive (L69) are book forms. Learners should recognise them, not produce them. Today they appear in ordinary lessons, so a learner may have to build *Il fallait qu'il fût là* from tiles. Option A: keep it that way. Option B: use these sentences only in "what does this mean?" questions. B needs a small app change.
3. **Street and regional French.** L62 teaches slang and verlan (*la thune, chelou, ouf*). L64 teaches Belgian, Swiss and Québec words (*septante, magasiner, le char*). Each is labelled as informal or regional. Should a typed answer also accept the France-standard form, such as *soixante-dix* for *septante*? It doesn't today.
4. **Native review.** C1 nuance (registers, idioms, humour) is where an AI draft is most likely to sound "off". I recommend that a native speaker reviews at least L61–63 and L68–69 before anyone sees them. The choice of reviewer is yours. A paid reviewer needs your approval first.
5. **Stories and news.** Levels 41–70 have no Kami News episodes or conversations yet. Should I write some? Levels 21–30 got four conversations on 2026-12-20.

## Next steps, unless you say otherwise

1. Generate a native-review document like [LEVELS_21_40_REVIEW.md](LEVELS_21_40_REVIEW.md).
2. Listen to a sample of the new clips.
