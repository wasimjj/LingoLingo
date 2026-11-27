# Learning engine plan — Phase 0 audit and design

Status: **Phase 0 (audit and design). No code changed.** Updated 2026-11-27 with the owner's decisions D1–D12.

Goal: every word a learner studies enters a personal memory model and returns at the right time, in exercise formats that test real recall.

---

## 1. Audit of the current project

### 1.1 Content and hierarchy

| Layer | Today | Ids |
|---|---|---|
| Course | `content/fr/course.yaml` (learning language fr, explanation overlay en; ur deferred) | `fr` |
| Level | 5 files `levels/level-0N.yaml`; each has a CEFR band, scenarios and a level test | `fr.l01`…`fr.l05` |
| Unit | 19 units (3 + 4 + 4 + 4 + 4); each with grammar topics; title/description/tip in `i18n/en/structure.yaml` | `fr.l01.u1` |
| Lesson | 88 lessons, all titled; kinds learn, practice, listening, speaking, review, checkpoint | `fr.l01.u1.k1` |
| Challenge | **does not exist** | — |
| Exercise | generated at runtime by `ExerciseGenerator` | — |
| Items | ≈222 vocab, ≈172 sentences; IPA, syllables, examples; `review: draft_ai…published` flag | `fr.v.bonjour`, `fr.s.…` |

All content is compiled into packs per (course, explanation language, stage) by `tools/content/compile.py` (format 3).

### 1.2 Exercises and sessions

- `domain/Exercises.kt`: 8 types — PictureSelect, SelectTranslation, Speak, MatchPairs, Translate (word bank), WriteTranslation, ListenTap, FillBlank. Each lists the `ItemRef`s it tests.
- `LessonSession`: first-try accuracy, wrong answers requeued, produces `missed` and `mastered` item sets.
- `AnswerChecker`: accent/typo tolerance, notes (ACCENTS, TYPO, ALMOST…). Can already tell a spelling slip from a wrong word.
- Speech: Android `RecognizerIntent` (transcript only). TTS is device TTS, labelled as such.

### 1.3 Review data today

- `domain/Srs.kt`: SM-2 style card (interval, ease, reps, lapses, due date). Grade = GOOD if right first try, HARD if right after retry, AGAIN if missed.
- Applied **once per finished session** to every item in it (`AppViewModel.finish`).
- Stored as one `srs` record per (course, item) — **last writer wins**.
- "Learned" = reps ≥ 2. Daily review = due cards, max 15.

### 1.4 Storage and sync

- One SQLite table `record(kind, key, data JSON, deleted, ts, dirty)` (`SqliteRecordStore`, db version 1) + `meta`. Kinds: lesson, level_test, xp, srs, mistake, achievement, scenario, pref, enrollment.
- Server `progress_record` mirrors it per profile. `sync.py` + `Merge.kt`: newer timestamp wins; progress kinds merged (max/OR); tombstones; **`xp` append-only with UUID keys (duplicates ignored)**.
- Totals (XP, streak, stats) are derived from records, never stored.

### 1.5 Problems found

| # | Problem | Effect |
|---|---|---|
| P1 | `srs` snapshot is last-writer-wins | Reviews done offline on two devices: one device's reviews are lost |
| P2 | Grade ignores exercise type | One multiple-choice success schedules a word like a typed answer |
| P3 | One update per session, not per day | Two lessons on the same day update a word twice |
| P4 | `resetProgress()` signs out and clears only the phone | Signing in again brings everything back; there is no account-wide reset |
| P5 | No challenge layer, no saved position inside a lesson | Leaving a lesson loses it |
| P6 | Level cards show the CEFR tag next to the level number (`HomeDashboard.kt:77`, `Learn.kt:70`) | Suggests app level = CEFR level, which you asked to avoid |
| P7 | Unit outcomes, new-word counts, situations not shown | Learner can't see what a unit gives them |

Everything else (content compiler, packs, records, sync protocol, exercise types, design system, characters) is reused.

