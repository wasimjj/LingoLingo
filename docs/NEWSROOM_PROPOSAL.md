# Kami Newsroom: proposal for owner review

Status: **proposal only.** Nothing is built. Every choice below waits for your approval.

A short, funny news show in every level, presented by two of our characters at a studio desk, followed by a Word Challenge game.

## 1. What already exists and can be reused

| Need | What the app already has | Reuse |
|---|---|---|
| Two characters talking, with voices | Conversations: lines `by` a character, the face and voice from `character-roles.json`, clips recorded by `tools/voice/record.py`, checked by `validate.py` | Same cast table, recorder and checks. An episode line is recorded exactly like a conversation line |
| Translations | English overlays in `content/fr/i18n/en/…`, one file per learning language and native language | Same overlay pattern, so it works for any language pair |
| Characters on screen | One rig for every human (`Rig.kt`, `Stickman.kt`): 7 expressions (neutral, happy, sad, confused, thinking, surprised, encouraging), poses (talk, explain, think, wave, celebrate), idle and wave motions, reduced-motion support | Presenters are the same figures, drawn behind a desk (only the upper body shows, so no sitting rig is needed) |
| Questions | 10 exercise types (`Exercises.kt`): picture choice, choose meaning, type the meaning, word tiles, fill the blank, listen and tap, match pairs, speak, crossword | Most Word Challenge types are existing exercises fed from the story (section 5) |
| Grading | `Grader` and `AnswerChecker` (accents, typos, accepted alternatives) | Unchanged |
| Rewards | Lessons: `Xp.lesson`. Conversations: `Rewards.scenarioXp`: 15 + 5 per star the first time, 10 for a better score, 5 for a replay; boost only on first or better results; no direct Sparks | Reuse the conversation rule (section 7). No new reward numbers |
| Review | SRS per word (`Srs.kt`), mistakes list | New story words enter review the way lesson words do |

Nothing here needs a paid service. Audio uses the local VoxCPM recorder already in use.

## 2. The newsroom screen

Portrait layout, top to bottom:

```
┌──────────────────────────────────┐
│  ● KAMI INFO      Level 9 · 2/2  │  red "on air" dot, show name, episode
│ ┌──────────────────────────────┐ │
│ │  backdrop screen: big emoji   │ │  the story's picture (🛗), changes with
│ │  + headline ticker ▸▸▸        │ │  the story beat; headline slides in
│ └──────────────────────────────┘ │
│    🧍 David          🧍 Sarah     │  upper bodies, facing the viewer,
│ ▄▄▄▄▄▄▄▄▄▄▄ desk ▄▄▄▄▄▄▄▄▄▄▄▄▄▄ │  turning slightly to each other
│  🦎 Kami (small, on the desk)    │  mascot: reacts, never speaks lines
├──────────────────────────────────┤
│  Sarah                       🔊  │  subtitle card: who speaks, French,
│  Il prend la clé à la réception. │  English underneath (switchable),
│  He takes the key at reception.  │  taught words underlined (tap = meaning)
├──────────────────────────────────┤
│   ⏮ replay line   ▶/⏸   next ⏭  │  learner controls the pace
└──────────────────────────────────┘
```

- **Desk and backdrop** are drawn in Compose (shapes, gradients, the story emoji), with no image files. This keeps the download small and works for every language.
- **Subtitles** use the existing tap-a-word meanings (`WordLookup`), so every French word can be looked up.
- **Landscape and small screens** reuse the Stage E rules: the subtitle card moves beside the studio.
- **Dark theme**: the studio uses theme colours. **Reduced motion**: no camera moves and no ticker; expressions still change.

## 3. Animation sequence

| Step | Duration | What happens |
|---|---|---|
| 1. Sting | 0.6 s | Studio fades in, "● KAMI INFO" stamps in, short jingle (existing sound-effects system; mutable) |
| 2. Headline | 0.8 s | Headline slides in on the backdrop; the ticker starts |
| 3. Presenters | 0.5 s | Both figures rise behind the desk (the same easing as the shared motion timings) |
| 4. Story | per line | The speaker leans in a little, does a TALK or EXPLAIN gesture and shows their cue expression; the other turns toward them. A clip plays; the next line waits until it ends plus a beat (longer before a punchline) |
| 5. Gag | 0.4 s | On a line marked `gag`: a small camera push (scale 1.0 → 1.06), the listener's SURPRISED face, Kami's eyes widen; optional emoji pop on the backdrop |
| 6. Sign-off | 1 s | Both face the viewer and wave; "Word Challenge" card slides up |

- **Lip-sync:** there are no mouth shapes today. I recommend "talking" as a body cue (gesture plus a gentle head nod while the clip plays) rather than building mouth animation. It's cheap and reads well at this size.
- **Performance:** two Canvas figures and a few shapes, the same cost as the conversation screen, which runs smoothly on the test phone. No video, Lottie or 3D.

