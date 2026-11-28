# Content format 3 (language-pair aware)

A **course** teaches one *learning language*. Everything written in the learner's language lives in separate **overlays**, one per *explanation language*. The same course therefore serves English speakers, Urdu speakers, French speakers… without copying it. The compiler builds one self-contained pack per **(course, explanation language, stage)**.

```
content/
  languages.yaml                 language registry (BCP 47 codes, script, direction, TTS locale)
  fr/                            course "fr" (learning French)
    course.yaml                  learning language, version, stages, shipping explanation languages
    vocab/*.yaml                 vocabulary: French only (IPA, syllables, gender, plural, register…)
    sentences/*.yaml             sentences: French only
    grammar/*.yaml               grammar topics: structure + example sentence ids
    levels/level-NN.yaml         level → units → lessons, level test
    scenarios/*.yaml             interactive scenarios (WP4)
    i18n/en/*.yaml               English: titles, glosses, translations, grammar explanations
    i18n/ur/*.yaml               Urdu: same keys (deferred; builds as an incomplete pack)
    pron/en.yaml                 pronunciation guides written for English speakers
    pron/ur.yaml                 … for Urdu speakers (in Urdu script)
    ipa-notes.yaml               IPA entries that intentionally differ from espeak-ng, with reasons
```

Compiled output: `content-packs/build/<course>-<explain>-s<NN>.json` and `index.json` (the registry, courses with per-pair coverage, and packs with SHA-256 checksums).

## Language roles

| Role | Where it is used | Stored as |
|---|---|---|
| Learning language | The course being studied (`course.yaml: target`) | Enrollment (`course_id`) |
| Native language | Default for the next two roles; used by the tutor | `profile.native_lang` |
| Interface language | App UI text (Android resources) | `profile.ui_lang` |
| Translation / explanation language | Which `i18n/<lang>` overlay is used | `profile.translation_lang` (null means native) |
| Pronunciation explanation language | Which `pron/<lang>.yaml` guide is used | `profile.pronunciation_lang` (null means native) |

If the preferred explanation language has no complete pack, the app falls back to native, then interface, then any available language. It never falls back to the learning language itself.

## Source files (learning language only)

```yaml
# vocab/l01.yaml
- id: fr.v.bonjour
  text: bonjour              # as written and spoken (nouns include the article: "le prénom")
  pos: interjection          # noun verb adjective adverb pronoun determiner preposition conjunction
                             # interjection number phrase expression
  gender: m                  # m | f | mf (nouns)
  plural: les prénoms        # optional
  feminine: grande           # optional feminine form (adjectives, some nouns) …
  feminine_ipa: ɡʁɑ̃d         # … and its IPA
  register: neutral          # neutral | formal | informal
  ipa: bɔ̃.ʒuʁ                # bare broad IPA, syllables separated by "." (no slashes)
  syllables: [bon, jour]     # spoken syllables in learning-language spelling
  stress: 1                  # index of the stressed syllable
  emoji: "👋"                 # picture for picture exercises (optional)
  examples: [fr.s.bonjour-madame]   # sentence ids
  expressions: []            # sentence ids of common expressions using the word
  related: [fr.v.bonsoir]    # vocab ids
  audio: tts                 # tts = device text-to-speech (no recorded audio yet)
  review: draft_ai           # draft_ai | draft_human | reviewed | published

# sentences/l01.yaml
- {id: fr.s.tu-es-mon-ami, text: "Tu es mon ami.", alt: ["Tu es mon amie."]}   # alt: other correct French

# grammar/a1.yaml
- {id: fr.g.tu-vous, cefr: Pre-A1, examples: [fr.s.comment-tu-t-appelles]}
```

```yaml
# levels/level-01.yaml
id: fr.l01                   # <course>.l<NN>
ordinal: 1                   # consecutive from 1
stage: 1
cefr: Pre-A1
units:
  - id: fr.l01.u1            # <level>.u<n>, in order
    grammar: [fr.g.tu-vous]
    lessons:
      - {id: fr.l01.u1.k1, kind: learn, vocab: [...], sentences: [...]}   # <unit>.k<n>
      - {id: fr.l01.u1.k4, kind: listening}     # no items = all earlier items of the unit
      - {id: fr.l01.u1.k5, kind: checkpoint}    # no items = the whole unit so far
scenarios: []                # scenario ids unlocked by this level
test: {pass_mark: 80}        # level test, generated from every item of the level
```

Lesson kinds: `learn`, `practice` (each needs at least 2 vocab items), `listening`, `speaking`, `review`, `checkpoint`. `review` and `checkpoint` cannot be the first lesson of a unit.

## Overlays (one folder per explanation language)

Keys are content ids. Only the fields listed are allowed.

| Entity | Fields | Required in a shipping language |
|---|---|---|
| course `fr` | title, description | – |
| stage `fr.s01` | title, description | title |
| level `fr.l01` | title, description, goals | title |
| unit `fr.l01.u1` | title, description, tip, goals | title |
| lesson `fr.l01.u1.k1` | title | – |
| vocab | gloss (list; first = main), note, usage | gloss |
| sentence | tr, alt (list of other accepted translations), note | tr |
| grammar | title, summary, body (Markdown) | title, body |
| scenario | see WP4 | title, description |