---

## 2. Learning hierarchy

```
Course  fr  (+ explanation language = learning path, from the enrollment record)
└ Level   fr.l01          kept; shown as a path section. CEFR only as small "covers parts of A1" info, never as the level name
  └ Unit    fr.l01.u1      kept
    └ Lesson  fr.l01.u1.k1  kept; lesson record unchanged
      └ Challenge fr.l01.u1.k1.discover   NEW, stable slug ids
        └ Exercise                         generated, existing types + new formats
```

### 2.1 Challenges

```kotlin
enum class Objective { DISCOVER, RECOGNISE, RECALL, SPELL, LISTEN, CONTEXT, SPEAK, RETRIEVE }
data class ChallengePlan(val id: String, val lessonId: String, val objective: Objective, val items: List<String>, val formats: List<String>)
```

- `LessonPlanner` (pure Kotlin) turns lesson kind + items into 3–6 challenges, each with 2–6 exercises. Example for a *learn* lesson: Discover → Recognise (match) → Listen → Spell → Context → Retrieve.
- **Ids are `<lessonId>.<objective slug>`**, not positions, so a future content change does not shift saved progress. If an objective is used twice: `.spell2`.
- Planner input includes the learner's review history, so later lessons can add due words of the same unit into Retrieve.
- Optional later: an authored `challenges:` list in level YAML overrides the plan (validated by the compiler).
- Checkpoint, review and level-test lessons get one or two Retrieve challenges.

### 2.2 Challenge progress and resume

| Record | Key | Data | Sync rule |
|---|---|---|---|
| `challenge` (new) | `fr|fr.l01.u1.k1.spell` | `n`, `best`, `last` | merged like `lesson` (max/latest) |
| `lesson_run` (new) | `fr|fr.l01.u1.k1` | `run` (uuid), `done` (challenge ids), `plan` (content version) | newer wins; tombstone on lesson completion |

- A challenge is saved the moment it is finished. Review evidence is saved **per exercise** as it happens (§3.4), so nothing answered is lost even if the learner quits mid-challenge.
- Resume opens the lesson at the first challenge not in `done`. If the plan changed since (content update), already-done challenges with the same id stay done.
- Lessons completed before this change keep their `lesson` record and count as fully done. **No migration writes** are needed for challenges.
- XP stays awarded on lesson completion as today (keeps M2 balance); per-challenge XP is a later decision.

### 2.3 Unit information

Computed by the content compiler (pack format 4; the app keeps reading format 3):

| Shown | Source | Status |
|---|---|---|
| What you'll learn | unit title + description (exist) | published |
| New words | vocab ids whose **first appearance in course order** is in this unit | computed |
| Main grammar | unit `grammar` ids → topic titles (exist) | published |
| After this unit you can… | NEW overlay field `goals` (list) | AI drafts are `draft_ai`. **Draft goals are hidden in release builds** until marked reviewed; shown with a "Draft" label in debug for your review |
| Situations | scenarios unlocked at the level that share vocabulary with the unit, + optional `situations` overlay text | computed + draft |
| Time | **not shown.** Session durations are measured (§5.4) | later |

Shown on a Unit overview screen before the first lesson, and in each unit card on the path.

---

## 3. FSRS design

### 3.1 Algorithm and version

- **FSRS-6**, as implemented by the reference library **py-fsrs 6.3.3** (MIT, open-spaced-repetition). Our Kotlin code is an independent implementation of the published formulas; attribution in `THIRD_PARTY_NOTICES`.
- Default parameters w0–w20 (21 values, decay w20 = 0.1542), desired retention **0.90**, maximum interval 36500 days, stability min 0.001, difficulty clamp [1, 10].
- Formulas used exactly as the reference: retrievability `R = (1 + F·t/S)^(−w20)` with `F = 0.9^(1/−w20) − 1`; next interval `round(S/F · (r^(1/−w20) − 1))` clamped ≥ 1; initial stability `w[G−1]`; initial difficulty `w4 − e^(w5(G−1)) + 1`; difficulty with linear damping and mean reversion (w6, w7); recall stability (w8–w10, hard penalty w15, easy bonus w16); forget stability `min(w11·D^−w12·((S+1)^w13 − 1)·e^((1−R)w14), S/e^(w17·w18))`; same-day stability (w17–w19, ≥ 1 for Hard/Good/Easy).
- Ratings: Again 1, Hard 2, Good 3, Easy 4.

