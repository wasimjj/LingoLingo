# Daily goal and course progress

Screenshots of the real app, light and dark: [daily goal](design-preview/m4/daily-goal.jpg) · [home](design-preview/m4/app-home.jpg) ·
[conversation](design-preview/m4/app-conversation.jpg) · [all screens](design-preview/m4/app-overview.jpg) · [accessibility](design-preview/m4/app-accessibility.jpg)

## Audit of the existing rules (unchanged)

| Question | Today's rule |
|---|---|
| What is the goal? | An XP target: 10, 20, 30 or 50 (Settings) |
| What counts? | Every XP event of the day, over all languages |
| What gives XP? | Lesson 10, checkpoint 15, perfect +5, level test 50 (5 if failed), review 5, conversation 5 to 30 |
| What keeps the streak? | Any finished activity. **Not** the goal |
| What moves the course? | Finished lessons and passed level tests only. Reviews and conversations do not |

## What is shown, and from where

| Shown | Source |
|---|---|
| XP today, remaining, percent | XP events of today and the goal setting |
| "N lessons are enough" | remaining / 10, rounded up (a lesson is worth at least 10) |
| Activities finished today | number of XP events today |
| Lessons today | lesson records last finished today (a repeated lesson counts once) |
| Words and phrases practised today | review records last practised today |
| Lesson, unit, level, course | lesson and level-test records through `Progression`; a course step is a lesson or a level test |

**Not available, so not shown:** minutes learned today, words *learned* today, exercises answered today. None of them is recorded.

## Two things, never mixed

- **Today** is warm and round and says "Starts again tomorrow".
- **Your course** is a blue ladder, lesson → unit → level → course, and says "Never starts over".
- Between them, one sentence: a lesson counts twice, XP for today and one step in the course; reviews and conversations give XP only.

The goal screen has one main action, always in view. Once the goal is reached it reads "Keep going", because more is optional. Nothing on these
screens writes a record, awards XP or touches achievements.

## Found during the audit

- **Release builds store a shortened class name as an XP event's source** (`Lesson` becomes `c`), because the code saves a class name and the
  release build renames classes. Totals are right; the field cannot be used to tell activities apart. Not changed: it needs a decision.
- Packs list a conversation's goals alphabetically. The screens now order them by the dialogue (display only).
- An empty progress bar had no visible track, and the clock was invisible when the app was dark and the phone light. Both fixed.
