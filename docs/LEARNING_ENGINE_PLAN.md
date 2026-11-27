# Learning engine plan (M4): learning path, word-level SRS, challenges

Status: **plan for owner approval. No code yet.** Written 2026-11-27 after auditing M2/M3.

Product principle: optimise for what learners can remember, understand and use, not for lessons completed.

---

## 1. Architecture audit: what exists and what is reused

| Area | What exists today | Reuse |
|---|---|---|
| Hierarchy | `Course → Level (fr.l01) → Unit (fr.l01.u1) → Lesson (fr.l01.u1.k1)` in `content/fr/levels/*.yaml`; 5 levels, 19 units, 88 lessons | **Keep every id.** Learning Path = course + enrollment; Levels stay as path sections; Unit and Lesson unchanged; Challenge is new, below Lesson |
| Content | ~222 vocab and ~172 sentences (French only) + English overlay (gloss, tr, usage, unit title/description/tip, level goals); `review: draft_ai…published` flag; scenarios; grammar | Unit facts (lesson count, new words) computed from this content; unit outcomes need one new overlay field |
| Exercises | `Exercise` sealed interface (`domain/Exercises.kt`): PictureSelect, SelectTranslation, Speak, MatchPairs, word-bank Translate, WriteTranslation, ListenTap, FillBlank. Each lists the `ItemRef`s it tests. `ExerciseGenerator` builds them per lesson kind | Become the first challenge *formats*; add a recall-strength tag to each |
| Session/grading | `LessonSession`: first-try accuracy, requeue on mistake, `missed`/`mastered` item sets; `AnswerChecker` with accent/typo tolerance | Kept; it will emit per-item outcomes instead of only two sets |
| SRS | `domain/Srs.kt`: SM-2 style (ease, interval, reps, lapses, due), one **`srs` record per item, last-writer-wins**. Applied once per session per item. "Learned" = reps ≥ 2. Daily review = due items, max 15 | Replaced behind an interface; old records migrated, never deleted |
| Progress storage | `RecordStore` (plain SQLite, one `record` table: kind, key, JSON, tombstone, ts, dirty); `ProgressRepo` typed access; totals derived, never stored | Same store; new record kinds only, **no table migration needed** |
| Sync | `RecordSync` ↔ `server/api/sync.py`: per-record changes, cursor pull, tombstones, merged kinds (max/OR), append-only `xp` with UUID keys (duplicates ignored) | Review history uses the proven append-only pattern |
| UI | Home dashboard, Learn path, Lesson, Result, Vocab bank (shows SRS card), Scenarios, Tutor, Me; M3 design system + characters | Restyled/extended in Phase B, not rewritten |

### Gaps found (relevant to the new requirements)

1. **Two devices reviewing offline lose reviews.** `srs` is one snapshot per item; the newer write replaces the other device's review.
2. **One session = one SRS update**, with grade derived only from "first try / eventually / missed". A single correct multiple-choice answer schedules the item like a typed answer.
3. **Reset can resurrect.** `resetProgress()` signs out and clears the phone only; the server keeps the records, so signing in again brings them back.
4. Units have no outcomes, word counts or time estimates; no challenge level between lesson and exercise.
5. No crossword, spelling-from-meaning, story or listening-in-context formats. Speech feedback is recogniser text only (no phoneme data).

---

## 2. Unit → Lesson → Challenge model

```
LearningPath   = (course "fr", explanation language "en", start level)   ← existing enrollment record
  Section      = Level fr.l01 … (CEFR band, level test)                  ← existing, unchanged ids
    Unit       fr.l01.u1                                                  ← existing
      Lesson   fr.l01.u1.k1                                               ← existing
        Challenge fr.l01.u1.k1.c1 …                                       ← NEW (derived ids)
          Exercise (generated at runtime)                                 ← existing types + new ones
```

**Unit facts (computed, never typed by hand)** — by the content compiler, stored in the pack:

| Field | Source |
|---|---|
| lessons | count of lessons in the unit |
| newWords | vocab ids whose **first** appearance in course order is in this unit (re-used words are not counted twice) |
| newPhrases | same for sentences |
| situations | scenarios with `unlock_level` of the level and shared vocab; grammar topic titles |
| estimatedMinutes | **hidden until measured.** Phase F computes it from real session durations (median per challenge format). Until then the UI shows nothing rather than a guess |
| outcomes | NEW overlay field `goals` on units (list of can-do statements, e.g. "Order bread and ask the price"). Written with AI help → `draft_ai`, shown only after review, or marked draft in debug |