### 3.2 Configuration choices (not deviations — all supported by the reference)

| Setting | Our value | Why |
|---|---|---|
| learning steps / relearning steps | **empty** (reference allows this: cards go straight to Review) | D4: at most one scheduling update per word per day. Minute-level steps would need several same-day updates. In-lesson repetition is the exercise engine's job, not the scheduler's |
| Fuzz | on, reference ranges (2.5–7 d ±15 %, 7–20 d ±10 %, > 20 d ±5 %) but **seeded from the review event id** | Every device replaying the same history must get the same due date. The reference uses an unseeded random; seeding is the only deviation, documented |
| Elapsed time | whole days from the stored instants, as in the reference | — |
| Parameter optimisation | not in this milestone; parameters stored per profile so it can be added later | needs hundreds of reviews per learner |

### 3.3 Tests against the reference

Golden cases copied from py-fsrs `tests/test_basic.py` (fuzz off unless stated):
- 13 ratings G G G G G G A A G G G G G from 2022-11-29 12:30 UTC → intervals `[0, 2, 11, 46, 163, 498, 0, 0, 2, 4, 7, 12, 21]` (reference uses 1 m/10 m steps; we run this test in a "reference mode" with steps to prove the maths, plus our own vectors with empty steps).
- A G G G G G at +0, 0, 1, 3, 8, 21 days → S ≈ 53.62691, D ≈ 6.3574867 (±1e-4).
- 10 × Easy → D = 1.0. Same-day Hard does not reduce S. Stability never below 0.001 after 1000 Again. Maximum interval respected. Fuzz edges (interval 10 → 8…12).
- Extra vectors with our configuration generated **once** with py-fsrs in `server/.venv` (free, dev-only) and committed as JSON fixtures, so the Android tests run without Python.

### 3.4 Evidence → rating mapping (explicit layer)

Each exercise produces evidence per item:
`Evidence(item, format, strength, correct, firstTry, hint, revealed, note=TYPO/ACCENTS…, ms)`

| Strength | Formats |
|---|---|
| **production** (strong) | typed spelling from memory, write translation, crossword answer, fill-blank typed |
| **recall** (medium) | listen-and-type, word-bank sentence build, speaking (transcript match) |
| **recognition** (weak) | multiple choice, picture select, matching, listening selection |

Per exercise:

| Result | production | recall | recognition |
|---|---|---|---|
| wrong, or answer revealed | Again | Again | Again |
| right after a hint or retry | Hard | Hard | Hard |
| right with accent/typo note | Hard | Good | — |
| right, first try, no hint | **Good** | Good | **Hard** |

- Easy is never given automatically in this milestone (only by a later explicit "too easy" button, if approved).
- Speech-recogniser failures (no match, no audio) are `ungraded` — never Again.

**Daily aggregation (D4)** — one scheduling update per word per local calendar day:
1. Group the item's evidence by the `day` stored on each event (the device's local date when it happened, with its time zone id).
2. Day rating = Again if any production/recall evidence failed, or if only recognition evidence exists and it failed; otherwise the **best** rating among production/recall evidence; otherwise Hard (recognition only).
3. The update is applied at the instant of the day's **first** evidence (stable elapsed time).
4. Words that weren't due still get the update (FSRS handles early reviews via R); repeated recognition-only days can only add "Hard" steps and can never reach Strong/Mastered (§3.5).

Time zones: the day key is written once, on the device, at event time, so travel never re-sorts old history. "Due today" and daily limits use the device's current zone. Tests cover midnight, DST change and a flight across the date line.

