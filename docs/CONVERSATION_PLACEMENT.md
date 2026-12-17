# Conversation placement, Levels 1–20 (proposal, 2026-12-14)

Status: **approved by the owner and applied** in Levels 9–20 (commit dbc7bc1, see docs/LEVELS_09_20_REPORT.md).

## Today

- A conversation's level is its `unlock_level`. The compiler attaches it to that level and, as practice, to every unit whose
  words it uses. No level file lists conversations.
- All 30 conversations open by Level 5, including the B1.1 ones (bank account, lost wallet, scheduling a meeting).
- Even by Level 8, many still use 20–35 % words that no lesson has taught.

Coverage below is the share of a conversation's words taught by the end of a level, measured on the compiled packs
(names and numbers count as unknown, so the real figure is a little higher).

## Proposal

| Level | Theme | Conversations | Taught words now | To reach about 90 % |
|---|---|---|---|---|
| 1 | Bonjour! | Meeting your neighbour, First French class | 71 %, 63 % | unchanged |
| 2 | Numbers and dates | Swapping phone numbers | 57 % | unchanged |
| 3 | Family and friends | Meeting people at a party | 89 % | unchanged |
| 4 | Eating and shopping | Ordering at a café, At the bakery, Getting a table, Ordering a meal, At the market | 65–82 % | unchanged |
| 5 | Getting around | Asking the way to the station, Buying a train ticket, Taking the bus, Finding things in the supermarket | 82–91 % | unchanged |
| 6 | My day and free time | Paying the bill, The wrong order | 70 %, 76 % | revisit café words in L6 sentences: voilà, désolé(e), commandé |
| 7 | What I did | Lost at night | 72 % | add perdu, devant, chercher to L7 |
| 8 | Home and health | At the pharmacy, Booking a doctor's appointment, Buying a T-shirt | 68 %, 80 %, 70 % | add comprimé, depuis, pendant, couleur, cabine d'essayage to L8 |
| 9 | Travel and hotels (new) | Checking in at the hotel, Calling reception, In a taxi | 82 %, 69 %, 80 % | teach réception, clé, étage, nuit, séjour, minutes, circulation |
| 10 | Problems and complaints (new) | Returning trousers, A problem with the room | 72 %, 74 % | teach échange, remboursement, ticket de caisse, souci, proposer |
| 11 | Work (new) | First day at work, A short job interview | 71 %, 66 % | teach collègue, équipe, nouveau, expérience, disponible, langues |
| 12 | When things go wrong (new) | A cancelled train, Reporting a lost wallet | 67 %, 78 % | teach annulé, quai, prochain, portefeuille, déclarer, bloquer |
| 13 | Planning at work (new) | Scheduling a meeting | 82 % | teach réunion, libre, projet, envoyer, invitation |
| 14 | Paperwork (new) | Opening a bank account | 78 % | teach compte, pièce d'identité, justificatif de domicile, facture |
| 15–20 | B1.1 levels | **none left** | | see decision 2 |

Each conversation is used once (no duplicates). For levels 9–14, the "to reach" words become the vocabulary of the new level,
so the conversation is the level's final practice. I'd improve a conversation only where a line uses a word too far ahead of
its level; any rewrite gets your review first.

## Decisions for the owner

1. **Moving conversations later.** Learners past Level 5 would see 12 conversations they may already have played become
   locked again. Options: (a) keep a conversation open if it was already started (recommended, a small app change);
   (b) lock it regardless. No real learners exist yet, so (b) also works if you prefer it simpler.
2. **Levels 15–20 have no conversations.** The 30 are used up by Level 14. Options: (a) write about 2 new B1
   conversations per level (around 12 new: opinions, plans, telling a story, renting a flat, a phone call, a complaint
   letter), each reviewed by you; (b) leave 15–20 without conversations for the MVP.
3. **The new level themes for 9–14** above are my proposal; they follow from the conversations. Levels 15–20 would then
   cover B1.1 grammar: imparfait vs passé composé, futur simple, conditional, comparisons, pronouns y / en, relative clauses.

## Owner decisions (2026-12-14)

1. A conversation the learner has already played stays open when its level moves later; new learners follow the new
   placement. Applied: `Progression.scenarioOpen` (test: CourseMapTest).
2. Six new conversations for Levels 15–20, one per level: drafts below, **not applied**.
3. Themes for Levels 9–14 approved.

Applied for Levels 6–8 (uncommitted, waiting for review): Paying the bill → L6; The wrong order and Lost at night → L7
(both use the past tense, which L7 teaches; the proposal had The wrong order in L6); At the pharmacy, Booking a doctor's
appointment, Buying a T-shirt → L8. The words these conversations need were added to the levels as taught vocabulary and
sentences (L6 has a new "Going out" lesson). Taught words at the new level: 76–88 % (was 68–80 %); the rest are mostly
in the other character's lines and can be tapped. Levels 9–14 move when those levels are built (a conversation placed at a
level that does not exist yet would open at once).

## Draft: six new conversations for Levels 15–20 (not applied)

Each level teaches the conversation's key words and grammar before it. French and English are AI drafts. The learner's
line is one sample; the app accepts several answers per step, as in the existing conversations. Characters come from the
approved cast; I would propose roles separately, as for the first 30.

### Level 15 · Memories (imparfait) — "Catching up with an old friend" (B1.1)