**Challenge** = one objective inside a lesson, 3–8 exercises, with its own instruction line and result.

```kotlin
data class ChallengeSpec(val id: String, val format: ChallengeFormat, val objective: Objective, val items: List<String>)
enum class Objective { DISCOVER, UNDERSTAND, RECOGNISE, RECALL, SPELL, LISTEN, USE_IN_CONTEXT, CONVERSE, RETRIEVE }
```

- Default: a `LessonPlanner` derives challenges from the lesson kind and items (e.g. learn lesson → Discover → Understand examples → Match → Spell → Listen → Short retrieval). Deterministic ids `<lessonId>.c<n>`.
- Optional later: authored `challenges:` list in level YAML overrides the default plan (compiler-validated).
- Planner also mixes in due review items of the same unit (retrieval) and skips formats the learner has seen too often.
- **Lesson completion stays the existing `lesson` record** (merged max/OR), so all M2 progress, stars and unlocks keep working. Mid-lesson resume: optional `challenge` record (merged, max) — decision D7.

---

## 3. Word-level SRS

### Evaluation: FSRS

| Question | Finding |
|---|---|
| What it is | Free Spaced Repetition Scheduler, open-source (open-spaced-repetition org), used by Anki. Models each item with **difficulty, stability, retrievability**; schedules the next review when predicted recall falls to a *desired retention* (e.g. 90 %) |
| Licence | Reference implementations are **MIT** (py-fsrs, java-fsrs on Maven Central, older Kotlin android-fsrs). One third-party Kotlin library (fsrskt) is **GPL-3 — not to be used** |
| Maintained Kotlin library | android-fsrs is FSRS v4 and last updated 2023; a newer community FSRS-6 Kotlin port exists but its licence/maintenance is unverified |
| Suitability | Good: works offline, deterministic, tiny (≈150 lines), language-agnostic, reviews from any exercise map to its four ratings (Again/Hard/Good/Easy). Default parameters fit the average learner; per-learner optimisation needs a few hundred reviews and is a later, optional step |

**Recommendation:** port FSRS-6 scheduling into a pure-Kotlin `FsrsScheduler` (MIT, with attribution in `THIRD_PARTY_NOTICES`), no new dependency, and verify it against **golden test vectors produced with py-fsrs on the dev machine** (free, dev-only, `server/.venv`). If the port proves unreliable, the fallback is java-fsrs (MIT) as a dependency. SM-2 stays available as `Sm2Scheduler` for comparison and rollback.

```kotlin
interface Scheduler {
    val id: String                                    // "fsrs6", "sm2" — stored on every review event
    fun initial(item: String): MemoryState
    fun next(state: MemoryState, rating: Rating, at: Instant): MemoryState
    fun retrievability(state: MemoryState, at: Instant): Double
}
```

### Data model

**Source of truth = append-only review events**, same proven pattern as XP (UUID key, first write wins, duplicates ignored on server and phone):

```
kind "review", key <uuid>
{ course, item: "fr.v.bonjour", at: <ms>, day: "2026-11-27",
  rating: again|hard|good|easy, evidence: recognition|recall|production|listening|speaking,
  format: "spell", dir: "native→target", firstTry: true, hints: 0, ms: 4200,
  source: lesson|review|test|story|scenario|migrated, sched: "fsrs6" }
```

**Card state is derived** by replaying an item's events in (at, key) order — identical on every device, nothing to conflict. A local, non-synced cache table holds the replay result (rebuilt any time):

| Tracked (per learner × item) | From |
|---|---|
| first learned, last reviewed, next due, interval | replay |
| difficulty, stability, retrievability | FSRS state |
| consecutive successes, total successes/failures (lapses) | replay |
| recent formats and results (last 5) | events |
| status: `new · learning · review · relearning · mastered · suspended` | replay + mastery rule |

**Mastered** requires all of: stability ≥ 21 days, ≥ 3 successful reviews on different days, and ≥ 1 successful **production** recall (typed, spelled or spoken). Seeing or selecting a word never masters it.

### Rating from exercise evidence (no self-grading)

| Evidence | Wrong | Correct after retry/hint | Correct first try |
|---|---|---|---|
| Recognition (MCQ, matching, picture) | Again | Hard | **Hard** for cards still learning, Good otherwise (cannot grow the interval like production) |
| Recall / production (spell, type, fill blank, crossword) | Again | Hard | Good (Easy only if fast *and* stability already high) |
| Listening / speaking | Again | Hard | Good — but speech-recogniser failures are logged as `ungraded`, never Again |