### 3.5 Learner-facing states (D5)

Separate from FSRS's internal state. All derived by replay, all unit-tested:

| State | Rule |
|---|---|
| **New** | in the vocabulary bank, no successful review yet |
| **Learning** | ≥ 1 successful day, stability < 7 days |
| **Review** | stability ≥ 7 days |
| **Strong** | stability ≥ 21 days **and** ≥ 2 successful production/recall days |
| **Mastered** | stability ≥ 90 days **and** ≥ 3 successful **production** days (on different days, ≥ 1 of them with interval ≥ 21 days) **and** no lapse in the last 2 scheduled days |
| (lapse) | an Again day moves Strong/Mastered back to Learning or Review by stability; lapses counted |

Recognition-only words stop at **Review**.

### 3.6 Data model

**Source of truth: append-only evidence events** (same pattern as XP).

```
record kind "review", key <uuid v4, created once on the device>
{ c: "fr", g: 0,                         course + reset generation (§4.2)
  item: "fr.v.bonjour",
  at: 1764240000000, day: "2026-11-27", tz: "Europe/Paris",
  fmt: "spell", str: "production", ok: true, first: true, hint: false, rev: false, note: "ACCENTS", ms: 4200,
  src: "lesson|review|test|story|scenario|migrated", ctx: "fr.l01.u1.k1.spell",
  explain: "en", alg: "fsrs6-1" }
```

- User = the profile that owns the record (server `profile_id`); learning pair = course + `explain`. Memory is per **learning item**, so switching explanation language keeps it (stated in docs).
- **Derived cache** (local only, rebuilt from events, never synced): new table `review_card` in SQLite v2 — item, course, gen, state, FSRS state, stability, difficulty, last review, due instant, review days, lapses, successes by strength, last formats, status, `alg`. Additive `onUpgrade` (create table) — **no existing table changes**.
- Volume: ≈ 50–200 events per active day, ≈ 250 B each. Paged sync already handles it; compaction into a signed snapshot can come later.
- Server: add `review` to `APPEND_ONLY` and the `Kind` list, plus size limits. No schema migration (generic `progress_record`). Server never schedules; it stores and returns events.

### 3.7 Module layout (no Android or server code inside the core)

```
domain/memory/   Fsrs.kt (pure maths)  Scheduler.kt (interface)  RatingMap.kt  DayAggregator.kt  MemoryState.kt  Mastery.kt
domain/review/   ReviewQueue.kt  FormatRotation.kt
domain/plan/     LessonPlanner.kt  DailyPlanner.kt
data/records/    ReviewEvents.kt (record I/O)  ReviewCardCache.kt
```

---

## 4. Migration and reset

### 4.1 Migration of existing progress (non-destructive)

| Data | What happens |
|---|---|
| `srs` records | **Left untouched** (rollback possible). For each, one seed event `src: migrated`, key **`mig|fr|<item>`** (same key on every device → no duplicate). Seed = FSRS state with S = old interval (min 1), D from ease (2.5 → 5, 1.3 → 9, linear), lapses copied, due kept. |
| `mistake` | Unchanged notebook. New mistakes also create Again evidence. |
| lesson, level_test, xp, achievement, scenario, enrollment, pref | Unchanged. |
| Content ids | Unchanged. |
| Guard | Versioned and idempotent (`pref "engine" = 2`). A test loads a captured M2 store, migrates twice and checks every lesson/XP/streak/stars/unlock value is identical. |

### 4.2 Reset (D6)

Requirement: reset a chosen course on all devices, never another course or the account, never resurrected by an offline device.

**All devices** — *reset generation*:
- New merged record `epoch`, key `<course>`, `{g: n, at}` (max-merge on both sides).
- Every course-scoped key gets the generation: gen 0 keeps today's keys (`fr|…`), gen 1 uses `fr~1|…`; review events carry `g`.
- Reset = write `epoch g+1` and sync it. Records of older generations are ignored everywhere. An offline device that syncs later learns the new generation; anything it recorded under the old one is ignored (explained in the confirmation dialog).
- Nothing is deleted on the server (safe, reversible by support if needed); a later approved admin task can purge old generations.
- Scope options in the dialog: *course progress and reviews* (default) or *reviews only*. XP history, achievements and streak are account-wide and kept (decision R2).

