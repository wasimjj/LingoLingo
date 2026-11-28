# Learning engine plan — Phase 0 audit and design

Status: **Phase 0 (audit and design). No code changed.** Updated 2026-11-27 with decisions D1–D12, and 2026-11-28 with R1–R6 (all approved; §11 lists where each is specified).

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

Computed by the content compiler (pack format stays 3 with added fields, because installed apps reject any other format number):

| Shown | Source | Status |
|---|---|---|
| What you'll learn | unit title + description (exist) | published |
| New words | vocab ids whose **first appearance in course order** is in this unit | computed |
| Main grammar | unit `grammar` ids → topic titles (exist) | published |
| After this unit you can… | NEW overlay field `goals`: a list of `{text, review}` (R5, see §2.4) | only `reviewed`/`published` goals in release builds |
| Situations | scenarios unlocked at the level that share vocabulary with the unit, + optional `situations` overlay text | computed + draft |
| Time | **not shown.** Session durations are measured (§5.4) | later |

Shown on a Unit overview screen before the first lesson, and in each unit card on the path.

### 2.4 Review status of unit outcomes (R5)

```yaml
# i18n/en/structure.yaml
fr.l01.u1:
  title: Hello and goodbye
  goals:
    - {text: "Greet people and say goodbye politely", review: draft_ai}
    - {text: "Thank someone and answer a thank-you", review: reviewed}
```

- Status values are the existing content set: `draft_ai`, `draft_human`, `reviewed`, `published`. A goal without a status is `draft_ai`. The status lives on each goal, not on the whole unit.
- Two layers of protection:
  1. **Compiler:** `compile.py --release` leaves draft goals out of the pack entirely, so a release APK or server never ships them. Normal (dev) builds keep them, with their status.
  2. **App:** `OutcomeFilter.visible(goals, debug = BuildConfig.DEBUG)` shows `reviewed`/`published` in release; debug builds also show drafts with a "Draft — not reviewed" label.
- Approving goals means changing `review:` in YAML; `compile.py --report` lists every draft goal for review.
- Tests: the filter (release vs debug), the compiler's release mode drops drafts, and a release-build check that no draft text is in the packaged assets.
- **Existing level goals (Q1, approved):** `fr.l0N: goals` use the same `{text, review}` form and the same rules. They are converted in 1c, and **every existing level goal is marked `draft_ai`** (none is published just because earlier builds showed it). Until you approve them, release builds show no level goals; the level screen (`Learn.kt:107`) hides the section when it is empty. Debug builds show them marked "Draft — not reviewed". The compiler accepts the old plain-string form only as `draft_ai`, so no unreviewed goal can slip into a release.

### 2.5 CEFR coverage (R6)

- The level number is the main identifier. CEFR is a small secondary line: **"Covers parts of A1"**. No CEFR badge on level cards or the home screen (removes `Tag(level.cefr)` in `HomeDashboard.kt:77` and `Learn.kt:70`).
- Coverage is **computed from content**, not from the hand-written `cefr` band on each level. Source: the CEFR label of each grammar topic introduced in the level. Sub-bands collapse (A1.1, A1.2 → A1). Practice scenarios are listed separately as situations and do not count towards coverage (they unlock on a level but are often above it).
- Current content gives:

| Level | Hand-written band | Grammar topics (CEFR) | Shown |
|---|---|---|---|
| 1 | Pre-A1 | 4 × Pre-A1 | Covers parts of Pre-A1 |
| 2 | Pre-A1 → **A1.1** (fixed in 1a, Q3) | 5 × A1.1 | Covers parts of A1 |
| 3 | A1.1 | 5 × A1.1 | Covers parts of A1 |
| 4 | A1.2 | 5 × A1.2 | Covers parts of A1 |
| 5 | A2.1 | 4 × A1.2, 2 × A2.1 | Covers parts of A1 and A2 |

- The compiler writes this coverage into the pack and **warns** when the hand-written band disagrees with the computed coverage. After the Q3 fix (level 2 `cefr: A1.1`, nothing else changed — same id, lessons and progress) there are no warnings. The authored band stays in YAML and is still used for tutor prompts. The mapping table is regenerated into `docs/CEFR_COVERAGE.md` by `compile.py --report`.
- The wording is always "covers parts of"; no screen says that a level is or completes a CEFR level.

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

Per exercise — one central function `RatingMap.rate(evidence): Rating?` (R4), table-tested row by row:

| Result of the exercise | production (typed) | recall | recognition (multiple choice, matching, picture, listening selection) |
|---|---|---|---|
| first attempt wrong (even if right later) | Again | Again | Again |
| answer revealed | Again | Again | Again |
| right with a hint | Hard | Hard | *no credit* (logged, ignored) |
| right, first try, with typo/accent note | Hard | Hard | — |
| right, first try, unaided | **Good** | **Good** | **Hard** |
| teaching step (Discover: word shown with its meaning) | *not graded* | | |
| speech recogniser failure (no match, no audio) | | *not graded*, never Again | |

- So nothing with a retry, hint or reveal ever gets the rating of unaided active recall (Good), and first-try multiple choice is Hard (R4).
- Easy is never given automatically in this milestone.

**Daily aggregation (D4)** — one scheduling update per word per local calendar day:
1. Group the item's graded evidence by the `day` stored on each event (the device's local date at that moment; its zone id is stored too).
2. **Day rating = the rating of the day's first graded attempt.** FSRS models memory at the moment of retrieval; later successes in the same session measure short-term memory after re-teaching. (This is also how Anki treats the first answer of the day.)
3. The update is applied at the instant of that first attempt (stable elapsed time).
4. Later evidence the same day is kept (history, mistakes, format rotation, mastery days) but does not change stability or difficulty.
5. Words that weren't due still get the update when they appear (FSRS handles early reviews through R).

Example: a word answered by multiple choice at 09:00 (right → Hard) and spelled at 20:00 (right) → day rating Hard; the typed success can still count as a typed recall day (§3.5) only if the day's rating isn't Again.

Time zones: the day key is written once, on the device, at event time, so travel never re-sorts old history. "Due today" and daily limits use the device's current zone. Tests cover midnight, DST change and a flight across the date line.

### 3.5 Learner-facing states (D5)

Separate from FSRS's internal state. All derived by replay, all unit-tested:

Status rules read the scheduler's actual result; they never change a due date (R3). `interval` = the current scheduled interval (due − last review, in days, after fuzz).

| State | Rule |
|---|---|
| **New** | the word is in the learner's bank, no non-Again graded day yet |
| **Learning** | ≥ 1 non-Again day, interval < 7 days |
| **Review** | interval 7–20 days |
| **Strong** | interval ≥ 21 days |
| **Mastered** | interval ≥ 90 days **and** `typedRecallDays ≥ 3` |

`typedRecallDays` = number of **distinct calendar days** (the stored `day` key) on which the word had at least one typed answer that was an **exact match** (Q2: correctly accented, no typo note; case and surrounding punctuation are ignored as today), right on the first try, without a hint or reveal, and that day's rating was not Again.

