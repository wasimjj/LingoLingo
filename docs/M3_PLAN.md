# M3 — Audit (WP1) and execution plan

Status: **approved 2026-11-26** (decisions in §2). No code had changed for M3 when this plan was written. Baseline at tag `m2` (2026-11-26):
- working tree clean;
- server and content tests 54/54;
- Android unit tests 50/50;
- lint 0 errors.

## 1. Prioritized M2 issue report

Severity:
- **P0** — wrong data or broken trust; fix before any UI work.
- **P1** — fix in M3.
- **P2** — fix in M3 if time allows.

| # | Sev | Issue | Evidence | Proposed fix |
|---|---|---|---|---|
| 1 | P0 | **Best scores can go down after sync.** Lesson, level-test and scenario records use whole-record "newest wins". If a device practises a lesson later and scores lower, that record overwrites a higher best (and completion count) from another device. This feeds stars, "perfect lesson" achievements and stats. | `RecordSync.applyRemote`, `api/sync.py` (row-level last-writer-wins for every kind) | Per-kind merge rules on both client and server: `best`, `stars`, `n` and `passed` merge by maximum or logical OR, and are never replaced by a lower value. Last-writer-wins stays for SRS and prefs. Tests with two devices. |
| 2 | P0 | **Automation earned a real achievement.** My M2 UI script sent a tutor message from the shared emulator account (`emu-test@example.com`), which unlocked "Curious". | Server `ai_usage` row 2026-11-25 22:39 UTC | QA runs use only a fresh app install (`pm clear`) and throwaway accounts (`qa-<timestamp>@example.invalid`), never a person's account. A script (`scripts/qa-emulator.ps1`) does setup and cleanup. I'd also like to reset the polluted emulator test data. **Needs your OK, because it deletes data (although it is a test account I created).** |
| 3 | P1 | **Scenario XP can be farmed.** Every replay awards 15 + 5 per star, and the AI mode awards 15 XP even at 0%. | `AppViewModel.saveScenario` | Full XP the first time and on a better score; small practice XP (5) for replays. AI mode gives XP only when at least one objective is met. |
| 4 | P1 | **About 250 interface strings are hardcoded in English.** 116 `Text("…")` literals in 12 UI files, plus button labels, content descriptions, exercise instructions and grading notes in `domain/` (16), achievement titles, and server error messages shown to users. | grep of `ui/`, `domain/`, `api/ai.py` | WP9: Android string resources plus codes from `domain/` and the server (no English in logic). Per-app locale via a small `attachBaseContext` wrapper, so no AppCompat dependency. English is the base; a pseudo-locale proves nothing is hardcoded. |
| 5 | P1 | **Draft status is shown to every learner** ("draft content" tag), but nothing is reviewed. French items rely on the default `draft_ai`; Spanish and German are `draft_human`. | `VocabScreen`, content YAML | Learners see no review badge. A hidden **reviewer mode** in Settings shows status on words, sentences, scenarios and grammar, with counts by status. Never show "verified by native speaker" unless the status is `reviewed` or `published`. |
| 6 | P1 | **Tutor "verified" corrections are narrow.** Only whole-sentence near-misses and missing accents are checked against content. Typo corrections against long sentences (up to 2 edits) could flag an intentionally different sentence. AI corrections are correctly labelled unverified. | `tutor.py content_corrections` | Keep the label system. Limit "typo" verification to messages without any exact content word mismatch, and add golden tests with false-positive cases. |
| 7 | P2 | **Tablet and landscape layouts are untested.** Screens cap width at 640 dp, but the M2 checks were phone-portrait only. | M2 emulator runs | Add a tablet AVD and a landscape run to WP10. |
| 8 | P2 | **Sync is effectively per-account.** Progress records sync to the first profile only, so family profiles don't have separate progress on the device. | `ApiClient` uses `profiles[0]` | Out of scope unless you want it; documented. |
| 9 | OK | **Mistake clearing cannot be undone by sync.** Tombstones work, and a two-device test passes. | `RecordSyncTest`, `test_sync_records` | Keep; add one more case for a re-miss after clearing. |
| 10 | OK | **Migration and offline still work.** M1 profiles migrate; packs are bundled. | tests plus an M2 emulator run | Re-verify in WP10 after the UI changes. |
| 11 | OK | **The repository is clean.** No large files tracked (largest is a 200 KB contact sheet); `kokoro_env/`, models, `.env` and `assets-src/` are ignored. | `git status`, `git check-ignore` | Keep. |

