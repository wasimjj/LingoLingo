# Sparks economy: boost extensions and timed bonus runs (proposal)

Status: **approved by the owner on 2026-12-08 and built (not committed).** No real money anywhere. Normal course
progression (lessons, level tests, reviews, conversations) never costs Sparks, and bonus runs stay optional.

## Approved prices (2026-12-08)

| Item | Price | Limit |
|---|---|---|
| Boost extension | +10 min for 15 Sparks, +20 min for 25 Sparks | +40 min per boost; only the running boost, with at least 1 min left |
| Timed bonus run entry | free | rewards only for the first 3 runs a day (unchanged), so free runs cannot be farmed |
| Bonus run extra time | +30 s for 5 Sparks, +60 s for 8 Sparks | +90 s per run, offered with 10 s left |

Code: `Sparks.EXTEND`, `EXTEND_MAX_MIN`, `EXTRA_TIME`, `EXTRA_TIME_MAX_S` and `Boosts.canExtend` (domain/Economy.kt);
extensions are append-only `boost_ext` records (ProgressRepo.extendBoost, server sync kind `boost_ext`, 10 or 20 min only).
Tests: EconomyTest (limits, replay with bought minutes, "prices cannot be farmed").

### Balance check against realistic earnings

Weekly earnings with free bonus runs (rates above; new learner: 10-min goal, 1 lesson and 1 run a day; active learner:
30-min goal, 3 lessons and 3 runs a day):

| Learner | Earns a week |
|---|---|
| New | ≈ 195 (≈ 132 without bonus runs) |
| Active, during the course | ≈ 644 |
| Active, after the 88 lessons | ≈ 470 |

| Scenario | Spends a week | Earns | Left |
|---|---|---|---|
| New, light: one +20 min extension, +30 s in 2 runs | 35 | 195 | +160 |
| New, heavy: +40 min on the goal boost every day | 350 | 195 | not affordable (3 to 4 days a week at most) |
| Active, typical: +20 min a day, +60 s in 1 run a day | 231 | 644 | +413 |
| Active, heavy: +40 min on every boost, +90 s in every run | ≈ 773 | 644 | −129 (cannot be kept up) |

- Buying time never pays back in Sparks: +90 s costs 13, a run pays at most 15, and the extra time adds about 2 to 3.
- Nobody can extend every boost to the maximum for long; a new learner can afford an occasional extension.
- Free entry makes bonus runs the largest Sparks source for active learners (up to 45 a day). That stays safe only while
  rewards stop after 3 runs a day.
- Active learners keep a surplus of about 400 a week in typical use. Not harmful, but Sparks lose meaning unless more
  things to spend them on are added later.

## What exists today (code as of 2026-12-07)

**Earning Sparks** (domain/Economy.kt, AppViewModel.record)

| Source | Sparks | Limit |
|---|---|---|
| First completion of a lesson | 5, +2 if 100% | once per lesson |
| Unit finished | 15 | once per unit |
| Level test passed | 50 | once per level |
| Three perfect lessons in a row | 10 (+ a 3× boost for 60 min) | each run of three |
| Daily goal reached | 5 / 10 / 15 / 20 / 25 / 30 for a 5 / 10 / 15 / 20 / 30 / 45-minute goal (+ a 3× boost for 120 min) | once a day |
| Review or mistake session | 1 | 3 a day |
| Bonus run | 5 + 1 per 3 right answers, at most 15 | first 3 runs a day |
| Achievements | 10 / 25 / 50 (bronze / silver / gold) | once each, 16 achievements |
| Streak of 7 / 30 / 100 days | 20 / 50 / 100 | once each |

**Spending Sparks:** streak freeze 50, level colour theme 30, extra bonus run 20, bonus-run extra time 10 then 20.

**Boosts:** goal 3× for 120 min; perfect run 3× for 60 min; notification offers 2× for 60 min (3 in 4) or 3× for 30 min
(1 in 4), at most 2 a week, claimed within 24 h. One boost runs at a time, never above 3×; a stronger one pauses a weaker
one; waiting boosts are kept for 7 days and never dropped.

**Already active without approval:** timed bonus runs and their prices (1 free run a day, 20 Sparks per extra run, extra time
10 and 20 Sparks for +30 s each, 90 s timer at levels 1–2 and 120 s from level 3) shipped in commit d89a483 (Track C).
They are live in the app today. Decision needed: keep them live while you review the numbers below, or switch the bonus
run off until approved.

## What a learner earns

The course today has 88 lessons in 18 units over 5 levels (stage 1).

**New learner** (10-minute goal, 1 new lesson a day, 1 lesson in 3 perfect, 1 review a day)