| Who | French | English |
|---|---|---|
| Friend | Ça alors ! Tu habitais dans ma rue quand on était petits ! | Well! You used to live on my street when we were little! |
| Learner | Oui ! On jouait au foot tous les samedis. | Yes! We used to play football every Saturday. |
| Friend | C'est vrai ! Et tu allais à quelle école ? | That's right! And which school did you go to? |
| Learner | J'allais à l'école Jules Ferry. J'adorais la maîtresse. | I went to Jules Ferry school. I loved the teacher. |
| Friend | Et maintenant, qu'est-ce que tu fais ? | And what do you do now? |
| Learner | Maintenant, je travaille dans un bureau, mais avant j'étais serveur. | Now I work in an office, but before I was a waiter. |
| Friend | On prend un café pour parler du bon vieux temps ? | Shall we get a coffee and talk about the good old days? |

### Level 16 · Comparing (plus / moins / aussi) — "Choosing a phone" (B1.1)

| Who | French | English |
|---|---|---|
| Shop assistant | Bonjour ! Vous cherchez un nouveau téléphone ? | Hello! Are you looking for a new phone? |
| Learner | Oui. Quelle est la différence entre ces deux modèles ? | Yes. What's the difference between these two models? |
| Shop assistant | Celui-ci est plus grand et l'appareil photo est meilleur. | This one is bigger and the camera is better. |
| Learner | Et il est plus cher ? | And is it more expensive? |
| Shop assistant | Oui, cent euros de plus. Mais la batterie dure aussi longtemps. | Yes, a hundred euros more. But the battery lasts just as long. |
| Learner | Je préfère le moins cher. Il est aussi rapide ? | I prefer the cheaper one. Is it as fast? |
| Shop assistant | Presque. Pour un usage normal, c'est parfait. | Almost. For normal use, it's perfect. |

### Level 17 · The future (futur simple) — "Planning a trip with a friend" (B1.1)

| Who | French | English |
|---|---|---|
| Friend | Alors, on part où cet été ? | So, where are we going this summer? |
| Learner | On ira en Bretagne. Il fera moins chaud qu'au sud. | We'll go to Brittany. It'll be less hot than in the south. |
| Friend | Bonne idée ! On prendra le train ou la voiture ? | Good idea! Will we take the train or the car? |
| Learner | Le train. On arrivera plus vite et on pourra dormir. | The train. We'll get there faster and we'll be able to sleep. |
| Friend | Et on dormira où ? | And where will we sleep? |
| Learner | Je réserverai un petit hôtel près de la mer. | I'll book a small hotel near the sea. |
| Friend | Parfait. Je t'appellerai demain pour les billets. | Perfect. I'll call you tomorrow about the tickets. |

### Level 18 · Polite requests (conditionnel) — "Visiting a flat to rent" (B1.1)

| Who | French | English |
|---|---|---|
| Landlady | Bonjour, vous venez pour l'appartement ? | Hello, are you here about the flat? |
| Learner | Oui. Je voudrais savoir combien coûte le loyer. | Yes. I'd like to know how much the rent is. |
| Landlady | Huit cents euros par mois, charges comprises. | Eight hundred euros a month, bills included. |
| Learner | Est-ce qu'il serait possible de le visiter aujourd'hui ? | Would it be possible to see it today? |
| Landlady | Bien sûr. Vous pourriez emménager le premier mars. | Of course. You could move in on the first of March. |
| Learner | Ce serait parfait. Quels documents faudrait-il ? | That would be perfect. Which documents would be needed? |
| Landlady | Une pièce d'identité et vos trois derniers bulletins de salaire. | ID and your last three payslips. |

### Level 19 · Pronouns y and en — "Sending a parcel at the post office" (B1.1)

| Who | French | English |
|---|---|---|
| Clerk | Bonjour, c'est pour un envoi ? | Hello, is it to send something? |
| Learner | Oui, je voudrais envoyer ce colis au Maroc. | Yes, I'd like to send this parcel to Morocco. |
| Clerk | Vous y envoyez souvent des colis ? | Do you often send parcels there? |
| Learner | Oui, j'en envoie un tous les mois à ma famille. | Yes, I send one every month to my family. |
| Clerk | Il y a des objets fragiles dedans ? | Is there anything fragile inside? |
| Learner | Non, il n'y en a pas. Ce sont des vêtements. | No, there isn't any. It's clothes. |
| Clerk | Très bien. Ça arrivera dans cinq jours environ. | Very good. It'll arrive in about five days. |

### Level 20 · Opinions and relative clauses (qui / que) — "Talking about a film" (B1.1)

| Who | French | English |
|---|---|---|
| Friend | Alors, tu as aimé le film que tu as vu hier ? | So, did you like the film you saw yesterday? |
| Learner | Oui, c'est l'histoire d'une femme qui change de vie. | Yes, it's the story of a woman who changes her life. |
| Friend | Ah oui ? Et qu'est-ce que tu en as pensé ? | Really? And what did you think of it? |
| Learner | Je pense que les acteurs étaient excellents, mais la fin était triste. | I think the actors were excellent, but the ending was sad. |
| Friend | Je ne suis pas d'accord, moi, j'ai trouvé la fin très belle ! | I don't agree, I found the ending very beautiful! |
| Learner | C'est vrai, c'est une fin qui fait réfléchir. | That's true, it's an ending that makes you think. |
| Friend | On ira voir le prochain film ensemble ? | Shall we go and see the next film together? |
