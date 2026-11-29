# M4.1 — "Soft" design system and screen previews

**Status: proposed, waiting for the owner's approval.** Only the reward pages use it; `SoftThemeTest` fails if another screen does.
Screenshots are real Compose UI from the emulator (GPU rendering): [overview](design-preview/m4/overview.jpg) ·
[design system](design-preview/m4/system.jpg) · [states and accessibility](design-preview/m4/variants.jpg).

| Screen | Light and dark |
|---|---|
| 1 Home | [home](design-preview/m4/home.jpg) |
| 2 Learning path | [path](design-preview/m4/path.jpg) |
| 3 Level and units | [level](design-preview/m4/level.jpg), completion: [frames](design-preview/m4/unit-complete-frames.jpg), [light video](design-preview/m4/unit-complete-light.mp4), [dark video](design-preview/m4/unit-complete-dark.mp4) |
| 4 Lesson | [introduction](design-preview/m4/lessonintro.jpg), [exercise](design-preview/m4/lesson.jpg) |
| 5 Vocabulary | [vocab](design-preview/m4/vocab.jpg) |
| 6 Conversation | [conversation](design-preview/m4/conversation.jpg) |
| 7 AI tutor | [tutor](design-preview/m4/tutor.jpg), other modes in [variants](design-preview/m4/variants.jpg) |

## Rules

- **Raised** = content to read. **Sunk** = something typed or selected. **Filled** = the one main action. Nothing else has depth.
- Colour roles: accent (action, "you are here"), done, guide (Kami's voice only), warm (XP, streak). Colour never carries meaning alone.
- Seven text roles, three radii, the existing spacing scale. Text meets 4.5:1 in light, dark and both high-contrast themes (7:1 for body
  text in high contrast). High contrast replaces shadows with borders.
- Shadows are cached and drawn by the GPU from Android 9; older versions show the edge only. No new dependency.

## Characters

- **Kami** (approved Concept B) guides: greeting, hint, before a lesson, completion, tutor in Learning mode. Always in the guide tint.
- **People** appear only where the learner meets someone: David in the café, Tina in Immersion, James in Interview. One per situation.
- At most one figure moves, for 2.4 s after the screen opens, then it rests. Reduced motion (app setting or Android's "Remove
  animations") shows the resting pose and switches progress without gliding.

## Level and unit progress

- Path: a straight rail. Finished levels are one line; the current level opens into a card; later levels say what opens them.
- A level is one segment per unit. Segment length = number of lessons. Below it: what is done, what is now, how much is left.
- Units have four states: complete, now, next, later. Shape, icon and word change together.
- Completion (about 1.4 s): the unit fills, turns into a check, the level's ring and segment follow, Kami comments, the next unit
  and the button change. The button works at any time; nothing has to be waited for.

## Previews

Debug builds only. They draw the bundled French course with a fixed sample learner; no database, profile or network. Percentages come
from the real `Progression` rules. XP, streak, review state and chat lines are sample text. No learning outcome is shown.

    gradlew assembleDebug -PqaApp
    .tools/comfy_env/.venv/Scripts/python tools/qa/m4_previews.py <apk>      # read-only emulator

## Reward pages (in the app, at the owner's request of 2026-11-29)

After a session: **result** (XP, accuracy, time, today's goal), **progress** (level ring and unit segments gliding from before to after, what
comes next) and, only when there is something new, **milestones** (streak, achievements). They display what was already saved and
award nothing; Continue works at once. `ui/lesson/ResultScreen.kt`, `tools/qa/finish_flow.py`.

## Open points for M4.2

- The café scenario's waiter is called Marc in the content; the preview shows David. Rename, or let David play Marc.
- Kami's raised arms are hidden behind the large head, so a wave reads weakly. Needs a small rig change, with approval.
- The vocabulary states New, Learning, Review and Strong need FSRS (paused). Until then the app knows only learning and learned.
