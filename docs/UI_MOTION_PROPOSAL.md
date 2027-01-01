# Motion and rewards: audit and proposed direction (Stage A)

Status: **for owner review**. Nothing in the app has changed yet.
Screenshots: `qa-evidence/ui-audit/` (QA app on the Doogee phone, Level 6 lesson 1 played from start to finish; QA data restored afterwards, database checksum identical).

Scope rule for everything below: presentation only. XP, Sparks, goal, streak, completion, accuracy, FSRS and progress records stay exactly as they are. The reward pages already only display a saved summary (`ResultScreen` awards nothing), and every proposal keeps it that way.

---

## 1. What already works and stays

| Already in the app | Where |
|---|---|
| Reduce motion follows both the app setting and Android's "Remove animations" | `theme/Soft.kt` |
| Reward sequence of separate pages, each celebrated once (rotation-safe) | `lesson/ResultScreen.kt` |
| Approved Sparks flight into the top-bar balance | `home/SparksArrival.kt` |
| Approved fire → streak days sequence, TalkBack holds the fire | `ResultScreen.kt` `FirePage` |
| Next lesson part starts by itself after 5 s, stops on touch, TalkBack or app in background | `ResultScreen.kt` |
| "Next lesson: …" button on the last reward page | `ResultScreen.kt` |
| Progress bars and rings glide without recomposing | `soft/SoftComponents.kt` |
| Haptics only for rewards, behind a setting | `components/Celebrate.kt` |
| Confetti scaled to the result (none for a weak result) | `ResultScreen.kt` `confetti()` |
| Kami with idle, wave and cheer loops; six human characters drawn with 7 expressions | `characters/Buddy.kt`, `Stickman.kt` |

The foundation is good. The gaps are inside the lesson, in how long the ending takes, and in a few places that feel flat or contradict themselves.

## 2. Audit: what needs work, by impact

### High

1. **The ending takes too many taps.** One ordinary lesson ended with five pages and four taps before "Next lesson" appeared: Result → Sparks → Fire → Streak → Milestones (`06`–`10`). Sparks are announced twice (Result page and Sparks page).
2. **Questions swap with no transition.** The next exercise replaces the previous one in a single frame, and the feedback panel pops in. The lesson is the screen people spend most time on, and it is the least animated.
3. **Mixed signal on matching pairs** (`05`): one mistake gives a red ✗ panel headed "All matched!". That is a bug, not just style.
4. **No reactions during the lesson.** The narrator's face is always HAPPY, Kami appears only on a retry hint, and a correct answer is a small green strip (`04`). The 3-in-a-row combo is plain grey text.
5. **Home doesn't bring the next lesson into focus after a lesson.** Home keeps its old scroll position, and on first open it scrolls to the level header, not the current lesson. Deep in a level, the current lesson sits under the Continue button. The finished lesson's marker changes with no animation, and so does a newly opened lesson or level.

### Medium

6. **The Result page is crowded** (`06`): XP, Sparks, perfect-run dots, accuracy and time, mistakes, and two buttons, all competing.
7. **The Sparks numbers disagree mid-flight** (`07`): the text says "You have 723" while the chip is still counting up from 644.
8. **Achievements all look the same** (`10`): the same purple star whatever the badge. The bronze, silver and gold tiers exist in the data but aren't shown, and there's no unlock moment.
9. **Every screen change is the same 250 ms cross-fade**, so opening, going back and switching tabs all feel identical. Opening a lesson doesn't feel connected to the row you tapped.
10. **The streak page flame is dull brown** (`09`, amber text colour) right after the bright orange fire. On the fire page, the title fades with the flame, so it is grey at most moments (`08`).
11. **Reaching the daily goal** only moves a ring from 80% to 100%.

### Low

