# M4.3: learning path and level screens

Screens of the real app, light and dark. Path: [middle](design-preview/m4/m43-path-middle.jpg) · [new learner](design-preview/m4/m43-path-new.jpg) ·
[only the test left](design-preview/m4/m43-path-test-left.jpg) · [placed at level 4](design-preview/m4/m43-path-placed.jpg) ·
[course complete](design-preview/m4/m43-path-complete.jpg). Level: [current](design-preview/m4/m43-level-current.jpg) ·
[test next](design-preview/m4/m43-level-test.jpg) · [completed](design-preview/m4/m43-level-done.jpg) · [locked](design-preview/m4/m43-level-locked.jpg)

## Five states, one source

`domain/CourseMap.kt` describes the course for the screens. It reads `Progression` and decides nothing: unlocking, grading, XP and
records are untouched. `CourseMapTest` walks the whole course from every starting level and compares each step with the rules.

| State | Meaning | Looks like |
|---|---|---|
| Completed | level test passed, or every lesson of the unit done | filled check |
| Now | holds the next step | progress ring, raised card, outline |
| Open | may be studied; a placed learner skipped it | outlined number |
| Next | opens after the current one | lock, and what opens it |
| Later | not yet | lock |

Every state is also a word, so nothing depends on colour or on an icon.

## Screens

- **Path:** a straight line of chapters. Completed levels are short; the current one shows its units, lessons, percentage, what is left and
  what its test opens. The main action is always in view.
- **Level:** percentage, units and lessons done, then the units. The current unit is open; any other opens with a tap, also a locked one, to look inside.
  Then the test, what opens next, conversations, goals and words (12, with "Show all").
- On a level that is not the current one the main button leads to the current level.

## Completion

- After a session the reward page shows the unit filling and turning into a check. Passing a level test shows Kami, the level and the next level's
  lock turning into its number.
- Back on the path or level screen, progress made since the last visit glides in, the finished unit folds and the next one opens. Kami comments on a finished
  unit or level. This memory lives only while the app runs (`AppViewModel.seen`); buttons always use the real state.
- Reduced motion shows the final state at once. Frames: [unit, reward](design-preview/m4/m43-motion-unit-light-reward.jpg) ·
  [unit, light](design-preview/m4/m43-motion-unit-light-screen.jpg) · [unit, dark](design-preview/m4/m43-motion-unit-dark-screen.jpg) ·
  [unit, reduced motion](design-preview/m4/m43-motion-unit-reduced-screen.jpg) · [level, reward](design-preview/m4/m43-motion-level-light-reward.jpg) ·
  [level, after](design-preview/m4/m43-motion-level-light-screen.jpg)

## Small screens and large text

`tools/qa/m43_path.py sizes` opens Daily goal, Path and Level at six sizes (360 × 640 dp and 320 × 533 dp; text 1.0, 1.3 and 2.0; Android and app text size
together) and fails if a section cannot be reached or the main button is out of view. Sheets: `design-preview/m4/m43-size-*.jpg`.

- A fading edge and an arrow show that there is more below (`MoreBelow`). Dragging on the arrow scrolls too.
- Rings and markers grow with the text; things side by side go below each other from 1.3.
- On small screens the Daily goal keeps only its main button fixed; the review button scrolls with the rest.
- The five tab labels grow up to 1.2 and then stay on one line; they broke inside words before.

## XP activity type

New XP events store `Lesson`, `LevelTest`, `DailyReview`, `Mistakes` or `scenario` in every build (`Activity.source`). Records already stored keep what they have.

## Open

- A conversation of a locked level can be opened from the level screen although Practice locks it. It was so before and is unchanged.
- Level 2 unit 1 says "From zero to thirty"; the content does not teach all of it. Unchanged.
- Character roles: proposed in `character-roles-review.html`; only David as Marc is applied.