- At most **one scheduling review per item per day**; extra same-day results are stored (for history and analytics) but marked `sameDay`, so a 7-exercise lesson cannot push a word weeks ahead.
- New words: first event `learning` → early reviews after ~1 day and ~3 days (FSRS short-term steps), then FSRS intervals.
- Completing a unit **does not** change any card.

### Review queue

`ReviewQueue.build(cards, now, budget)`:
1. Priority = lowest current retrievability first (overdue *and* at-risk), with lapses as tie-break; leeches (≥ 6 lapses) flagged for a different explanation instead of endless drilling.
2. Interleave formats: never the same format three times in a row; choose formats by card status (new → recognition, learning → recall, review → production/context).
3. Size from the learner's time budget; the dashboard shows "N words due".
4. "Why is this back?" line per item from its last event: *missed 2 days ago*, *scheduled: memory fading (≈85 %)*, *new word, first check*.

### Sync, reset and multi-device

- Events never conflict (unique keys); replay makes both devices agree.
- **Reset that sticks:** new merged record `kind "epoch", key <course>`, `{since: <ms>}` (max-merge). Replay ignores events before `since`. Reset writes the epoch and syncs it *before* signing out (or offers "reset on this phone only"). Deleted history can therefore never be resurrected by another device or a later sign-in. Same fix extends to lesson/XP reset (decision D6).
- Server: add `review` (append-only) and `epoch` (merged max) to `Kind`; mirror the merge rule in `sync.py` and `Merge.kt`; size/rate limits; no server-side scheduling needed.
- Volume: ~20–100 events/day; JSON rows ≈ 250 B → fine for SQLite and the existing paged sync. Old events can later be compacted into a signed snapshot if needed.

---

## 4. Migration without data loss

| Existing data | Migration |
|---|---|
| `srs` records (SM-2) | Left **untouched** (read-only, allows rollback). On first launch with the new engine, each card produces one seed event `source: migrated` with a **deterministic key** `mig|<course>|<item>` (two devices migrating create the same key → no duplicate). FSRS state seeded from it: stability ≈ current interval, difficulty from ease, lapses carried over, due date kept |
| `mistake` records | Kept as they are (notebook). Mistakes from now on also produce Again events |
| `lesson`, `level_test`, `xp`, `achievement`, `scenario` | Unchanged. Unlocks, stars, streaks and level tests behave exactly as now |
| Content ids | Unchanged. New: optional unit `goals` in overlays, computed unit facts in packs (pack format 3 → 4, app still reads 3) |
| Guard | Migration is idempotent and versioned (`pref "engine"`); unit tests replay an M2 store snapshot and compare every lesson/XP/streak value before and after |

---

## 5. Challenge framework

```kotlin
interface ChallengeFormat {
    val id: String                        // "match", "spell", "crossword", "listen-select", "complete", "story"…
    val evidence: Evidence                // what a correct answer proves
    val minItems: Int
    fun canBuild(items: List<ContentItem>, ctx: LearnerContext): Boolean   // e.g. audio available, level allowed
    fun build(items: List<ContentItem>, ctx: LearnerContext, rnd: Random): List<Exercise>
}
// Every Exercise reports per-item outcomes: ItemOutcome(item, correct, firstTry, hintsUsed, ms, evidence)
```

- A **registry** of formats; adding a format = one class + one Compose view + tests. Existing 8 exercise types are wrapped first.
- Feedback rule for all formats: on a wrong answer, show a hint (first letter, gloss, audio, example) and let the learner try again; the answer is revealed only after the second miss or on request.
- **Crossword**: generator places 5–10 due/learned words on a small grid (deterministic seed, validated: every word crosses another, no accidental words, fits 8×8 on phone). Clues from **verified** content only: gloss, or the item's example sentence with a blank (target-language clues from A2 on). Letter-reveal hint costs a "Hard". Accent-tolerant checking.
- **Spelling**: from audio or meaning, typed with accent keyboard; grows in share as level rises.
- **Listening selection**: TTS sentence, choose meaning or missing word, slow replay.
- **Sentence completion**: example sentence with blank, choose then (later) type.
- **Stories/audio stories**: Phase E (see below). **Pronunciation**: Android speech recogniser gives words, not phonemes, so feedback stays word-level and is labelled so. Phoneme-level scoring only after a free, local, tested engine is found (decision D9).
- Every result is tagged verified course content vs AI-generated (`source` + `review` flag) so AI material never silently feeds mastery.

