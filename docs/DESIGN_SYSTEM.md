# MultiLingo design system (M3 · WP2, Style B)

**Status: proposal for owner approval.** Tokens and components are in code. Existing screens still use the
M2 layouts and will be moved over in WP3, WP4 and WP7 once this direction is approved.

Direction: **Style B, the warm storybook game.** It uses friendly rounded shapes, a soft cream canvas, saturated
"game button" accents with a solid lip, and hand-painted characters (see
[character-preview/README.md](character-preview/README.md)). Kami, the violet-and-teal chameleon with an apricot
scarf, supplies the three brand hues.

## 1. Tokens: `ui/theme/Tokens.kt`

| Role | Light | Dark | Notes |
|---|---|---|---|
| primary | Violet600 `#5B3FD0` | Violet300 `#B9A8FF` | Kami's body; main actions, current node |
| secondary | Teal700 `#0E7377` | Teal300 `#6ED6D2` | Kami's belly; listening and speaking accents |
| tertiary | Apricot400 `#FFA45C` | `#FFC08A` | Kami's scarf; highlights and character rings |
| background | Cream50 `#FFF9F1` | Night950 `#13101F` | |
| surface / variant | White / Lilac100 | Night900 / Night800 | |
| success | Leaf700 `#1E7A4B` | Leaf300 | Correct answers, completed nodes |
| danger | Rose600 `#C92A52` | Rose300 (+ `onDanger`) | Wrong answers, quit |
| xp (text) | Gold700 `#9A6A00` | Gold400 | Readable as text on cream and white |
| star (fill) | Gold400 `#FFC53D` | Gold400 | Decorative only, never used for text |
| streak | Flame500 | `#FF8F4D` | Icon only |
| locked | Stone300 | Stone700 | |

- **High contrast** (Settings) swaps in black and white text and darker or brighter accents, and requires 7:1 for body text.
- **Spacing:** 2 · 4 · 8 · 12 · 16 · 24 · 32 · 48 dp (`Spacing.xxs … xxxl`).
- **Radius:** 4 · 8 · 12 · 16 · 24 dp, plus pill (`Radius.xs … xl`).
- **Motion:** 150 / 250 / 400 ms, with a 1.2 s pulse. Every animation is skipped when *Reduce motion* is on (`LocalReduceMotion`).
- **Sizes:**
  - 48 dp minimum touch target;
  - 4 dp button lip;
  - 72 dp map node;
  - portraits at 40, 64 and 120 dp.
- **Type:** Material 3 scale with heavier headline and title weights, and a bold, letter-spaced button label. Text follows the
  system font scale multiplied by the in-app text size.

**Contrast is enforced by a test.** `ThemeContrastTest` checks every text and background pair in light, dark, light+HC and dark+HC
against WCAG AA: 4.5:1 for body text, or 7:1 in HC, and 3:1 for icons. A palette change that breaks contrast fails the build's
unit tests.

## 2. Components

| Component | File | Use |
|---|---|---|
| `ChunkyButton` (primary, secondary, success, danger, outline) | components/Components.kt | Main actions; the lip sinks when pressed |
| `OptionCard` | Components.kt | Answer choices (idle, selected, correct, wrong) |
| `StarRating` | components/Game.kt | 0–3 stars; announced as "2 of 3 stars" |
| `ProgressRing` | Game.kt | Level progress, session counters; animated unless reduce-motion |
| `LessonNode` | Game.kt | Map stop: locked, available, current (pulses), completed + stars |
| `LevelBanner` | Game.kt | Level header on the map: "Level 3 · A1.1", title, progress ring |
| `CharacterFrame` | Game.kt | Round portrait; shows a coloured initial until the asset exists |
| `SpeechBubble` | Game.kt | Character (start side, with portrait) and learner (end side); mirrors in RTL |
| `KamiMessage` | Game.kt | Empty, error and tip states with Kami |
| `StatChip` | Game.kt | Streak and XP chips in the dashboard header |
| `ScreenScaffold`, `SectionCard`, `StatTile`, `Badge`, `Tag`, `ToggleRow` | components/Design.kt | Unchanged from M2 |

Rules for components:

- **Components contain no user-facing English.** Visible text is a parameter, so the screen supplies it, localised in WP9.
  Accessibility phrases come from `res/values/strings.xml` (`a11y_*`).
- **Colour never carries meaning alone.** Node state also changes the icon (lock, book, check) and the TalkBack label. Correct
  and wrong answers also change icon and text.
- **Layouts use start and end, never left and right,** so Urdu (RTL) mirrors correctly.

## 3. Gallery (debug builds only)

`app/src/debug/.../DesignGalleryActivity.kt` shows every token and component. It is not included in release builds.

```
adb shell am start -n com.multilingo.app/.debug.DesignGalleryActivity -e theme light   # or: -e theme dark  -e hc true
```

Review screenshots are saved locally in `qa-evidence/m3-wp2/` (git-ignored).

## 4. Open points for approval

1. **Palette:** violet primary, teal secondary, apricot accents, and a cream canvas in light mode.
2. **Dark mode:** a deep indigo canvas with pastel accents. The "tip" card in dark mode (a brown apricot container) may be
   tuned after review.
3. **Kami in `KamiMessage`:** it currently shows a placeholder "K". It will use Kami's artwork after the character preview is
   approved.