## 2. Owner decisions (2026-11-26)

1. **Five characters, three body types:**
   - Tina (woman);
   - Sarah (woman);
   - James (man);
   - David (man);
   - Lucas (child).

   They should look distinct but share one consistent art direction. They stay generic: professions, personalities and scenario roles come later.
2. **Art direction B:** 2D storybook. Polished, friendly, colourful and expressive, with consistent proportions and clean outlines, like a premium educational adventure game. **A preview of all five characters together needs approval before the full asset library.**
3. **Kami the chameleon stays as the brand mascot.** Kami guides the learning journey, achievements, tips and progress, redrawn in Style B. Human characters appear in lessons and real-world scenarios.
4. **Emulator cleanup approved:** reset the emulator app and delete the `emu-test@example.com` test account data. Confirm first that it is only the local test environment, and keep the test evidence.
5. All work stays local and free.

## 3. Design direction (Style B)

> **Superseded (2026-11-26, owner's final M3 decisions):** clean, modern Facebook/LinkedIn-style UI with light and dark
> themes; simple stickman characters drawn in code; Kami kept and simplified. See [DESIGN_SYSTEM.md](DESIGN_SYSTEM.md) and the
> status table in [DEVELOPMENT_ROADMAP.md](DEVELOPMENT_ROADMAP.md#m3--clean-redesign-characters-and-localisation--l--in-progress).
> The text below is kept as the record of the earlier proposal.

- **Identity:** "warm storybook game". It takes Direction B's violet, teal and apricot palette:
  - primary violet `#6A4FD8`;
  - teal `#1FA3A3`;
  - apricot accent `#FFB070`;
  - success `#2E9E6B`, danger `#E0506A`;
  - warm cream backgrounds (light) and deep indigo (dark).

  All text and background pairs must meet WCAG AA, checked by a unit test on the tokens.
- **Typography:** the system font scale with a rounded, friendly weight hierarchy (display, title, body, label) and an optional dyslexia-friendly font later. No downloaded fonts unless they are freely licensed and bundled (OFL).
- **Tokens:** colours, spacing (4, 8, 12, 16, 24, 32), corner radii (8, 12, 16, 24), elevation and motion durations live in one `DesignTokens` object. Components read only tokens. Reduce-motion is respected everywhere.
- **Core components first:** primary/secondary/quiet buttons, cards, a progress ring and bar, a star rating, a lesson node (locked, available, current, completed with stars), level banner, stat chip, character frame (portrait or full body, with expression), speech bubble, and empty/error/loading states.

## 4. Level progression proposal (WP4)

The content model already has course → stage → level → unit → lesson. I'll keep every id and the progress records, and change only how they are shown.

| Shown as | Content entity | Example |
|---|---|---|
| **Stage** (map region) | `stage` (course.yaml) | Stage 1 · Absolute Beginner |
| **Level** (map island) with a CEFR band tag | `level` | Level 3 · "Family and friends" · **A1.1** |
| **Chapter** | `unit` | Unit 2 · People |
| **Lesson node** with 0–3 stars | `lesson` | learn, practice, listening, speaking, review, checkpoint |
| **Gate** | level test | pass mark 80%, unlocks the next level |

**CEFR mapping**, from the content and not invented:

| Levels | CEFR band |
|---|---|
| 1–2 | Pre-A1 |
| 3 | A1.1 |
| 4 | A1.2 |
| 5 | A2.1 |

Levels are not CEFR levels. The map shows the band as a tag, and the progress screen keeps its "not an official exam" note.

**Stars,** derived from the existing best accuracy:

| Best accuracy | Stars |
|---|---|
| any completion | 1 |
| ≥ 80% | 2 |
| 100% | 3 |

No new data is needed, so existing progress shows stars immediately.

## 5. Characters (WP5) and roles (WP6)

**Assets per character:**
- full body and portrait;
- 7 expressions (neutral, happy, sad, confused, thinking, surprised, encouraging);
- 5 poses (idle, listening, talking, celebrating, explaining).

Neutral base clothing, transparent PNG, then WebP for the app. Pipeline: ComfyUI with Direction B's style.
1. One canonical reference image per character.
2. Expressions and poses generated from that reference (reference-image editing in the local FLUX 3 Klein model, checked first).
3. Background removal (a local model, with its licence checked).
4. Manual QA on a contact sheet.

Layered artwork (separate mouth and eyes) is a stretch goal. M3 ships static states plus simple transitions such as crossfade, bob and blink, which need no animation engine.

**Roles as configuration:**

```yaml
# content/shared/characters.yaml
- id: tina
  build: adult_f
  assets: {portrait: chars/tina/portrait, body: chars/tina/body}
  expressions: [neutral, happy, sad, confused, thinking, surprised, encouraging]
  poses: [idle, listening, talking, celebrating, explaining]

# content/shared/roles.yaml
- id: role.baker
  outfit: apron_white          # outfit overlay (later), or a tint and props for now
  props: [baguette]
  environment: bakery
- id: role.waiter
  outfit: waiter_black
  environment: cafe
```

Scenario characters then reference a cast member and a role, for example `characters: [{id: waiter, cast: james, role: role.waiter}]`. Role names and descriptions live in the i18n overlays.

**M3 demo:** 3 roles (waiter, baker, receptionist) on 2 characters, with no new professions artwork beyond a simple outfit tint and badge.

## 6. Execution plan

| Order | WP | What | Size | Depends on |
|---|---|---|---|---|
| 1 | WP1b | Fix P0 issues 1–2, plus P1 issue 3 (merge rules, QA isolation, XP rules) with tests | M | — |
| 2 | WP2 | Design spec (`docs/DESIGN_SYSTEM.md`), tokens, about 12 core components, a contrast test, a preview gallery screen in debug builds | M | your design OK |
| 3 | WP9a | Localization foundation: string resources, domain codes, locale wrapper. Done **before** the screen redesign so new screens use resources from the start. | M | WP2 |
| 4 | WP3 | Home dashboard and navigation review (likely: Home, Learn map, Practice, Tutor, Me stays; less on Home) | M | WP2, WP9a |
| 5 | WP4 | Learning map: stages, levels, chapters, nodes, stars, gates, resume | L | WP2 |
| 6 | WP5 | Characters: **line-up preview of the five characters and Kami for approval** → expressions and poses → background removal → export | L (mostly art review) | approval of the preview |
| 7 | WP6 | Cast and role configuration in content, compiler validation, app renderer, 3 demo roles in scenarios | M | WP5 |
| 8 | WP7 | Lesson intro, vocabulary cards, word page, grammar sheet, exercises, speaking placeholder, conversation and tutor screens with characters, results | L | WP2–WP6 |
| 9 | WP8 | Achievements and analytics presentation; legitimate-activity rules and tests | M | WP1b |
| 10 | WP9b | Migrate the remaining strings; reviewer mode for draft status | M | WP9a |
| 11 | WP10 | Regression: tests, phone and tablet AVDs, landscape, offline, migration from M1 and M2 data, QA isolation; docs and roadmap; tag `m3` | M | all |

Each work package ends with a report, screenshots and a commit. Before WP5's full asset set I'll stop for your review of the reference sheets, as the brief asks.

**Estimated effort:** several working sessions. WP4, WP5 and WP7 are the largest, and character consistency on an 8 GB GPU is the main risk.

**Dependencies to add:** none planned. Navigation and Compose are already present; localization and animation use the platform and Compose. The background-removal model (local, free) will be checked for licence before use.