**This phone only** — ⚠ technical conflict with D6, needs your choice (R1):
- If the phone stays signed in, the next sync downloads the server progress again, so a "local reset" would undo itself within seconds.
- Options:
  - **(a, recommended)** Phone-only reset = clear this course's data on this phone **and turn off sync on this phone** (signed out). Server progress stays intact; signing in again brings it back (the dialog says so).
  - (b) Phone-only reset only re-downloads: wipe local data and pull the server copy again (a "repair" action, not a fresh start).
- Both explain the consequences before confirming, and require typing or tapping the course name.

---

## 5. Review engine and daily planner

### 5.1 Review queue
- Due = due instant ≤ now (device zone). Priority: lowest current R first (overdue and at-risk), then lapses, then oldest.
- Leeches (≥ 6 lapses) are flagged; they get a different explanation/format instead of endless drilling.
- "Why is this back?" from the last day: *missed on Tuesday*, *memory fading (≈ 85 %)*, *new word — first check*.

### 5.2 Format rotation (independent from FSRS)
Chooses a format per item from: state (New/Learning → recognition then recall; Review → recall/production; Strong → production/context), last 2 formats used for the item, recent mistakes (spelling slip → spelling again; wrong meaning → context), and available content (audio needs TTS voice for the language; picture needs emoji; context needs an example sentence). Never 3 in a row of the same format in a session.

### 5.3 New formats
- **Spelling**: type from meaning or audio; accent bar for the learning language (from `languages.yaml`); typo/accent detection from `AnswerChecker`; hint = first letter, then letter count.
- **Matching**: warm-up and a quick mode with optional timer (off by default; recognition strength).
- **Listening selection**: device TTS (labelled "device voice"); select or type what you heard; slow replay.
- **Context**: fill the gap in an example sentence, choose the right expression, complete a short exchange (from scenario turns).
- **Crossword**: 4–8 due words, generator with fixed seed; validated: every word crosses another, no unintended adjacent words, fits on a phone (≤ 9×9), unique solution under the clues. Clues = verified gloss, or the word's example sentence with the word blanked (target-language clues from level 3 on). Wrong cell feedback: mark the word, offer a letter, reveal only after 2 attempts (revealed → Again).

### 5.4 Daily planner (D12)
- Inputs: due count, time setting (5/10/15/20/30 min, user-set), new-word goal (default 5–8, user-set), today's evidence.
- **> 40 due → 0 new words**, backlog mode ("clear 20 more to unlock new words"). ≤ 40 due → new words up to the goal within the remaining time.
- Time is used only to **order and cap** activities, using a provisional cost per exercise until real durations exist. Measured: start/end of each challenge (active time, pauses excluded) stored as a `pref` aggregate per format; no estimate is shown until ≥ 20 samples per format exist.
- Dashboard: reviews due, backlog, new words available, words learned today, daily goal progress, streak (smaller than retention numbers).

---

## 6. Stories (D10) and pronunciation (D9)

- Stories: new content type `stories/*.yaml` (learning language) + overlay; fields `level`, `source: original`, `licence`, `review` flag, vocab ids used. Compiler rejects unknown vocab above the learner's level beyond a small allowance, and any external source without a recorded compatible licence. Stories I write are AI-written → `draft_ai`, shown in debug for your review first.
- Reader: highlighted course words → tap for meaning + device-voice audio → "add to my words" creates a **New** entry and an encounter event (`src: story`, recognition, never more than Hard).
- Pronunciation: three clearly separate UI labels — *Listen (device voice)*, *Speech recognised as "…"*, and no "pronunciation score" anywhere. Word-level result only: which words were recognised. Interface `PronunciationAssessor` reserved for future phoneme engines.