```yaml
# i18n/en/vocab-l01.yaml
fr.v.salut:
  gloss: [hi, hello, bye]
  usage: Informal. Fine with friends; not with a shop assistant.
```

`pron/<lang>.yaml` holds `general` notes (stress rules, symbol key, liaison) and `entries`, per vocab id: `respelling` (in the reader's own script and spelling habits, with the stressed syllable in CAPITALS where that convention exists) and an optional `stress` note.

**YAML tip:** use block style or quotes for prose. In `{a: b}` flow style, an unquoted comma, colon or `?` breaks the line.

## Scenarios

Scenarios live in `scenarios/*.yaml` (learning language only: character lines, accepted replies with `*` wildcards, keyword groups) with texts for learners in `i18n/<lang>/scenarios-*.yaml` (title, context, characters, objectives, a translation of every character line, a hint for every turn).

The full schema is documented at the top of `tools/content/scenarios.py`. The validator rejects:
- unknown characters, turns or vocabulary;
- unreachable turns, or turns that can never reach an end;
- objectives no reply can meet;
- non-string reply ids (YAML reads `yes`, `no`, `on` and `off` as booleans; use names like `say_yes`);
- missing translations in shipping languages.

Scenarios attach automatically to the level given in `unlock_level`.

## Learning outcomes (`goals`) and review states

Levels and units can list learning outcomes ("After this unit you can…"). Each outcome has its own review state:

```yaml
fr.l01.u1:
  title: Hello and goodbye
  goals:
    - {id: g1, review: draft_ai, text: "Greet people", suggest: "Greet people and say goodbye", why: "Covers the whole unit"}
    - {id: g2, review: reviewed, approved: "<hash of the approved text>", text: "Thank someone"}
```

- States: `draft_ai`, `draft_human`, `reviewed`, `published`. A plain string, or a goal without `review`, counts as `draft_ai`, so unreviewed text is never published by default.
- Only `reviewed` and `published` outcomes may appear in release builds. `compile.py --release` leaves the others out of the packs completely; debug builds may show drafts marked as unapproved.
- Packs carry `outcomes: [{text, review}]` for levels and units. The level's plain `goals` list (read by older app versions) holds approved outcomes only.
- `compile.py --report` lists every outcome still waiting for review.
- Review: `tools/content/outcomes.py page` writes `docs/outcome-review.html`, where the owner decides each outcome separately. `outcomes.py approve|publish|withdraw REF` applies one decision to one outcome, only on the owner's explicit instruction.
- A REF contains a hash of the wording the owner saw; a different wording is refused. An approved outcome stores that hash in `approved`, so editing its text, or typing `review: reviewed` by hand, is a compile error.
- Each outcome stays on one line and keeps its `id`. `suggest` and `why` are for the review only and never reach a pack.
- Release builds compile their own packs (`content-packs/release`, pack header `release: true`). Gradle then runs `compile.py --verify-release` on the folder it bundles and fails the build on any unapproved outcome. The app also drops unapproved outcomes from every pack it loads in a release build. A production server must serve `content-packs/release`, not the development packs in `content-packs/build`.
- A level with no grammar topics has no CEFR coverage (`coverage: []`). The app then shows no CEFR label for it.

## Computed unit and level facts

The compiler derives these from the content; they are never typed by hand:

| Pack field | Meaning |
|---|---|
| unit `new_vocab`, `new_sentences` | Items whose **first** appearance in course order is in this unit (re-used items are not counted again) |
| unit `situations` | Scenarios of the unit's level that use at least one of the unit's words |
| level `coverage` | CEFR bands of the grammar topics the level teaches (A1.1 and A1.2 → A1), in CEFR order. The app says "Covers parts of …"; a level is never presented as a CEFR level. Practice scenarios are not counted |

The compiler warns when a level's hand-written `cefr` band is not among its computed coverage. `--report` regenerates [CEFR_COVERAGE.md](CEFR_COVERAGE.md).

## Validation

`server\.venv\Scripts\python tools\content\compile.py [--check] [--report] [--release] [--verify-release DIR]`

| Rule | Severity |
|---|---|
| Registry codes, ids, references, ordinals, CEFR bands, lesson kinds, POS, register | error |
| Overlay keys must exist; fields must be allowed for the entity | error |
| Shipping languages (`explain_langs`): every required field translated | error |
| Other overlay languages: missing fields | warning (pack built with `complete: false`) |
| IPA and syllables missing | warning on drafts, error once `reviewed`/`published` |
| No pronunciation guide in a shipping language | warning (the app shows "not available yet") |

`server\.venv\Scripts\python tools\content\check_ipa.py fr` compares every IPA transcription with **espeak-ng**, a free tool used only on the dev machine. Each difference must be fixed or recorded in `ipa-notes.yaml` with a reason.

## Honesty rules

- Content written with AI help is `draft_ai` until a person reviews it.
- Audio is device text-to-speech (`audio: tts`). The app says so; it never claims recorded native audio.
- Missing IPA or pronunciation guides are shown as unavailable, never guessed at runtime.