| | Week 1 | Week 2 onward |
|---|---|---|
| Lessons: 7 × 5, + 2 or 3 perfect × 2 | 40 | 40 |
| Daily goal: 7 × 10 | 70 | 70 |
| Reviews: 7 × 1 | 7 | 7 |
| Units finished (about 1 a week) | 15 | 15 |
| Achievements (first lesson, first perfect, first checkpoint 10 each; 3-day streak 10; 7-day streak 25) | 65 | 0–10 |
| 7-day streak reward | 20 | 0 |
| **Total** | **≈ 217** | **≈ 132–142** |

**Active learner** (30-minute goal, 3 new lessons a day, 2 in 3 perfect, 1 bonus run, 3 reviews a day)

| | Per day | Per week |
|---|---|---|
| Lessons: 3 × 5 + 2 perfect × 2 | 19 | 133 |
| Perfect runs (about one every second day × 10) | 5 | 35 |
| Daily goal (30 min) | 25 | 175 |
| Bonus run (about 15 right answers) | 10 | 70 |
| Reviews | 3 | 21 |
| Units (about 3 a week) and level tests (about 1 every 2 weeks) | | 45 + 25 |
| **Total** | | **≈ 504** |

An active learner finishes today's 88 lessons in about a month, so the steady state after that is the goal, reviews and
bonus runs: about 330 a week.

## A. Boost extensions (proposal)

| Rule | Proposal |
|---|---|
| What can be extended | only the boost running now, 2× or 3×, with at least 1 minute left; not a waiting boost, not an expired one |
| Options | +10 min for **15 Sparks**, +20 min for **25 Sparks** (the numbers you suggested) |
| Most per boost | **+40 min** (so a 2-hour goal boost can last at most 2 h 40) |
| Most per day | **+40 min** across all boosts, so an active learner cannot extend every boost every day |
| Same price for 2× and 3× | yes: one simple price list. Alternative: 3× costs 20 / 30 |
| Confirmation | shows the multiplier, time left, price and the new end time; Sparks are taken only when the extension is saved |
| Repeated taps | the button is disabled while a purchase is saved; one purchase per tap |

**What an extension is worth.** In 20 minutes an active learner finishes 1–2 lessons, about 35–70 XP. At 3× that is 70–140
extra XP for 25 Sparks. XP unlocks nothing (there is no leaderboard yet), so an extension can never buy progress.

**Affordability**

| | New learner (≈ 135/week) | Active learner (≈ 500/week) |
|---|---|---|
| One +20 min a week | 25 = 19% of a week | 25 = 5% |
| The daily maximum (+40 min, 50 Sparks) every day | not affordable (350/week) | 350 = 70% of a week |
| Weeks of saving for one +20 min | under 2 days | under half a day |

A new learner can afford an extension now and then without grinding; an active one can extend most days but the daily cap
keeps it from becoming a permanent multiplier, and it takes Sparks away from freezes and themes, which keeps Sparks from
piling up.

## B. Timed bonus runs (proposal)

A bonus run asks up to 30 questions about finished units (words and sentences due for review first) against a clock.
Optional, never required, never blocks the course.

| Rule | Today | Proposal |
|---|---|---|
| Entry | first run each day free, then 20 Sparks | keep: first run free, then **20 Sparks** |
| Runs with rewards | first 3 a day | keep 3; from the 4th run, **free and without rewards** (today it still costs 20 and earns nothing, which feels unfair) |
| Extra time | +30 s for 10, then +30 s for 20, at most 2, offered with 10 s left | keep |
| XP reward | 10 + 1 per right answer, at most 30 (boost applies) | keep |
| Sparks reward | 5 + 1 per 3 right answers, at most 15 | keep |

**Time limit and difficulty by level** (today: 90 s at levels 1–2, 120 s from level 3, every exercise kind mixed)

| Course level | Time | Question kinds |
|---|---|---|
| 1–2 | 90 s | word meaning, pictures, pairs |
| 3–5 | 120 s | + build the sentence, crosswords |
| 6–10 | 150 s | + fill the gap, listening |
| 11 and up | 180 s | + typing |

**Example runs**

| | New learner, level 1, 12 right | Active learner, level 4, 24 right, 3× boost |
|---|---|---|
| Entry | free (first of the day) | free; a 2nd run would cost 20 |
| XP | 10 + 12 = 22 | (10 + 24 → capped 30) × 3 = 90 |
| Sparks | 5 + 4 = 9 | 5 + 8 = 13 |
| Bought time | none | +30 s for 10 |
| Net Sparks | +9 | +3 |

A paid run can earn at most 15 Sparks for a 20-Spark entry, so runs cannot be farmed for Sparks; the free daily run is the
reward. Lessons, level tests and reviews stay free, so the course never depends on Sparks.

## Decisions needed

1. Boost extension prices and limits (A): approve, change, or reject.
2. Bonus runs (B): approve the numbers, and whether runs 4+ become free practice without rewards.
3. Whether the bonus runs already live in the app stay on until then.