---

## 7. Kami and visuals (D1)

Concept B goes into `ui/characters` (two big eyes, curled tail, casque hint, mood colour), sharing the timing system with the five humans. Roles: lesson intro, review reminder, progress, achievements, encouragement, mistake explanations — small, never covering exercise content. Reduce Motion gives still poses.

---

## 8. Phases, work packages and acceptance

One commit per package; after each: Android unit tests, server tests, lint, a short emulator journey with few launches.

| Phase | Packages | Key tests | Done when |
|---|---|---|---|
| **1 Hierarchy** | 1a compiler: unit facts, `goals`, pack v4 · 1b `LessonPlanner` + challenge ids · 1c `challenge`/`lesson_run` records + server kinds · 1d lesson flow by challenge + resume · 1e Unit overview + path (levels as sections, CEFR as info) | multiple units/lessons/challenges, resume after quit/restart, ids stable, M2 progress identical | Light/dark screenshots approved |
| **2 FSRS** | 2a `Fsrs` + golden tests · 2b rating map + day aggregator · 2c events, cache, mastery states · 2d SM-2 migration · 2e sync (`review` append-only) · 2f reset generations + both resets | reference cases, ratings by evidence, one update/day, time zones, offline two-device replay, duplicate push, reset non-resurrection, other course untouched | All green; due counts visible |
| **3 Review engine** | 3a format registry wrapping 8 types · 3b spelling, matching quick mode, listening selection, context · 3c crossword · 3d review queue + rotation + "why back" | format tests, crossword validity (property tests), rotation never repeats 3× | Review session on emulator |
| **4 Daily planner** | 4a planner + settings · 4b dashboard · 4c time measurement | 5–8 default, configurable, > 40 → 0, empty queue, time setting | Dashboard approved |
| **5 Stories** | 5a format + validator · 5b reader + add word · 5c 3–5 original A1 stories (draft) | vocab links, licence rule, level rule | Owner review of drafts |
| **6 Pronunciation + Kami** | 6a word-level feedback labels · 6b Kami B final + library · 6c human expression/pose library | Rig tests, Reduce Motion | Owner sign-off |
| **7 QA** | full journeys, offline/resume, resets on 2 emulator profiles, RTL pseudo-locale, accessibility, clean checkout build | — | Report |

Order note: Kami moved to Phase 6 as in your brief; human/Kami expression work does not block phases 1–5.

---

## 9. Risks to existing progress

| Risk | Mitigation |
|---|---|
| Losing M2 progress in migration | No existing record is modified or deleted; seed events only; before/after equality test |
| Duplicate events from retries | UUID created once; server and phone ignore known keys (as XP today) |
| Old app versions on another device writing `srs` | Still accepted; new engine re-seeds only items without events |
| Reset hitting another course | Generation is per course; tests assert other course records unchanged |
| Reset undone by an offline device | Generation filter; covered by test |
| Clock skew between devices | Ordering by (at, key); day key stored at event time; FSRS uses whole days |
| Event volume | Paged sync; local cache; compaction later |
| Lessons getting longer | Planner caps exercises per lesson at today's average (+20 %) |
| Emulator overload | Few launches; screenshots only at phase ends |

---

## 10. Questions before Phase 1

| # | Question | Recommendation |
|---|---|---|
| R1 | "This phone only" reset meaning (conflict in §4.2) | (a) clear this course here and turn off sync on this phone |
| R2 | Should "all devices" reset also remove XP, streak and achievements? | No — keep account history; reset course progress and reviews |
| R3 | Mastery thresholds (§3.5: Strong 21 d, Mastered 90 d + 3 production days) | Approve |
| R4 | Recognition-only first-try success = Hard (§3.4) | Approve |
| R5 | Show draft unit goals only in debug builds until reviewed | Yes |
| R6 | CEFR shown as small info ("covers parts of A1") instead of a tag beside the level | Yes |
