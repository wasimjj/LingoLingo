# M4.3 fixes

| Problem | Cause | Fix |
|---|---|---|
| Progress bar in a lesson jumps back | The 🔥 combo took width from the bar: 870 → 802 → 777 px | The combo and "n steps left" have their own line; the bar's width is fixed (`LessonScreen`) |
| Screens show old progress again | Path and level replayed from their own last visit (level screen: 0 %, after the reward page had shown 6 %) | They draw stored progress only (`PathParts`) |
| An older reading could replace a newer one | Two background reads could finish in the other order | One reader at a time (`InOrder`) |
| A placement could move back | Enrollment sync was newest-wins: a new phone at level 1 locked levels of an account placed at 4 | `start` is merged to the highest, in the app and the server; other fields stay newest-wins |
| Lessons too long | Every item asked two or three times, checkpoints over the whole unit | first a step limit, replaced in M4.3b by lesson parts (M4_SUBLEVELS.md) |
| Practising mistakes | It opened the mistake notebook: other items, 5 XP, changed the schedule, and showed a new result | `Activity.MistakePractice`: only the wrong questions; writes one counter (`pref` `mistake_practice`) and returns to the same result |
| Blank page after the last reward page, or after quitting | The result and the session were cleared before the screen had faded out | The screen keeps what it showed until it has gone (`AppRoot`); pages cross-fade; reduced motion: no fade |
| Locked conversations open | Only Practice and Home checked | Level screen, conversation screen and `startScenario` use the same rule |
| Alignment | Insets of 8 to 24 dp side by side; pictures only for some rows; match columns of different height | 16 dp margin, 16 dp inside cards, same picture slot on every row, match rows level |

The owner's screenshot (matching exercise) is checked: rows level, same width and height, wrapped text centred
([light, dark, small with large text](design-preview/m4/m43fix-match.jpg)).

The QA harness for all of this is `tools/qa/m43_fixes.py` (read-only emulator, own app id). Frames:
[before](design-preview/m4/m43fix-before-reward-light.jpg), [after](design-preview/m4/m43fix-after-reward-light.jpg),
[light](design-preview/m4/m43fix-light.jpg), [dark](design-preview/m4/m43fix-dark.jpg), [small, large text](design-preview/m4/m43fix-small-large.jpg),
[largest text](design-preview/m4/m43fix-largest.jpg), [reduced motion](design-preview/m4/m43fix-reduced.jpg), [80 % example](design-preview/m4/m43fix-eighty.jpg), [locked conversations](design-preview/m4/m43fix-talks.jpg).
