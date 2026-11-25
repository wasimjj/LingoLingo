# Content format 2

Authored as YAML under `content/<course>/` and compiled by `tools/content/compile.py` into one JSON pack per stage (`content-packs/build/<course>-stageNN.json`) plus `index.json`. Adding a language, level or word needs no code change.

```
content/fr/
  course.yaml            course metadata and stages
  levels/level-01.yaml   one file per level (units, sentences)
  vocab/*.yaml           vocabulary entries (any number of files)
```

## course.yaml

```yaml
format: 2
id: fr
version: 1                       # bump when published content changes; clients re-download packs
title: {en: French, ur: فرانسیسی}
native_title: Français
locale: fr-FR
flag: 🇫🇷
native_langs: [en, ur]           # languages explanations and translations are written in; must include en
stages:
  - ordinal: 1
    title: {en: Absolute Beginner}
    cefr: [Pre-A1, A1.1]
```

## levels/level-NN.yaml

```yaml
id: fr.l01                       # <course>.l<two-digit ordinal>
ordinal: 1                       # consecutive from 1
stage: 1
cefr: Pre-A1                     # Pre-A1, A1.1 … C1.2, C2
title: {en: Bonjour!}
description: {en: Greetings, people and something to eat.}
units:
  - id: fr.l01.u1                # must start with the level id
    kind: core                   # core | grammar | speaking | story | scenario | checkpoint
    title: {en: Greetings}
    tip: {en: "French nouns are masculine or feminine."}
    words: [fr.v.bonjour, fr.v.merci]      # vocab ids; core units need at least 2
    sentences:
      - text: Bonjour, madame
        tr: {en: "Hello, madam", ur: "سلام، محترمہ"}
        alt: {en: ["Good morning, madam"], target: []}
```

## vocab/*.yaml

```yaml
- id: fr.v.bonjour
  text: bonjour                  # as displayed and spoken (with article for nouns, e.g. "le pain")
  pos: expression                # noun, verb, adjective, adverb, pronoun, determiner, preposition,
                                 # conjunction, interjection, number, phrase, expression
  gender: m                      # m | f | mf (nouns)
  plural: les bonjours           # optional
  ipa: bɔ̃.ʒuʁ
  syllables: [bon, jour]
  stress: 1                      # index into syllables
  gloss: {en: [hello, good morning], ur: [سلام, صبح بخیر]}
  respelling: {en: bohn-ZHOOR, ur: بوں-ژور}   # pronunciation in the learner's own script
  emoji: 👋
  review: draft_ai               # draft_ai | draft_human | reviewed | published
```

## Validation rules

| Rule | Severity |
|---|---|
| Unique IDs, valid references, consecutive level ordinals, known stage, CEFR band, unit kind and part of speech | error |
| An English (`en`) title, gloss and translation everywhere | error |
| Other native languages missing on draft items | warning |
| `published` vocab: IPA, plus a gloss and respelling for **every** native language | error |
| Syllable stress index within range | error |

Only `published` content is meant to ship (enforced in the app from Milestone 2). Content written with AI help starts as `draft_ai` and must be reviewed by a person.
