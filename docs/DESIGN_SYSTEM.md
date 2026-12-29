# MultiLingo design system (M3)

**Status:** the code implements the owner's M3 direction (2026-11-26): a clean, modern interface inspired by
Facebook and LinkedIn. The characters bring the personality; the UI brings clarity. Light and dark themes share one
component set. The stickman characters are **waiting for approval** of the comparison sheet
([design-preview/characters.jpg](design-preview/characters.jpg)).

> This replaces the earlier "Style B, warm storybook" proposal from WP2 (commit `e1ea385`), which the owner did not take forward.

## 1. Colour tokens: `ui/theme/Tokens.kt` and `Theme.kt`

| Role | Light | Dark | Use |
|---|---|---|---|
| background | Canvas `#F4F6F9` (very light neutral) | Ink950 `#13171C` (charcoal) | App canvas |
| surface | White | Ink900 `#1B2027` | Cards, sheets, top and bottom bars |
| surfaceVariant | Grey50 `#F0F2F5` | Ink800 `#29303A` | Inputs, light fills, progress tracks |
| outline | Grey200 `#DDE1E6` | Ink700 `#353D48` | 1 dp hairline borders |
| text | Grey900 `#1F2933` | Ink100 `#E7EAEE` | Body and headings |
| muted text | Grey600 `#5B6472` | Ink300 `#A9B2BE` | Secondary text, captions |
| primary | Blue600 `#2B65D9` | Blue300 `#7FAAFF` | Main actions, current lesson |
| secondary | Green700 `#1C7A52` | Green300 `#63CF9C` | Success, positive progress |
| tertiary | Violet600 `#6548D6` | Violet300 `#BBA9FF` | Kami: tips, guide, achievements |
| tertiaryContainer (tip card) | Violet50 `#F0ECFD` | Violet800d `#2B2747` | **Dark tip card fixed: muted violet, no longer muddy brown** |
| danger | Red600 | Red300 | Wrong answers, destructive actions |
| xp / star / streak | Amber700 / Amber300 / Orange500 `#E8640E` | Amber300 / Amber300 / `#FF9150` | Icons and XP text |

- **High contrast** (Settings) uses black and white text and stronger accents.
- **Contrast is tested.** `ThemeContrastTest` checks every text and background pair in light, dark, light+HC and dark+HC.
  Body text must reach 4.5:1 (7:1 in HC) and icons 3:1. In M3 the streak orange was darkened from `#F2711C` to
  `#E8640E` to reach 3:1 on white.
- **Spacing:** 2 · 4 · 8 · 12 · 16 · 24 · 32 · 48 dp.
- **Radius:** 4 · 8 · 12 · 16 · 24 dp. Cards and buttons use 12 dp: rounded, but not too much.
- **Motion:** 150 / 250 / 400 ms. All of it is skipped when *Reduce motion* is on.
- **Type:** the Material 3 scale with semibold headings and sentence-case buttons. It follows the system font scale
  multiplied by the in-app text size.

## 2. Components

| Component | File | Notes |
|---|---|---|
| `ChunkyButton` (primary, secondary, success, danger, outline) | components/Components.kt | Flat, 12 dp, sentence case. The name is kept from M2. |
| `OptionCard`, `ProgressBar`, `SpeakerButton`, `StatPill`, `MessageState`, `LoadingState` | Components.kt | |
| `ScreenScaffold`, `SectionCard`, `StatTile`, `Badge`, `Tag`, `ToggleRow` | components/Design.kt | White "feed card" with a hairline border and no elevation |
| `StarRating`, `ProgressRing`, `LessonNode`, `LevelBanner`, `SpeechBubble`, `KamiMessage`, `StatChip` | components/Game.kt | Used by the map, lessons and conversations |
| `Stickman`, `CharacterAvatar`, `Kami`, `KamiAvatar` | characters/Stickman.kt | See §3 |

Rules:
- **No interface text in components.** Visible text is a parameter, and accessibility phrases are resources (`a11y_*`).
  `HardcodedStringsTest` fails the build if an English literal appears in any UI parameter or user-facing message (§4).
- **Colour never carries meaning alone.** State also changes the icon and the TalkBack label.
- **Use start and end, never left and right,** so RTL interfaces mirror correctly.
- **Everyday screens stay simple.** The learning map may be more visual. Characters support a screen; they don't take
  it over.

## 3. Characters (pending approval)

One code-drawn rig serves every human character, with no image assets. The parts are a head, a torso, two-segment arms
and legs, flat fills, and a clean outline. Body type, height, hair, clothes and accessories are parameters (`Look`).
Expressions (7) and poses (6) are data, so outfits for professions are new parameters, not new artwork.

| Character | Build | Notes |
|---|---|---|
| Tina | Slim | Curly hair in a puff, round glasses, mustard top |
| Sarah | Average | Blonde bob, coral top, skirt |
| James | Slim, tall | Ginger hair, short beard, light blue top |
| David | Heavier | Short grey hair, teal top |
| Lucas | Child | Messy dark hair, green top, shorts |
| Kami | Mascot | Violet chameleon, teal belly, apricot scarf; poses: sit, wave, cheer |

- **Expressions:** neutral, happy, sad, confused, thinking, surprised, encouraging.
- **Poses:** idle, wave, talk, explain, think, celebrate.