**Acceptance vs. mastery evidence (Q2).** `AnswerChecker` keeps deciding whether an answer is *accepted* (accent-tolerant, as in M2). The evidence carries the match quality separately: `match = EXACT | ACCENTS | TYPO`. An accepted answer with missing or wrong accents is correct, rated **Hard**, and never counts for `typedRecallDays`. The rule works for any language: `ACCENTS` means the answer equals the expected text only after removing diacritics (Unicode NFD, strip combining marks), so it covers French é/è/ç, Spanish ñ/á, German ü, Vietnamese tones and others. For text without diacritics, `ACCENTS` can never occur, so only the exact rule applies. Apostrophe variants (' and ’) and letter case are normalised before comparing and are not accent errors. Several such answers on one day count once. Typed formats: spelling, write translation, typed fill-blank, crossword entry (without revealed letters).

- A lapse (Again) shortens the interval through FSRS, so the status falls by itself; `typedRecallDays` keeps its history (R3 counts days ever, not since the last lapse).
- A word with ≥ 90 days but fewer than 3 typed days stays **Strong**.
- Words practised only by multiple choice get Hard each day, so their intervals grow slowly. They can reach Strong eventually, but **never Mastered**.
- Tests: the threshold edges (6/7, 20/21, 89/90 days), two typed successes on the same day = 1, a typed success on an Again day = 0, multiple-choice-only words never Mastered, a lapse dropping the status; **Q2:** "cafe" for "café" accepted → Hard, `match = ACCENTS`, 0 typed days; "café" → Good, 1 day; "Café" and "café" (decomposed accent) count as exact; Spanish "nino"/"niño", German "uber"/"über" behave the same; a word without diacritics ("merci") is exact or wrong, never `ACCENTS`.

### 3.6 Data model

**Source of truth: append-only evidence events** (same pattern as XP).

```
record kind "review", key <uuid v4, created once on the device>
{ c: "fr", g: 0,                         course + reset generation (§4.2)
  item: "fr.v.bonjour",
  at: 1764240000000, day: "2026-11-27", tz: "Europe/Paris",
  fmt: "spell", str: "production", input: "typed|choice|speech|tap", ok: true, first: true, hint: false, rev: false,
  note: "ACCENTS", graded: true, ms: 4200,
  src: "lesson|review|test|story|scenario|migrated", ctx: "fr.l01.u1.k1.spell",
  explain: "en", alg: "fsrs6-1" }
```

- User = the profile that owns the record (server `profile_id`); learning pair = course + `explain`. Memory is per **learning item**, so switching explanation language keeps it (stated in docs).
- **Derived cache** (local only, rebuilt from events, never synced): new table `review_card` in SQLite v2 — item, course, gen, FSRS state, stability, difficulty, last review, due instant, current interval, review days, lapses, successes by strength, **`typed_recall_days`** (distinct day keys, §3.5), last formats, learner status, `alg`. Additive `onUpgrade` (create table) — **no existing table changes**.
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

### 4.2 Course scope

Every record belongs either to **one course** or to the **account**. One function, `RecordScope.of(kind, key, data)`, is used by sync, both resets and the tests.

| Scope | Kinds | Reset by a course reset? |
|---|---|---|
| course | lesson, level_test, challenge, lesson_run, srs (old), review, mistake, scenario, enrollment, epoch | yes (except `epoch`, which *is* the reset) |
| account | **xp** (total XP and streak are derived from it), **achievement**, pref (settings, counters) | **never** (R2) |

Course keys start with the course id (`fr|…`, `fr~1|…`); review events carry `c` in their data. A test checks that every kind has a scope, so a future kind can't be forgotten.

### 4.3 Reset on all devices (D6, R2)

**Mechanism: reset generations.**
- New merged record `epoch`, key `<course>`, data `{g, at, by}`. Merge = highest `g` wins, on the phone and the server.
- Course-scoped keys include the generation: generation 0 keeps today's keys (`fr|fr.l01.u1.k1`); generation 1 writes `fr~1|fr.l01.u1.k1`; review events store `g`.
- Reading: only records of the current generation count. Older ones are ignored, never deleted.

**What happens on "Reset French on all devices":**
1. The dialog lists what is reset (lessons, challenges, level tests, scenarios, mistakes, vocabulary review history and schedule) and what is kept (**total XP, streak history and current streak, earned achievements**, settings, other courses). It explains that changes made on another phone while it was offline will not count. Confirm by tapping the course name.
2. The phone writes `epoch fr {g: n+1}` and syncs it right away.
   - Offline: the screen shows "Reset waiting to sync". This phone already starts fresh; other devices change when it reaches the server.
3. The server accepts the epoch in the normal sync transaction (one record, merged by max). **Nothing is deleted on the server.** Records from older generations stay stored but are ignored. Purging them later needs a separately approved admin task.
4. Other devices pull the new epoch and switch generation. Their unsynced old-generation changes are ignored.

**Why it is safe:**
- It never touches account records, so XP, streak and achievements cannot change. Achievement *progress counters* (for example "lessons completed") start again for this course, but earned achievements stay.
- It can't reach another course, because the generation is per course.
- Old progress can't come back: stale devices write old-generation keys, which every device ignores.
- No duplicates: review events keep their UUID keys, and the reset adds no events.
- Two devices resetting at the same time both end on the same generation.
- The server API is unchanged, apart from `epoch`, `challenge`, `lesson_run` and `review` in the `Kind` list and the merge rules.

### 4.4 Reset on this phone only (D6, R1)

**Local state (never synced):** a new `meta` row per course, `sync_off:fr = {since, localGen}`. It lives in the device's own table, which sync never sends.

**On "Reset French on this phone only":**
1. The dialog says: this phone's French progress and review history are cleared; **server progress and your other devices are not changed**; this phone stops syncing French until you switch it back on; XP, streak and achievements stay.
2. In one local transaction:
   - Write `sync_off:fr`.
   - **Physically delete** this phone's French records. This is a local delete, **not tombstones**, so nothing is pushed to the server.
   - Clear the French review cache.
3. From now on, sync filters by `RecordScope`:
   - **Push:** French records stay local (still marked dirty), so they never reach the server.
   - **Pull:** French changes from the server are skipped and nothing is stored, so old server progress does not come back.
   - Account records (XP, achievements, settings) keep syncing.
4. The UI shows "French is not syncing on this phone" on the course card and in Settings, with **Turn sync back on**.

**Turning sync back on (documented policy: merge):**
1. A dialog explains: "Your server progress for French comes back and is combined with what you did on this phone: best results are kept, all review answers from both are combined, and the schedule is recalculated from them. This can't be undone."
2. Then:
   - Remove `sync_off:fr`.
   - Do a full pull for French: a one-off pull from cursor 0. Applying remote records is idempotent; non-French records are skipped because they are already stored.
   - Push this phone's French records.
3. Merge rules: progress kinds merge as today (max, OR, latest); review events are a union by UUID (no duplicates, since every event has its own key); one update per day still holds when both histories have the same day; the generation is the higher one.
   - If another device did an all-devices reset meanwhile, this phone's French changes made while sync was off belong to the old generation and are ignored. The dialog warns about this when the server generation is higher.

**Phone-only reset while signed out:** the same local clear; there's no sync to disable.

Tests:
- Nothing course-scoped is pushed or pulled while sync is off.
- Other courses and account records keep syncing.
- Re-enabling merges both histories without duplicates.
- A phone-only reset never writes a tombstone or touches server data. This is checked against the real FastAPI test server.
- An all-devices reset keeps XP, streak and achievements.
- An all-devices reset never changes another course.
- A stale offline device can't resurrect progress.
- Two devices resetting at once end on the same generation.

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
| **1 Hierarchy** | 1a compiler: unit facts, `goals`, CEFR coverage · 1b `LessonPlanner` + challenge ids · 1c `challenge`/`lesson_run` records + server kinds · 1d lesson flow by challenge + resume · 1e Unit overview + path (levels as sections, CEFR as info) | multiple units/lessons/challenges, resume after quit/restart, ids stable, M2 progress identical | Light/dark screenshots approved |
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

## 10. Phase 1 — detailed implementation plan (learning hierarchy)

Scope: hierarchy, unit information, challenge progress and resume, and the CEFR line. **No FSRS, reset or sync-disable code yet** (Phase 2). Phase 1 adds no migration of existing records: existing data is read as it is, and only new record kinds are written.

| WP | Change | Modules / files | Tests | Acceptance |
|---|---|---|---|---|
| **1a** Content facts ✅ `6095091` | Compiler: per-unit `newWords`, `newPhrases`, `grammar` titles, `situations`; per-level `coverage` (§2.5) with a warning on a band mismatch; `goals: [{text, review}]` for **units and levels** (plain strings read as `draft_ai`); `--release` drops drafts; `--report` lists draft goals and writes `docs/CEFR_COVERAGE.md`. Pack format **stays 3**; fields are only added (`new_vocab`, `new_sentences`, `situations`, `outcomes`, `coverage`); the level `goals` string list keeps approved outcomes only, for older apps. **Q3:** `level-02.yaml` `cefr: Pre-A1` → `A1.1` (one line) | `tools/content/compile.py`, `docs/CONTENT_FORMAT.md`, fixtures | Compiler tests on a small fixture course: first-appearance counting, re-used words not counted twice, coverage collapse (A1.1+A1.2 → A1), mismatch warning, release strips unit **and level** drafts, plain-string goals become `draft_ai`, invalid status rejected; real course: no coverage warnings, level 2 id/lessons unchanged | Real course: 19 units with counts; coverage table as in §2.5; no warnings |
| **1b** App model | `Pack.kt` reads the new fields (missing → empty, so older packs still load); release build uses `compile.py --release` packs; `UnitInfo`, `LevelCoverage`, `OutcomeFilter` | `data/Pack.kt`, `data/Models.kt`, new `domain/path/UnitInfo.kt` | Parsing packs with and without the new fields; filter in release vs debug | Old packs still load |
| **1c** Outcome review set | AI-written goals for the 19 units **and** the existing level goals converted to `{text, review: draft_ai}` (text unchanged), as one content commit; `compile.py --report` prints a review sheet (level → units → goals) | `content/fr/i18n/en/structure.yaml` | Compiler validation; release pack contains no goals until approved; debug shows the Draft label | Your review; nothing visible in release until approved |
| **1d** Lesson planner | `LessonPlanner`: lesson kind + items → 3–6 challenges with slug ids (§2.1); uses existing `ExerciseGenerator` per challenge; caps total exercises at today's lesson length + 20 % | new `domain/path/LessonPlanner.kt`, `ExerciseGenerator.kt` (extracted helpers, unchanged output) | Every lesson kind gets ≥ 2 challenges (learn ≥ 3); ids stable and unique; same seed → same plan; exercise count cap; every lesson item is covered | Plans for all 88 lessons pass in a test |
| **1e** Challenge progress | New kinds `challenge` (merged: max `n`/`best`, latest `last`) and `lesson_run` (newer wins, tombstone on completion), in the app **and** in `sync.py` (`Kind`, merge rules) | `data/records/ProgressRepo.kt`, `Merge.kt`, `server/…/api/sync.py`, server tests | Merge rules are the same on both sides; sync round-trip; a completed lesson clears `lesson_run`; existing kinds untouched | Server and Android tests green |
| **1f** Lesson flow + resume | `LessonSession` runs one challenge at a time; challenge intro line and result; save on each challenge completion; "Continue from challenge 3 of 5" on resume (also after an app restart); the `lesson` record, XP and unlocks written exactly as today at the end | `domain/LessonSession.kt`, `ui/lesson/*`, `AppViewModel.kt`, strings | Resume after quit and after process death (store re-opened); plan changed → done ids kept; lesson completion writes the same records as M2 (golden comparison) | Emulator: quit at challenge 3, relaunch, resume |
| **1g** Path and unit screens | Learning path with levels as sections (level number big; "Covers parts of A1" small; CEFR badge removed); unit card with lessons, new words and progress; **Unit overview** before the first lesson (what you'll learn, new words, grammar, goals, situations); lesson overview with its challenges | `ui/learn/Learn.kt`, `ui/home/HomeDashboard.kt`, new `ui/learn/UnitOverview.kt`, strings (localised, plurals) | Compose/unit tests for counts and the filter; HardcodedStringsTest; ThemeContrastTest | Light/dark screenshots (few launches) for your review |
| **1h** Regression | Full M2 lesson via autoplay, level test, scenarios, sync with the test server, pseudo-locales, clean checkout build | `tools/qa/*` | All unit, server and lint checks | Phase 1 report |

Order: 1a → 1b → (1c ‖ 1d) → 1e → 1f → 1g → 1h. One commit per WP.

## 11. Migration risks (Phase 1, and what is deferred)

| Risk | Phase 1 handling |
|---|---|
| Existing lesson ids or progress changing | No id changes. `lesson`, `level_test`, `xp`, `achievement` and `scenario` are written exactly as in M2; a golden test compares the records written by an M2 lesson run with a Phase 1 run |
| Lessons finished before the update | No `challenge` records needed: a lesson with a `lesson` record counts as fully done |
| Older app version on another device | Doesn't know `challenge`/`lesson_run`; the server stores them, and the old app receives and ignores unknown kinds. **To verify in 1e** with a test against `RecordSync.applyRemote` (it stores any kind; the UI reads only known kinds) |
| Server rejecting new kinds before it is updated | Server update (1e) deployed before the app uses the kinds; the app keeps unsynced records dirty until accepted |
| Pack format change | Not changed: format stays 3, fields added only (an installed app rejects any other format number). Old apps ignore the new fields; their level goals list is empty until goals are approved (Q1, intended) |
| Longer lessons | Exercise cap (1d) |
| Draft outcomes leaking to release | Compiler release mode + app filter + packaged-asset check. **Visible change:** release builds lose the level goals section until you approve the goals (Q1, intended) |
| SQLite schema | **Unchanged in Phase 1.** The `review_card` cache table (db v2, additive `CREATE TABLE`) comes in Phase 2 |
| Deferred to Phase 2 (with their own approval) | SM-2 → FSRS seed migration (§4.1), reset generations (§4.3), sync-disable (§4.4). None of them deletes or rewrites existing records |

## 12. Decision index

| Decision | Where specified |
|---|---|
| D1 Kami B | §7 |
| D2 own FSRS, D3 90 % | §3.1–3.3 |
| D4 ratings, one per day · **R4** multiple choice = Hard | §3.4 |
| D5 mastery · **R3** Strong ≥ 21 d, Mastered ≥ 90 d + 3 typed days | §3.5 |
| D6 resets · **R1** phone-only + sync-disable · **R2** keep XP/streak/achievements | §4.2–4.4 |
| D7 challenge progress | §2.2, WP 1e–1f |
| D8 · **R5** draft outcomes in debug only | §2.3–2.4 |
| D9 word-level pronunciation | §6 |
| D10 stories | §6 |
| D11 · **R6** levels as sections, content-based CEFR line | §2, §2.5 |
| D12 daily planner | §5.4 |

### Clarifications (approved 2026-11-28)

| # | Decision | Where |
|---|---|---|
| Q1 | Existing level goals get Draft/Reviewed/Published states, all start as `draft_ai`, are reviewed with unit outcomes in 1c, and are hidden in release until approved | §2.4, WP 1a/1c |
| Q2 | Missing accents: accepted and rated Hard, but never a typed recall day for Mastered; only exact, correctly accented answers count; the same rule for every language with diacritics | §3.5, Phase 2 (rating map + mastery tests) |
| Q3 | Level 2 CEFR label → A1.1, one line in 1a; id, lessons and progress unchanged | §2.5, WP 1a |
