# Sentence variety: audit and proposal

Status: **proposal only.** None of these sentences is in the course. All are written by Claude (AI) and **not checked by a
native French speaker**; each needs that check, and your approval, before it is added.

## Audit (tools/content/repetition.py on content-packs/build/fr-en-s01.json, 2026-12-07)

| Check | Result |
|---|---|
| Exact duplicate sentences (different ids, same words) | none |
| Most meetings with one sentence in one unit (first try) | 5; no sentence over the limit of 6 |
| Near duplicates (one word apart) | 8 pairs, all deliberate pattern swaps (e.g. "Deux cafés / Deux croissants, s'il vous plaît") |
| Units where half the new sentences start the same way | none |
| Words never used in any sentence | 3: arriver, partir, la carte bancaire |
| Words used in sentences of one unit only | **139 of 222** |
| Median sentence length by level | L1 3 words, L2 4, L3 4, L4 5, L5 6 |

The 18 variation sentences you approved on 2026-12-03 removed the worst exact repetition. What is left is **recycling**:
most words are met only in the unit that teaches them, so each unit feels like its own island and the same sentence
frames come back with new nouns. The proposal below brings earlier words into later situations (family at the market,
numbers on the train, food on a Sunday), using only words taught by that unit.

## Proposed sentences (draft_ai, native check pending)

"New form" marks a verb form or construction the course has not taught on its own yet; the reviewer decides whether it fits
the level or the sentence moves later.

| Unit (where it would go) | French | English | Recycles | New form |
|---|---|---|---|---|
| L3 What are they like? | Mon frère est grand et drôle. | My brother is tall and funny. | family (L3.1) | |
| L3 What are they like? | Ma grand-mère est très gentille. | My grandmother is very kind. | family, très (L1.3) | gentille (feminine) |
| L3 Hair and eyes | Ma mère a les cheveux courts. | My mother has short hair. | family | courts (plural) |
| L4 At the café | Trois cafés et un thé, s'il vous plaît. | Three coffees and a tea, please. | numbers (L2.1) | |
| L4 Food I like | Mon père aime le poisson. | My father likes fish. | family | aime (he likes) |
| L4 Food I like | Le dimanche, je mange avec mes parents. | On Sundays I eat with my parents. | days (L2.3), family | |
| L4 Food I like | Ma sœur ne mange pas de viande. | My sister doesn't eat meat. | family | mange (she eats) |
| L4 Shopping | Un kilo de pommes, s'il vous plaît. | A kilo of apples, please. | food (L4.2) | |
| L4 Shopping | La baguette, c'est combien ? | How much is the baguette? | | |
| L4 Shopping | Le gâteau est cher. | The cake is expensive. | food | |
| L5 Asking the way | Excusez-moi, où est la boulangerie ? | Excuse me, where is the bakery? | L1.1, shopping (L4.4) | |
| L5 Asking the way | Mon hôtel est près de la gare. | My hotel is near the station. | places (L5.1) | |
| L5 Asking the way | Le marché est à côté de la banque. | The market is next to the bank. | shopping, places | |
| L5 Transport | Le samedi, je vais au marché à pied. | On Saturdays I walk to the market. | days, shopping | au (à + le) |
| L5 Transport | Je vais à la gare en taxi. | I'm going to the station by taxi. | places | en taxi |
| L5 Transport | Je voudrais partir demain. | I would like to leave tomorrow. | café (L4.1), days | uses **partir** |
| L5 Transport | Le billet coûte vingt euros. | The ticket costs twenty euros. | numbers, shopping | coûte (it costs) |
| L5 Time and help | Je vais arriver en retard, désolé ! | I'm going to be late, sorry! | | uses **arriver**; near future |
| L5 Time and help | Mon frère arrive à midi. | My brother arrives at noon. | family | arrive (he arrives) |
| L5 Time and help | Le soir, je mange avec ma famille. | In the evening I eat with my family. | food, family | |
| L5 Time and help | Vous pouvez payer par carte bancaire. | You can pay by bank card. | restaurant (L4.3) | uses **la carte bancaire** |

With these 21 sentences, the 3 unused words appear in a sentence, and about 40 words move from "one unit only" to two or
more units (to be measured with `repetition.py --drafts` once they are written as a drafts file).

## How each sentence must be checked before it goes in

1. Natural French a native speaker would say in that situation (not only grammatical).
2. Grammar and agreement (gender, plural, verb form).
3. Beginner level: only words taught by that unit, and any "new form" accepted by the reviewer.
4. The English meaning is accurate, with sensible alternative answers (e.g. "On Saturday" / "On Saturdays").
5. A recorded clip for the new sentence.

## Decision needed

Which sentences to keep, change or drop. On approval they go into a drafts file (content/fr/drafts, not compiled) for the
native-speaker check, and only then into the course.
