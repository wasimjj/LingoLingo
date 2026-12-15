# Level 8 · Home and health: report for owner review

Status: built, checked and phone-tested. **Not committed.** Everything is an AI draft (`draft_ai`); nothing is native-reviewed.
Full content (every word, sentence and grammar page): [LEVEL_08_REVIEW.md](LEVEL_08_REVIEW.md). Screenshots: `qa-evidence/level-08/`.

| Area | Result |
|---|---|
| Content | 4 units, 16 lessons (8 learn, 2 speaking, 1 listening, 1 review, 4 checkpoints) + level test. A2.1 |
| Vocabulary | 48 new words (40 for the level + 8 for conversation support) |
| Sentences | 42 new (35 + 7 conversation support) |
| Grammar | dans/sur/sous (A1.2), ce/cette/ces (A2.1), avoir mal à (A2.1), devoir / il faut (A2.1) |
| Conversations | Pharmacy, Doctor's appointment and Clothes size placed at Level 8 (you decided this: learners who already played them keep them open) |
| Audio | 157 new texts: 150 clips passed every automatic check, 7 fall back to the phone voice (below). Human-checked: 0 |
| Android tests | 255 of 255 pass |
| Content tests | 37 of 37 pass; compiler 0 errors |
| Phone (QA app) | Lesson 1 part 1 played. All 16 lesson start pages played: 137 speaker taps, 124 recorded clips, no phone-voice fallback (the other 13 taps left no log line). QA data backed up and restored |
| Native review | Not done (needs a native French speaker) |
| Git | Uncommitted, waiting for your approval |

## Audio by kind

| Kind | Passed | Phone voice instead |
|---|---|---|
| Sentences | 42 | 0 |
| Words | 71 | 1: ces |
| Single-word tiles | 37 | 6: bains, prendre, devez, fond, manteau, robe |

The reasons: "bains" was heard as "Bon", "prendre" is cut off at the end, and the other 5 had low voice-match scores.

## Known issues

1. **7 Level 8 and 7 Level 6–7 texts have no clip.** The Level 6–7 ones are bu, foot, neige, sommes, tes, la natation and voilà. Retaking them with the same method didn't help, so a different approach is needed, for example re-recording them inside a short phrase. Until then the app uses the phone's voice for them.
2. **"fatigué" (a Level 1 word) is taught again** in "A cold and a fever". That's deliberate review, but please confirm it.
3. **One outcome is still a draft:** "Talk about clothes and try something on in a shop". Approve it, reword it, or keep it as a draft?
4. **13 speaker taps in the phone test left no log line**, mostly the first tap on a page. No tap fell back to the phone voice, so it looks like my test script rather than the app; it is not confirmed.
5. **The QA database checksum changed between two sessions** while the app wasn't open (from bc10b37… to f2bbdbd…). It's QA data only, and it was restored to the latest backup. The cause isn't confirmed; probably the app's background offer job.

## Needs your decision

- Approve Level 8 content (or list changes).
- The six conversation drafts for Levels 15–20: [CONVERSATION_PLACEMENT.md](CONVERSATION_PLACEMENT.md).
- The outcome in issue 3.
- After approval: commit Level 8 together with the 101 approved outcomes, then start Level 9.