## 4. Characters and voices

- **Presenters:** any two of Tina, Sarah, James and David. Lucas is a child, and the approved cast says he plays nobody yet, so he stays out unless you say otherwise. **Kami** is the desk mascot: reactions only, no voice lines, so no new voice is needed.
- **Roles per episode:** an `anchor` (serious, sets up the story) and a `reporter` (surprised, delivers the punchline). They swap from level to level so nobody is always the straight one.
- **Rotation** (proposal; each pair appears 3–4 times over 20 levels):

| Levels | Anchor | Reporter |
|---|---|---|
| 1, 7, 13, 19 | David | Sarah |
| 2, 8, 14, 20 | Tina | James |
| 3, 9, 15 | Sarah | David |
| 4, 10, 16 | James | Tina |
| 5, 11, 17 | Tina | David |
| 6, 12, 18 | Sarah | James |

- **Voices:** each line is recorded in the presenter's approved voice with the existing recorder and the same automatic checks. A line without a good take falls back to the phone voice, as today. Nothing is marked native-approved.
- **Cast data:** one entry per episode in `character-roles.json`, e.g. `"fr.nw.l09": {"anchor": "sarah", "reporter": "david"}`. The cast test then covers episodes too.

## 5. Word Challenge

7–8 questions, all from the episode's own lines and words, in a mixed order. Most reuse an existing exercise type:

| Your type | How | Existing exercise |
|---|---|---|
| A. What does this word mean? (type it) | Show a story word, type the English | `TypeAnswer` (write translation), existing typo tolerance |
| B. Use the word in a sentence | **Controlled sentence builder**: tiles from the story plus 2 distractors; any sentence from an authored accept list passes | `WordBank` with several accepted answers, the same way conversations accept several replies. No free-text AI grading: it would be unreliable offline |
| C. Complete the sentence | A story line with one word missing, 3 choices | `FillBlank` |
| D. Choose the correct meaning | Word, 4 meanings | `SelectTranslation` |
| E. Put the words in order | Story line as tiles | `WordBank` |
| F. Listening | Play a presenter's clip, choose what was said or meant | `ListenTap`, using the presenter's clip instead of the narrator |
| G. True or false | A statement about the story | **New, small:** two big buttons (Vrai / Faux), graded as a choice |

Only G is new UI. Every challenge item must reference a line or word of the episode, so the compiler can refuse a question about something not in the story.

At the end: a results card (correct answers, new words, XP) and a **presenter sign-off line chosen by score**, written per episode with that level's words (Level 9 example in section 11). These are three pre-recorded lines per episode (high, middle, low), so they need no extra voice system.

## 6. Place in the level

- **Where:** a special card between Unit 2 and Unit 3 on Home and in Learn, styled as a TV ("● KAMI INFO · new episode"). It appears when the Unit 2 checkpoint is done, so the story can use the first half of the level's words.
- **Not a barrier:** it doesn't count toward level completion or the level test, and nothing waits for it. Home suggests it once, then shows it as optional.
- **Replay:** always. Watching again has no limit; the challenge can be replayed (see rewards).
- **Already-played rule:** like conversations, an episode once played stays open if its level ever moves.

## 7. Vocabulary and rewards

- **New words:** at most 2–3 per episode, marked `new` in the episode file. When the learner finishes the challenge, these enter the SRS as if met in a lesson. Taught words that appear in the story get a normal review hit only if a challenge question tested them. **This doesn't change FSRS or any approved learning rule; it uses the existing "item seen / item answered" calls.**
- **XP (recommended):** reuse the conversation rule exactly: first completion 15 + 5 per star (stars from the challenge score, as conversations do), a better score later 10, replay 5. Boost only on first or better results.
- **Sparks:** no direct Sparks (conversations give none). Daily goal, achievements and streak still count the time, as for any activity.
- **No double rewards:** the best score per episode is stored like a conversation's; the same rule already prevents farming.
- **Alternative** (not recommended): lesson XP (`Xp.lesson`). It's larger and would make episodes feel like required lessons.

## 8. Content and data architecture

One file per episode set, next to conversations, compiled into the same stage packs. Example:

```yaml
# content/fr/newsroom/a2.yaml
- id: fr.nw.l09
  level: 9
  headline: "Vingt minutes dans l'ascenseur !"
  emoji: "🛗"
  cast: [{id: anchor, voice: m}, {id: reporter, voice: f}]
  vocab: [fr.v.l-ascenseur, fr.v.l-etage, fr.v.la-cle, fr.v.monter]   # taught words the story leans on
  new: [fr.v.le-bouton, fr.v.appuyer-sur]                              # at most 3
  grammar: [fr.g.ordinals]
  lines:
    - {id: l1, by: anchor, say: "Bonsoir et bienvenue à Kami Info !", face: happy, gesture: wave}
    - {id: l7, by: reporter, say: "Il n'appuie pas sur le bouton !", face: surprised, gesture: explain, gag: true, beat: 1.2}
  outro: {high: "…", mid: "…", low: "…"}
  challenge:
    - {type: meaning-choice, word: fr.v.l-ascenseur}
    - {type: fill-blank, line: l7, blank: appuie, options: [appuie, monte, reste]}
    - {type: true-false, statement: "Le monsieur reste deux minutes dans l'ascenseur.", answer: false}
```

- English (and later Urdu) in `i18n/en/newsroom-a2.yaml`: headline, each line, true/false statements, outro.
- **Compiler checks:** every word in every line is taught by this level or listed under `new`. No more than 3 new words. Every challenge item points to a line or word in the episode. Every speaker has a cast entry.
- **Recorder:** `record.py` adds episode lines to what it records (kind `line`), so the same checks, packing and offline playback apply.
- **App:** one data class (`Episode`) parsed like `Scenario`, one `NewsroomScreen`, and the challenge as a `LessonSession` built from the episode, so the existing exercise screens, grading and results card are reused.
- New episodes are new content files only. Nothing is hard-coded to French or English.

## 9. Risks

| Risk | Mitigation |
|---|---|
| **Humour written by AI in French may fall flat or sound unnatural** | Native review of every script before release; all episodes start as `draft_ai` |
| Beginner levels have very few words | Levels 1–3 get very short episodes (5–6 lines) built on cognates and the emoji backdrop; the joke is visual |
| Punchline timing with synthetic voices | Authored pauses (`beat`) before gags; the learner can replay a line |
| Some short lines fail the voice checks (as in Level 9) | Phone-voice fallback, as today; episode lines are full sentences, which pass far more often than single words |
| Open-ended "use the word" can't be graded honestly offline | Controlled sentence builder with an accept list (type B) |
| Lucas as a presenter | Excluded until you approve him |
| Scope | 20 episodes × about 10 lines = about 200 new voice lines plus about 150 challenge items. Recording takes a few hours on the local GPU |

## 10. Three sample concepts

**1. Beginner: Level 2 (A1.1), "Le patron, c'est le chat"** · David (anchor) and Sarah (reporter)
A café in Lyon has a new boss. He's orange, he sleeps on the counter and he says "miaou". Six short lines with *c'est, il est, le café, bonjour*. Visual gag: the cat emoji wears a tiny tie on the backdrop. New word: *le chat*.

**2. A1/A2: Level 9 (A2.2), "Vingt minutes dans l'ascenseur !"** · Sarah (anchor) and David (reporter): full script below.

**3. Advanced: Level 18 (B1.1), "Mon chien parlera français"** · Sarah (anchor) and James (reporter)
A man is sure that if he talked to his dog only in French, the dog would one day answer him. Uses the conditionnel and *si + imparfait*: « Si mon chien parlait, il dirait… ». James turns to the camera: « Moi, je pense qu'il dirait : “Encore des croquettes, s'il vous plaît.” ». New words: *le chien, les croquettes*.

## 11. Full sample script: Level 9, "Vingt minutes dans l'ascenseur !"