---

## 6. Phased plan

Each phase: inspect → explain → implement in small commits → unit tests, server tests, lint → emulator journey → light/dark screenshots (few, to spare the emulator) → roadmap/docs.

| Phase | Work packages (one commit each) | Depends on | Tests | Acceptance |
|---|---|---|---|---|
| **A** Characters | A1 Kami Concept B moved to `ui/characters` with final look; side-by-side with five humans, light/dark + short preview **for approval**. A2 human expressions/poses (listen, talk, think, celebrate). A3 Kami library (idle, wave, think, cheer + 4 moods). A4 swap app usages | Owner approves A1 before A2–A4 | RigTest (loops, limits), Reduce Motion stills, screenshot sanity | Owner sign-off; no frame jumps; 24 dp legible; Reduce Motion static |
| **B** Path & UI | B1 compiler: unit facts + `goals` overlay field + pack v4. B2 app model `UnitInfo`, `LessonPlanner` (challenges). B3 Learning path + Unit overview screens. B4 Lesson overview (challenge list). B5 Home dashboard "what next" | A done (characters on screens) | Compiler tests (counts on fixture course), planner tests, M2 regression (all progress identical) | Counts match content; old progress unchanged; screenshots approved |
| **C** SRS foundation | C1 `Scheduler` + `FsrsScheduler` + golden vectors from py-fsrs. C2 review events, replay, cache, mastery rule. C3 migration from SM-2. C4 server kinds `review`/`epoch` + Alembic-free (no schema change) tests. C5 reset epoch | B2 (item ids per challenge) | Scheduling (good/again/repeated/overdue), same-day rule, two-device offline merge, duplicate push, reset non-resurrection, migration equality | All tests green; no UI change except due counts |
| **D** Review engine & formats | D1 `ChallengeFormat` registry wrapping current types + per-item outcomes. D2 spelling, listening selection, sentence completion. D3 crossword generator/validator + view. D4 Daily review session + "why it's back" | C | Format unit tests, crossword validity property tests, outcome→rating tests, emulator journey | Every exercise writes correct review events; crossword never shows invalid grids |
| **E** Stories & context | E1 story content format (source, licence, CEFR, `draft_ai`), compiler checks. E2 story reader with highlighted words + "add to vocabulary". E3 audio stories via TTS + transcript. E4 conversation practice from course vocab, AI corrections labelled | D | Validator tests (licence required, level ≤ learner), reader tests | Only licensed, level-appropriate stories; added words enter SRS as `new` |
| **F** Progress & adaptive day | F1 `DailyPlanner` (reviews first; new words 0–8 by review load and time budget). F2 retention progress (words remembered, at risk, mastered, per unit). F3 session-duration measurement → unit time estimates. F4 summary screen | C, D | Planner tests (heavy backlog → no new words), metric tests | Dashboard says the next action; XP/streak kept but secondary |

Not started in any phase without approval: Urdu course content, paid services, phoneme scoring.

---

## 7. Decisions for the owner

| # | Decision | Recommendation |
|---|---|---|
| D1 | Approve Kami Concept B (Big-Eyed Buddy) as the base, keeping chameleon cues (curled tail, casque hint, colour shift) | Yes |
| D2 | FSRS-6 ported in-house (MIT, tested against py-fsrs) vs java-fsrs dependency | In-house port |
| D3 | Desired retention | 90 % (fewer reviews: 85 %) |
| D4 | Rating rules in §3 (recognition can't push intervals like production; one scheduling review per item per day) | Approve as written |
| D5 | Mastery rule (stability ≥ 21 d, 3 successes on different days, ≥ 1 production) | Approve |
| D6 | Reset: synced "epoch" so reset applies on all devices, plus a "this phone only" option | Yes, including lessons/XP |
| D7 | Save progress per challenge (resume mid-lesson) | Yes, small merged record |
| D8 | Unit outcomes written with AI help as `draft_ai` for owner review; time estimate hidden until measured | Yes |
| D9 | Pronunciation: word-level feedback only for now; research free local phoneme engines later | Yes |
| D10 | Stories: start with adapted, self-written (`draft_ai`→reviewed) stories; authentic material only with a compatible licence (e.g. CC BY) recorded per story | Yes |
| D11 | Keep "Level" visible as path sections (with CEFR), Units as the main cards | Yes |
| D12 | New-word budget per day (default 5–8, 0 when > 40 reviews due) and a daily time setting (5/10/15/20 min) | Yes |
