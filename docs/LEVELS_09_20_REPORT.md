# French Levels 9–20 · report for owner review

Status: built, checked, phone-tested and **committed as drafts** (dbc7bc1). You asked me to finish to Level 20 without stopping for approval, so I committed and pushed as I went. Everything is an AI draft (`draft_ai`); nothing is native-reviewed and no learning outcome is approved.
Full content (every word, sentence, grammar page and conversation): [LEVELS_09_20_REVIEW.md](LEVELS_09_20_REVIEW.md). Screenshots: `qa-evidence/levels-09-20/`.

| Level | Title | CEFR | New words | New sentences | Grammar topics | Conversations |
|---|---|---|---|---|---|---|
| 9 | Travel and hotels | A2.2 | 47 | 37 | 4 | Checking in at the hotel, Calling reception, In a taxi |
| 10 | Problems and complaints | A2.2 | 41 | 39 | 4 | A problem with the room, Returning trousers |
| 11 | Work | A2.2 | 44 | 43 | 4 | First day at work, A short job interview |
| 12 | When things go wrong | A2.2 | 43 | 40 | 4 | Reporting a lost wallet, A cancelled train |
| 13 | Planning at work | A2.2 | 37 | 39 | 4 | Scheduling a meeting |
| 14 | Paperwork | A2.2 | 36 | 35 | 4 | Opening a bank account |
| 15 | Memories (imparfait) | B1.1 | 40 | 33 | 4 | **new:** Catching up with an old friend |
| 16 | Comparing | B1.1 | 39 | 35 | 5 | **new:** Choosing a phone |
| 17 | The future (futur simple) | B1.1 | 38 | 33 | 4 | **new:** Planning a trip with a friend |
| 18 | Polite requests (conditionnel) | B1.1 | 34 | 29 | 4 | **new:** Visiting a flat to rent |
| 19 | Pronouns y and en | B1.1 | 33 | 33 | 4 | **new:** Sending a parcel at the post office |
| 20 | Opinions (qui / que) | B1.1 | 27 | 19 | 4 | **new:** Talking about a film |

Each level has 4 units and 16 lessons (8 learn, 2 speaking, 1 listening, 1 review, 4 checkpoints), plus a level test with an 80% pass mark.

| Check | Result |
|---|---|
| Compiler | 0 errors, 239 warnings (the same 239 as before Level 9) |
| Content tests | 37 of 37 pass |
| Android tests | 256 of 256 pass |
| Word meanings | Every French word in every lesson and tile has a meaning (WordLookupTest) |
| IPA | Checked against espeak. The remaining differences are o/ɔ, a dropped schwa or espeak mistakes (it reads "y" as the letter name and "œufs" as "œuf") |
| Sentence length | Median 5–7 words per level; no sentence over twice its level's median |
| Phone (QA app) | Levels 1–19 marked done; Level 20 shown on Home with its titles; Level 20 lesson 1 played; all six new conversations listed at B1.1; "Talking about a film" played to the end, 4 of 4 goals. QA data backed up and restored (checksum matches) |
| Audio | 1,799 clips for Levels 9–20, Kami News and conversation lines; 11 texts use the phone's voice. Human-checked: 0 (see Audio) |
| Native review | Not done (needs a native French speaker) |

## Where the approved placement went

The conversations you placed in Levels 9–14 now unlock there, so Level 5 keeps 4, Level 9 has 3, Levels 10–12 have 2 each, and Levels 13 and 14 have 1 each. The six new B1 conversations use the lines you approved in CONVERSATION_PLACEMENT.md. I added a few extra accepted answers and a closing line for each, and gave each one a face from the existing cast:

| Conversation | Face |
|---|---|
| Catching up with an old friend | Sarah |
| Choosing a phone | James |
| Planning a trip with a friend | David |
| Visiting a flat to rent | Tina |
| Sending a parcel at the post office | Sarah |
| Talking about a film | Tina |

The cast test now expects 36 faces (30 approved + these 6 drafts).

## Audio

Recorded on 2026-12-16 (VoxCPM2, the five approved voices, 33 rounds) and checked with `tools/voice/validate.py`. Clips are AI drafts. Human-checked: 0.

| Texts | Clip in the app | Phone voice instead |
|---|---|---|
| Level 9: sentences / words / tiles | 37 / 50 / 19 | 0 |
| Levels 10–20: sentences | 376 | 2: Vous avez des œufs ? (heard "oeufs"), J'ai déjà envoyé le document. (cut off) |
| Levels 10–20: words | 539 | 5: autant de, les documents, parler de, quand on sera, s'occuper de (all cut off) |
| Levels 10–20: tiles | 334 | 3: queue (heard "Cue"), œufs (heard "oeuf"), quelles (cut off) |
| Kami News lines (20 episodes) | 251 | 0 |
| Conversation lines | 193 | 1: "Parfait. Je t'appellerai demain pour les billets." (David, no usable take) |

"Cut off" clips passed the recorder but end while still loud, so I dropped them. 22 single words and tiles in Levels 10–20, plus "une nuit" in Level 9, are kept although the speaker check put them closer to another cast member's voice. That check is weak on one or two syllables, and they passed the recorder's pitch check. They're listed in `tools/voice/recordings-fr.json` (`closest`).

Phone (QA app, DOOGEE N55 Pro): Level 20 lesson 1, all 7 words and sentences played as clips in David's voice; the Level 19 Kami News episode, all 11 lines played as clips in the right voices. Lesson audio played at 1.0× at Level 20 and 0.69× at Level 3 (the new speed ramp). QA data backed up and restored (checksum matches).

## Known issues

1. **10 texts in Levels 10–20 and 1 conversation line have no clip** (table above). Over the whole course, 16 texts fall back to the phone's voice. Retakes didn't help, so they need a different method, such as recording them inside a short phrase.
2. **"Durand" and "France" were added to the names list** in WordLookupTest, so those words need no meaning entry.
3. **Two glossary ids were renamed** because they clashed with existing ones: fr.w.passe → fr.w.passe-noun (Level 11), and the new "ferme" (it closes) is fr.w.ferme-verb.
4. **"Talking about a film" still shows a phrase to practise after a perfect score.** That's how the results card already works; it isn't new in these levels.

## Needs your decision

- Approve Levels 9–20 (or list changes).
- Approve the six new conversations and their faces.
- Approve or reword the new draft outcomes (3 per level, 2 per unit).
- Open from Level 8: whether "fatigué" is taught again on purpose (en:fr.l08#g2), and the 14 texts without a clip.
