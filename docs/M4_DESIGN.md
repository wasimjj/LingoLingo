# M4.1 — "Soft" design system and screen previews

**Status: approved by the owner on 2026-11-29** (the reward pages are the reference). The theme and the shared components carry it to every
screen; Home, Daily goal and Conversation are rebuilt with it. See `DAILY_GOAL.md`. Path, level, lesson, vocabulary and tutor layouts follow in
M4.3 and M4.4.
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

## M4.2 decisions

- Done: David plays Marc. Who plays whom is data (`assets/character-roles.json`); scenarios keep their own names, and a character can play many people.
- Done: Kami's raised arms are longer and drawn in front of the head. Hanging arms, face and body are as approved.
- Done: the labels Learning and Learned (`MemoryLabel`) are display only. Cards keep their full state for the planned FSRS states.
- Open: everyone else in the conversations has no portrait until the owner assigns a character.

## M4.4a: lesson and exercises

Built from the approved previews 4a and 4b (`ui/lesson/LessonScreen.kt`, `ExerciseViews.kt`): [light](design-preview/m4/m44a-light.jpg) · [dark](design-preview/m4/m44a-dark.jpg) ·
[small screen, large text](design-preview/m4/m44a-small-large.jpg) · [largest text](design-preview/m4/m44a-largest.jpg) · [high contrast, reduced motion](design-preview/m4/m44a-contrast.jpg) · [word page](design-preview/m4/m44a-vocab.jpg).

- Start page: where this lesson is, Kami's note, the parts, then every word and sentence with its meaning and its sound.
- The question is a raised card with hear, slower and the narrator's face. Answers are raised; what is chosen or typed is sunk or outlined. One filled button per page.
- Right, wrong and chosen have a mark and a word for screen readers, never only a colour. Nothing moves when an answer is given: places are kept for what appears.
- A question that comes back is introduced by Kami instead of a red label. Grading, accuracy, XP, parts and review schedule are unchanged.
- The preview's per-question hint needs content that does not exist, so it is not built.

Fixes after the owner's review of 2026-12-01:
- Two translations that are both right (salut and bonjour, and 20 other pairs) are never offered against each other (`CourseTexts.rivals`). Only the options change; grading, scoring and answers are as before.
- "Show more" is its own strip under the scrolling area, not over it: it cannot take a tap meant for an answer.
- Words never break inside themselves (`FitWords`, `WholeWords`: the text gets smaller instead, measured in pixels because large text scales unevenly). Picture tiles in a row have the same height.

## M4.4b: vocabulary and conversation

[light](design-preview/m4/m44-light.jpg) · [dark](design-preview/m4/m44-dark.jpg) · [small screen, large text](design-preview/m4/m44-small-large.jpg) · [largest text](design-preview/m4/m44-largest.jpg) · [high contrast, reduced motion](design-preview/m4/m44-contrast.jpg)

- Vocabulary: words by state, the word page with its sound, meaning and example, and a memory bar of New, Learning and Learned with the next review day the current scheduler already keeps. Display only; FSRS Phase 2 stays paused, so no new memory figures.
- Conversations: the list, the page before (who, where, the goal), the dialogue with the character's face and voice, the learner's goal beside the answers, and the end page. Scoring is unchanged; the goal is shown, not graded.

## M4.4c: tutor, profile, settings and onboarding

- Tutor: chat bubbles, Immersion and Learning modes, corrections under the learner's line, the phone's voice. Without an account the field is read-only and says why.
  On a small screen or with large text the mode tabs scroll with the chat; otherwise the open keyboard left almost no room for it (found in M4.5).
- Profile, settings, account and daily goal: raised sections and rows in the Soft style; choices have a mark and a word, not only a colour.
- Onboarding: Kami waving, one choice per row.