**Episode:** Kami Info, Level 9 · **Headline:** « Vingt minutes dans l'ascenseur ! » (Twenty minutes in the lift!) · **Backdrop:** 🛗
**Anchor:** Sarah (calm, professional) · **Reporter:** David (can't believe it) · **Grammar focus:** ordinals (*troisième étage*), present tense, negation · **New words:** *le bouton* (the button), *appuyer sur* (to press)
Taught words it relies on (Levels 1–9): bonsoir, vraiment, drôle, monsieur, l'hôtel, la valise, pressé, la clé, la réception, la chambre, troisième, l'étage, monter, l'ascenseur, rester, une minute, vingt, enfin, quelqu'un, ça ne marche pas, bon séjour, l'escalier, prendre.

| # | Who | French | English | Face · gesture · cue |
|---|---|---|---|---|
| 1 | Sarah | Bonsoir et bienvenue à Kami Info ! | Good evening and welcome to Kami News! | happy · wave · sting ends |
| 2 | David | Bonsoir ! Ce soir, c'est vraiment drôle. | Good evening! Tonight, it's really funny. | encouraging · talk · turns to Sarah |
| 3 | Sarah | Un monsieur arrive à l'hôtel avec sa valise. Il est très pressé. | A man arrives at the hotel with his suitcase. He's in a big hurry. | neutral · explain · backdrop: 🧳 |
| 4 | David | Il prend la clé à la réception : chambre trois cent douze, troisième étage. | He takes the key at reception: room 312, third floor. | neutral · talk · backdrop: 🔑 |
| 5 | Sarah | Il monte dans l'ascenseur… | He gets into the lift… | thinking · explain · backdrop: 🛗 |
| 6 | David | …et il reste dans l'ascenseur. Une minute. Cinq minutes. Vingt minutes ! | …and he stays in the lift. One minute. Five minutes. Twenty minutes! | surprised · talk · ticker counts 1 → 20 |
| 7 | Sarah | Vingt minutes ? Vraiment ? | Twenty minutes? Really? | confused · think · turns to David |
| 8 | David | Il n'appuie pas sur le bouton ! | He doesn't press the button! | surprised · explain · **gag**, beat 1.2 s, camera push, Kami's eyes widen |
| 9 | Sarah | Enfin, quelqu'un appuie sur le bouton. | Finally, someone presses the button. | happy · talk |
| 10 | David | Et le monsieur dit : « Cet ascenseur, ça ne marche pas ! » | And the man says: "This lift doesn't work!" | confused · explain · backdrop: 🤷 |
| 11 | Sarah | Bon séjour, monsieur ! | Enjoy your stay, sir! | happy · wave at camera |
| 12 | David | Moi, ce soir, je prends l'escalier ! | Me, tonight, I'm taking the stairs! | happy · celebrate · sign-off |

Outro by score (Sarah): **high** « Super ! Vous pouvez présenter Kami Info ! » (Great! You could present Kami News!) · **mid** « Pas mal ! Encore un étage ! » (Not bad! One more floor!) · **low** « Encore une fois ? Moi, je prends l'escalier ! » (One more time? Me, I'm taking the stairs!). Unchecked: whether *super*, *présenter* and *encore une fois* are taught by Level 9; the compiler check in section 8 would catch it.

### Word Challenge (8 questions)

| # | Type | Question | Correct answer | Other choices / accepted |
|---|---|---|---|---|
| 1 | D. Choose the meaning | l'ascenseur | the lift | the stairs · the key · the room |
| 2 | A. Type the meaning | la clé | key | "the key", "a key" |
| 3 | C. Complete the sentence | Il n'_____ pas sur le bouton ! | appuie | monte · reste |
| 4 | G. True or false | Le monsieur reste deux minutes dans l'ascenseur. (The man stays two minutes in the lift.) | Faux (false) | it was twenty |
| 5 | F. Listening | 🔊 David: « Il n'appuie pas sur le bouton ! » What did he say? | He doesn't press the button! | He doesn't take the stairs! · He doesn't take the key! |
| 6 | E. Word order | ce soir · je · prends · l'escalier · Moi, | Moi, ce soir, je prends l'escalier ! | "Ce soir, je prends l'escalier !" also accepted |
| 7 | G. True or false | La chambre est au troisième étage. | Vrai (true) | |
| 8 | B. Use the word *appuyer* | Tiles: J' · appuie · sur · le · bouton · l'ascenseur · monte | J'appuie sur le bouton. | "Il appuie sur le bouton." if the tile "Il" is offered; distractors: monte, l'ascenseur |

The new words *le bouton* and *appuyer sur* enter review after the challenge.

## Decisions for you

1. Approve the concept, the screen layout and the animation sequence (sections 2–3).
2. Presenter rotation and keeping Lucas out (section 4).
3. Placement between Unit 2 and Unit 3, optional, not counted for level completion (section 6).
4. Rewards: reuse the conversation XP rule, no direct Sparks (section 7).
5. The one new question type: True / False (section 5).
6. The Level 9 sample script: tone, length and difficulty.
7. Order of work once approved: (a) data format and compiler checks, (b) screen and challenge with the Level 9 episode, phone-tested, (c) the other 19 episodes in batches, (d) voices.

## Changes made while building (after approval)

- **Words only from Units 1–2 of the level.** The episode opens after Unit 2, so the compiler now allows only words taught by Unit 2 of the episode's level (plus earlier levels and the episode's own new words). This applies to lines, closing lines, the headline, true/false statements, blank choices and tiles. An untaught word is now an error, not a warning.
- **Level 9 script reworded** to meet that rule. *Monter, la valise, pressé, une minute* and *bon séjour* are taught in Units 3–4, so the story became "Une heure dans l'ascenseur !": the man takes a single room for one night, stays in the lift for an hour, and *une femme* presses the button. The joke is unchanged.
- **Level 2 presenters** follow the rotation table (Tina and James), not the pair named in the sample concept.
- **Episodes 1–8 have no new words.** Their stories use taught words only, so no new vocabulary entries were needed at A1.
- **Release builds leave out unreviewed episodes** (`review: draft_ai`), in the compiler and again in the app.