**The full expression and pose library is not produced until the owner approves the comparison sheet.**

### Animation rig (`characters/Rig.kt`)

Animation-friendliness is a core requirement. There is one rig for all humans and a small one for Kami. Nothing is
built per character.

| Part | How it works |
|---|---|
| Skeleton | Head ─[neck]─ torso ─[shoulder]─ upper arm ─[elbow]─ forearm; torso ─[hip]─ thigh ─[knee]─ shin ─ shoe |
| `Joints` | Angles at the pivots (0° = straight down, + = outward, the same on both sides), upper-body `lean` around the hips, head tilt around the `neck`, and `bob` |
| `Proportions` | Limb lengths and widths computed from height, build and the child flag with one formula. Slim, average, heavier and child bodies share all motion code. |
| `Motion` | A pure function from time to `Joints`. Today: `IDLE` (breathing, weight shift, head sway), `WALK` (front-view step cycle), `WAVE`. They loop seamlessly (`RigTest`). |
| Natural movement | Linked parts follow each other with small delays (forearm after upper arm, head after body), and lifts ease in and out. Every term is a whole number of cycles per loop, so there is no jump when the loop restarts. |
| `MotionStyle` | Amplitudes per body, derived from the look: heavier bodies sway and settle more; children bounce and swing more. The code and timing are the same for everyone. |
| Face | Interchangeable eyes, brows and mouth chosen by `Expression`; `blinkAt` adds staggered blinks |
| Kami (current, **not final**) | `KamiJoints`: two single-segment arms, head tilt, tail wag, body bob, blink. `KamiMotion`: `SIT`, `WAVE`, `CHEER`. Being redesigned (below). |
| Accessibility | With *Reduce motion* on, each motion shows its still key pose |

- **API:** `AnimatedStickman(look, Motion.WALK)`, `StickmanFrame(look, joints = …)`, `AnimatedKami(KamiMotion.CHEER)`.
- **No image assets:** everything is drawn with Canvas, so the cost is a few dozen draw calls per character.
- **Still to come, after approval:** listen, talk (mouth cycle), think, celebrate and the full expression set in motion.
  These are new `Motion` entries, not new artwork.
- **Debug demos:** `screen=animation` plays the motions live (`t=<s>` freezes the clock), and `screen=frames` shows six
  frames per cycle. `tools/qa/animation_capture.py` records an MP4 and looping GIFs.

### Kami redesign: three concepts (owner review, debug builds only)

The owner asked for a stronger mascot. Three concepts are in `debug/KamiConcepts.kt`. They share one small pose
model (`KamiPose`: bob, squash and stretch, head tilt, gaze, eyelids, two arms, tail wag) and three animations
(`KamiAnim`: an idle with breathing, glances, blinks and a trailing tail; a wave; a cheer with crouch, jump and land).
Each concept has only its own drawing. Moods: happy, encouraging, curious, confused.

| Concept | Look | Strengths | Risks |
|---|---|---|---|
| A · Classic | 3/4 view; violet and teal; apricot head crest; two big eyes; curled tail | Keeps today's identity, simplified | Busiest silhouette of the three |
| B · Big-eyed | Front-facing; large head and very large eyes; casque bumps; colour shifts with mood (a chameleon trait) | Clearest expressions; readable at 24 dp | Less obviously a chameleon from far away |
| C · Minimal | Flat profile without outlines, in app blue; one apricot-ringed eye; casque; spiral tail | Fits the professional UI; logo-like | Less expressive; one eye limits emotion |

- **Review screens:** `screen=kami` (all three beside the people, with avatars at 24, 40 and 56 dp and the moods) and
  `screen=kamianim&concept=A|B|C`.
- **Next:** the chosen concept moves to `ui/characters` and replaces the current Kami.

## 4. Localisation rules (WP9a)

- **Interface text** lives in `res/values/strings.xml`. Placeholders are numbered (`%1$s`) and counts use `<plurals>`.
- **Course content** (words, sentences, grammar, scenarios) comes from the content packs, in the explanation language.
  It is never in `strings.xml`.
- **Code outside the UI returns codes or `UiText`, never English:**
  - the domain layer returns `Instruction`, `GradeNote` and achievement ids;
  - the network, sync and view-model layers return `UiText`.
- **Interface language:** `LanguagePrefs.ui` is applied by `AppLocale` in `MainActivity.attachBaseContext`. It is
  independent of the learning, native, explanation and pronunciation languages.
- **Server text is not localised yet:** server validation errors, AI tutor replies and AI scenario replies are
  still English (WP9b).
- **Pseudo-locales** (debug builds only): pick `en-XA` (long accented text) or `ar-XB` (RTL) as the app interface
  language in Profile.

## 5. Previews (debug builds only)

`DesignGalleryActivity` shows the tokens, the components, the character sheet and static mock-ups of the redesigned
screens:

```
adb shell am start -n com.dgs.learn.languages/com.multilingo.app.debug.DesignGalleryActivity -e theme light|dark -e screen gallery|characters|home|map|lesson|vocab|conversation|tutor|profile
.tools/comfy_env/.venv/Scripts/python tools/qa/design_previews.py [screen ...]   # light+dark sheets → docs/design-preview/
```