12. Motion timings are written as numbers in about 40 places (`tween(220)`, `tween(420)`, `tween(700)`…). `Motion` has four durations and no easing values, so screens drift apart.
13. Confetti on the streak page draws over the Continue button (`09`).
14. The Result page says "See 12 mistakes" but "Practise 11 mistakes". The number may be right (one item can't be practised), but it reads like an error.

## 3. Proposed motion system (Stage B)

One file, `ui/theme/Motion.kt`, extending the existing `Motion` object:

| Token | Value | Used for |
|---|---|---|
| `QUICK` | 120 ms | press, selection, small state changes |
| `STANDARD` | 240 ms | exercise swap, panels, tab fade |
| `EMPHASIS` | 360 ms | screen push/pop, card expand, unlock |
| `REWARD` | 600–900 ms | count-ups, ring fills, badge reveal |
| Easing | emphasised decelerate (enter), accelerate (exit), one spring (damping .7) for pops | everywhere |

Shared pieces, each honouring reduce motion (they become instant swaps, with no movement):

- `ExerciseSwap`: the next question slides in from the end side (RTL-aware), and the old one fades and slides out. Input is locked during the 240 ms swap, so no answer can be submitted twice.
- `PanelReveal`: the feedback panel rises from the bottom, and the result replaces the Check button in place.
- `CountUp`: one number animation for XP, Sparks, streak and goal (already three separate copies today).
- `PopIn`: a spring-scale entry for badges, markers and the combo chip.
- `UnlockMorph`: lock → number → check on step markers, with a short glow.
- `Reaction`: one entry point, `react(event)`. It picks a character, an expression and a motion (section 6).
- Navigation: horizontal slide for push and back, a fade for tab switches, and fade + scale-up for starting a session. True shared-element expansion from the tapped row is possible with Compose's shared transitions, but it is the riskiest item (see section 9). I'd start with a slide and scale from the row's direction, and add shared elements only if you want more after seeing it.

## 4. Lesson screen (Stage C)

- The active exercise stays the only big thing. The step count and part label already sit in one muted line; the combo becomes a small warm chip with a pop at 3, 5 and 10. At 5 and 10 in a row, Kami pops in from the bottom edge for about 1 s, then leaves (not after every answer).
- **Correct:** the panel rises in green with a short check-draw. The narrator's face changes to HAPPY with a nod, and the progress bar glides forward with a light glow at its tip.
- **Wrong:** a gentle 2-step side shake of the answer area (no red flash). The panel rises with the correct answer, and the narrator's face changes to ENCOURAGING. The wording stays kind; there is no sad face.
- **Matching pairs:** a matched pair pops and settles into a "done" style instead of turning flat grey, and a wrong pair shakes once. With one mistake the final panel is neutral, warm in colour, and says e.g. "All matched · 1 pair to practise".
- Lesson parts: the existing segmented bar fills its current segment as now, and the finished segment gets a short fill and glow.

## 5. Lesson end and moving forward (Stage C)

Target flow for a whole lesson (rules unchanged, only the presentation):

1. The final answer's feedback → Continue.
2. **Result** (one page): Kami reacts, "Lesson complete", and XP counts up into a small XP bar that shows the next milestone. The perfect-run dots and the accuracy and time card sit below; mistakes stay folded. Sparks are **not** shown here any more, because the Sparks page announces them.
3. **Sparks** page, approved sequence unchanged. Its "You have N" line counts along with the chip, then Continue.
4. **Fire → streak days**, unchanged, the first time each day.
5. Goal reached and new achievements become **cards on one final page** (no separate pages), each popping in one after another.
6. The final page centres a **Next lesson card**: the lesson's title, its unit, a small "Lesson 2 of 4" marker and the button "Start". Under it are "Back to path" and "Later".
   - It never starts by itself after a whole lesson (only lesson parts keep the existing 5 s countdown).
   - With TalkBack, focus goes to the card's title.
7. "Later" or "Back to path": Home scrolls so that the current lesson is **in the middle of the screen**, the finished lesson's marker morphs to a check, and the next one gets a short highlight pulse.

The ordinary lesson above goes from 5 pages and 4 taps to 4 pages (2 on days without a streak or Sparks), with the next step centred on the last one.

**Last lesson of a level:** the existing level sequence (Level → XP → Sparks → Course) stays. Its last page shows the next level's marker morphing from lock to number, and the button "Start Level N" leads to Home centred on the new level's first lesson.

## 6. Characters (Stage D)

A small reaction table, not one-off animations per screen:

| Event | Who | Reaction |
|---|---|---|
| Correct answer | the narrator (Tina, Sarah, James, David, Lucas) | HAPPY + nod, on the face already shown |
| Wrong answer | the narrator | ENCOURAGING, no motion |
| 5 / 10 in a row | Kami | pops in, CHEER, about 1 s |
| Lesson complete | Kami | CHEER (WAVE for a weak result, as now) |
| Perfect lesson, unit, level, milestone | Kami, bigger | CHEER + confetti (existing amounts) |
| Return after a day or more away | Kami on Home | WAVE + one line ("Welcome back"), once a day |

Rules: at most one character moving at a time, and never the same big celebration twice in a row within a lesson. It all uses the existing approved drawings and expressions; no character is redrawn or regenerated.

## 7. Rewards and popups (Stage D)

- **XP:** a count-up connected to a slim bar toward the next XP milestone, using an existing number, with no new rule.
- **Sparks:** the approved flight, unchanged, apart from fixing the number mismatch.
- **Streak:** the approved sequence, unchanged. The streak page flame takes the fire colours instead of brown, the fire title stays fully readable, and milestone days (the existing `Sparks.STREAKS` and every 7th day) get the bigger confetti they already have plus a Kami cheer. It still never repeats on the same day (existing rule).
- **Achievements:** a badge per achievement drawn in code, with a tier colour (bronze, silver, gold) and an icon per kind (lesson, perfect, level, streak, words, XP, conversation, tutor, speaking). They reveal with a pop and a short shine, on the final page and on the Me screen.
- **Goal reached:** the ring fills, then a small burst, as a card on the final page.
- **Bonus run:** the existing result title gets the count-up treatment. No new popups.
- **Stacking rule:** one sequence after a session, never stacked dialogs; nothing appears during speaking, listening or an open exercise. Every page can be skipped, and only the level sequence has "Skip", as now.

## 8. Micro-interactions

- Answer options, word tiles and pair tiles: a 120 ms press-scale to .97. They already have selected colours.
- Cards that open something get the same press-scale. The main button keeps its existing "settle" press.
- Toggles and segmented controls: the raised chip slides to the new choice instead of jumping.
- Haptics stay as they are: rewards only, and the setting is respected. No haptic per answer.

## 9. Technical risks

| Risk | Mitigation |
|---|---|
| A double submit during the exercise swap | Lock input while the swap runs; the view model still ignores a second `submit` for the same turn (to verify in a test) |
| The session screen is kept on screen while it fades out (an existing workaround in `AppRoot`) | Keep that hold; the new slide uses the same hold |
| Shared-element transitions across `NavHost` (newer API, more state to keep) | Not in the first pass; a slide or scale from the tapped row direction instead |
| The debug build lags on the Doogee (known) | Measure on a release build, as before |
| TalkBack focus jumping during animations | Live regions stay as now; focus moves only on page change |
| Rewards duplicated by animation | Impossible by design: pages only display the saved `ResultSummary`; keep it that way |

## 10. Order and size

| Stage | Contents | Size |
|---|---|---|
| B | Motion tokens; ExerciseSwap, PanelReveal, CountUp, PopIn, UnlockMorph; navigation transitions | about 1 session |
| C | Lesson reactions and the pairs fix; shorter ending with the Next lesson card; Home centring on the current lesson; level ending | about 2 sessions |
| D | Reaction table; achievement badges; streak and goal polish; the Sparks number fix; micro-interactions | about 2 sessions |
| E | Phone QA: full lesson, part, level, streak day, reduced motion, TalkBack, dark theme, small screen, interruption; screenshots and a screen recording | about 1 session |

After each stage I'll send screenshots or a recording, with no commit until you approve it.

## 11. Separate proposals (need rule changes, not part of this work)

Only if you want them later: new achievements for 100 words, a listening milestone, a daily-goal achievement and a first conversation completed with no help. Each needs a new counter or rule, so it stays out of this UI work.

## 12. Stage E results (2026-12-15, QA app on the Doogee N55 Pro)

| Check | Result |
|---|---|
| Release build speed | Opening a level: the level screen is up about 0.13 s after the tap. Frames: median 10 ms, 99th percentile 32 ms (debug: 150 ms). The 0.7 s seen earlier is debug-only. |
| Dark theme | Home, level, lesson question: readable, no light patches |
| Reduced motion (system animations off) | Answers, feedback and the next question all work; no blank frame |
| Interruption | Home button mid-question, then back: same question and feedback. Process killed in the background: the app reopens on Home and the unfinished part restarts, as the lesson screen says ("Finished parts are saved") |
| Phone on its side | Side rail, Check button beside the question, body scrolls |
| Small phone (360 × 640 dp) | Fine |
| Very narrow and short (300 × 475 dp, e.g. a small phone at the largest display size) | **Was broken:** the app took it for a phone on its side, and the lesson body and Home list got no width. **Fixed:** the side layout now needs the screen to be wider than tall. One known limit: "Practice" is clipped in the tab bar at that width. |
| TalkBack labels | Every tappable element on lesson, Home, Learn, Practice, Tutor and Me has a spoken label (0 unlabelled) |

## 13. Second pass (2026-12-31, branch `premium-motion`)

Asked for by the owner; it replaces two earlier rules: "Haptics stay as they are: rewards only" (section 8) and "shared elements: not in the first pass" (section 9). Presentation only: no XP, Sparks, progress or content rule changed. With reduced motion every movement below is instant; the hold keeps its 1.2 s, because it is a safety step and not decoration.

| Technique | Where it is | Used by |
|---|---|---|
| Skeleton handoff | `HomeSkeleton` in `components/Components.kt` | App start: Home's shape in grey, then a cross-fade. The leaderboard already had `SkeletonRows` |
| Tab pill glide | `TabBar` in `AppRoot.kt`; `SoftSegments` in `soft/SoftComponents.kt` | Bottom bar and every segmented control. The side rail (phone on its side) keeps Material's own indicator |
| Liquid | `SoftRing(liquid = true)` | Daily goal ring on Home and the goal screen. The app has no hearts, on purpose (GAME_DESIGN §5), so none were invented |
| Shared elements | `travels` / `arrives` in `components/Depth.kt` | Level marker → level ring, lesson title → lesson intro, character → conversation page, goal ring → goal screen |
| Velocity tilt | `velocityTilt` in `components/Motion.kt` | Unlocked rewards, conversation cards, the character before a conversation |
| Haptic detents | `Buzz.TICK, SELECT, RIGHT, WRONG, HELD` in `components/Haptics.kt` | Tabs, segments, switches, slider steps, answers, holds. Same setting as before |
| Number roll | `RollingNumber`, `fromLast` in `components/Motion.kt` | Goal %, level %, total XP, the figures on Me and Progress. Bars and rings also start from what was last seen |
| Stack recede | `InFront` / `stepsBack` in `components/Depth.kt`; `BEHIND` in `AppRoot.kt` | Behind sheets, unlocks and the main dialogs; behind an opening screen |
| Hold to confirm | `components/HoldButton.kt` | Reset all progress, delete account. Screen readers, switches and Enter confirm at once |
| Button states | `pressScale`, `SoftButton(busy = …)` | Main, icon and card presses; Google sign-in and Sync now |

Not measured yet: `SharedTransitionLayout` lays out every screen twice while it moves. Before a release, check Home and Practice scrolling and screen changes on a **release** build on the Doogee, against section 12 (median 10 ms, 99th percentile 32 ms). If it is slower, removing `SharedTransitionLayout` and the `LocalPlace` provider in `AppRoot.kt` turns off only the travelling elements.

Changed 2027-01-01, after the owner tried it on an iPhone 11 and found the movement too small:

- Screens slide their whole width; tabs push each other left or right as they lie in the bar. Only leaving a lesson still fades.
- `RollingNumber` / `RollingText` roll each digit like a counter's wheel, from 0 the first time a place shows the number. Also the Sparks balance, the XP earned and the streak.
- `feltScroll` in `components/Haptics.kt`: a tick for about every row scrolled (`Buzz.SCROLL`), a firmer one at the end of a list.
