# Sublevels: how long a lesson is, and a proposal for how much it introduces

## Done (no content, id or record changed)

A lesson used to ask about everything in it, most things two or three times: up to 49 questions in a checkpoint. Now a lesson has a step budget
(`LessonSteps`): 10 in level 1, one more per level, 15 at most.

- Lessons that introduce content (learn, practice, speaking) still ask every word and sentence at least once; only second questions are dropped. Matching is kept whenever there is room.
- Listening, review and checkpoint lessons introduce nothing new. They ask a random, balanced sample; repeating the lesson draws another one.
- Level tests are unchanged (up to 20 items and one matching exercise). A wrong answer still comes back later in the lesson, up to two times.

Steps per lesson, before → now. New items and parts: words and sentences met for the first time.

| Level | Budget | Learn, practice | Speaking | Listening, review, checkpoint | New items per lesson (unchanged) | Proposed at most | Proposed per part |
|---|---|---|---|---|---|---|---|
| 1 | 10 | 11–22 → 10–13 | 8–8 (same) | 38–46 → 10–10 | 3–13 | 6 | 3–6 |
| 2 | 11 | 11–16 → 11–11 | 8–8 (same) | 30–49 → 11–11 | 3–9 | 7 | 3–7 |
| 3 | 12 | 11–18 → 11–12 | 8–8 (same) | 28–43 → 12–12 | 4–11 | 8 | 4–8 |
| 4 | 13 | 13–19 → 13–13 | 8–8 (same) | 25–40 → 13–13 | 5–11 | 9 | 5–9 |
| 5 | 14 | 13–18 → 13–14 | 8–8 (same) | 26–39 → 14–14 | 2–10 | 10 | 2–10 |

## Proposed, waiting for the owner: parts inside a lesson

Lessons still introduce up to 13 new items, because moving items or adding lesson ids would touch progress: a new lesson in a finished unit would
turn "5 of 5 lessons" into "5 of 6". So a lesson would be played in **parts** and stay one lesson.

| Question | Proposal |
|---|---|
| Size | Level 1: up to 6 new items, then one more per level, up to 15 |
| Ids | Lesson, unit, level and item ids stay. A part is a position inside a lesson |
| Progress | The lesson counts when its last part is done, so totals never change. Every lesson already completed counts as complete, with all its parts |
| Saved | Finished parts are saved at once (the `lesson_run` record of LEARNING_ENGINE_PLAN.md §2.2, D7) |
| XP, score, schedule | XP and the lesson record once, after the last part, as today. Accuracy: first answers over all parts. Review schedule unchanged |
| Order | The order of the lesson; a sentence never before the words of the lesson it is built from. The groups below come from a script and need a teacher's eye |

Decisions needed: (1) parts as above? (2) XP only at the end of the lesson, or a share per part (a change of the XP rules)?

## Every French lesson

### Level 1

**1.1 Hello and goodbye**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l01.u1.k1 Saying hello | learn | 8 | 14 → 10 | bonjour, *Bonjour, madame.*, salut, *Salut ! Ça va ?* **/** bonsoir, au revoir, à bientôt, *Au revoir, à bientôt !* (4+4) |
| l01.u1.k2 Please and thank you | learn | 9 | 16 → 10 | merci, merci beaucoup, *Merci beaucoup, madame.*, de rien, *De rien, monsieur.* **/** s'il vous plaît, *Un café, s'il vous plaît.*, s'il te plaît, *Aide-moi, s'il te plaît.* (5+4) |
| l01.u1.k3 Excuse me | learn | 13 | 22 → 13 | pardon, excusez-moi, oui, *Oui, merci.*, non **/** *Non, merci.*, madame, *Pardon, madame.*, monsieur **/** *Excusez-moi, monsieur.*, *Bonsoir, monsieur.*, bonne journée, *Bonne journée, monsieur !* (5+4+4) |
| l01.u1.k4 Listen and recognise | listening | – | 46 → 10 |  |
| l01.u1.k5 Checkpoint | checkpoint | – | 46 → 10 |  |

**1.2 Who are you?**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l01.u2.k1 My name is… | learn | 10 | 19 → 10 | je m'appelle, *Je m'appelle Léa.*, *Comment tu t'appelles ?*, *Comment vous appelez-vous ?*, *Mon prénom, c'est Karim.* **/** *Votre nom, s'il vous plaît ?*, enchanté, *Enchanté, je m'appelle Paul.*, le prénom, le nom (5+5) |
| l01.u2.k2 I am, you are | learn | 10 | 18 → 10 | je suis, *Je suis Sam.*, tu es, *Tu es mon ami.*, vous êtes **/** *Vous êtes madame Diallo ?*, et, *Je m'appelle Léa, et toi ?*, aussi, *Moi aussi.* (5+5) |
| l01.u2.k3 Friends | practice | 3 | 13 → 10 | un ami, *C'est mon amie Inès.*, une amie (3) |
| l01.u2.k4 Introduce yourself | speaking | – | 8 → 8 |  |
| l01.u2.k5 Checkpoint | checkpoint | – | 38 → 10 |  |

**1.3 How are you?**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l01.u3.k1 How are you? | learn | 12 | 21 → 12 | ça va, *Comment allez-vous ?*, bien, *Ça va bien, merci.*, très bien, *Très bien, merci. Et vous ?* **/** pas mal, mal, *Pas mal, et toi ?*, *Ça va mal aujourd'hui.*, fatigué, *Je suis fatigué.* (6+6) |
| l01.u3.k2 Help! Say it again | learn | 8 | 15 → 10 | je ne comprends pas, *Pardon, je ne comprends pas.*, répétez, *Répétez, s'il vous plaît.* **/** lentement, *Plus lentement, s'il vous plaît.*, d'accord, *D'accord, merci !* (4+4) |
| l01.u3.k3 Languages | learn | 6 | 11 → 10 | je parle, un peu, anglais, *Vous parlez anglais ?*, français, *Je parle un peu français.* (6) |
| l01.u3.k4 Speak up | speaking | – | 8 → 8 |  |
| l01.u3.k5 Checkpoint | checkpoint | – | 41 → 10 |  |

### Level 2

**2.1 Numbers**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l02.u1.k1 Zero to five | learn | 9 | 15 → 11 | zéro, un, deux, *Deux cafés, s'il vous plaît.*, trois **/** *J'ai trois enfants.*, quatre, cinq, *Quatre, cinq, six.* (5+4) |
| l02.u1.k2 Six to ten | learn | 8 | 14 → 11 | six, sept, *Une semaine, c'est sept jours.*, huit **/** *J'ai huit ans.*, neuf, dix, *Neuf, dix !* (4+4) |
| l02.u1.k3 Bigger numbers | learn | 8 | 14 → 11 | onze, *Il est onze heures.*, douze, *Un an, c'est douze mois.* **/** quinze, vingt, trente, *Il y a trente et un jours en janvier.* (4+4) |
| l02.u1.k4 Listen to numbers | listening | – | 37 → 11 |  |
| l02.u1.k5 Checkpoint | checkpoint | – | 37 → 11 |  |

**2.2 About me**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l02.u2.k1 How old are you? | learn | 7 | 16 → 11 | j'ai, *J'ai vingt ans.*, *Elle a quinze ans.*, quel âge, *Tu as quel âge ?*, *Quel âge avez-vous ?*, un an (7) |
| l02.u2.k2 Where do you live? | learn | 8 | 15 → 11 | j'habite, *J'habite à Lyon.*, *C'est une grande ville.*, *Vous venez de quel pays ?* **/** *Quelle est votre adresse ?*, la ville, le pays, l'adresse (4+4) |
| l02.u2.k3 Phone numbers | learn | 4 | 11 → 11 | le téléphone, *Mon numéro de téléphone commence par zéro six.*, *Votre numéro de téléphone, s'il vous plaît ?*, le numéro (4) |
| l02.u2.k4 Introduce yourself | speaking | – | 8 → 8 |  |
| l02.u2.k5 Checkpoint | checkpoint | – | 36 → 11 |  |

**2.3 Days of the week**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l02.u3.k1 Monday to Thursday | learn | 8 | 15 → 11 | lundi, *Lundi, je travaille.*, mardi, *À mardi !* **/** mercredi, *Aujourd'hui, on est mercredi.*, jeudi, *Jeudi ou vendredi ?* (4+4) |
| l02.u3.k2 The weekend | learn | 6 | 13 → 11 | vendredi, samedi, dimanche, *Le samedi et le dimanche, je ne travaille pas.*, *Hier, c'était dimanche.*, la semaine (6) |
| l02.u3.k3 Today and tomorrow | learn | 4 | 13 → 11 | aujourd'hui, demain, *À demain !*, hier (4) |
| l02.u3.k4 Review | review | – | 30 → 11 |  |
| l02.u3.k5 Checkpoint | checkpoint | – | 30 → 11 |  |

**2.4 Months and birthdays**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l02.u4.k1 January to April | learn | 8 | 16 → 11 | janvier, *Le premier janvier, c'est le Nouvel An.*, février, *En février, il fait froid.* **/** mars, *Le rendez-vous est le trois mars.*, avril, le mois (4+4) |
| l02.u4.k2 May to August | learn | 8 | 15 → 11 | mai, *Le huit mai est un jour férié.*, juin, *Les vacances commencent en juin.* **/** juillet, *Le quatorze juillet, c'est la fête nationale.*, août, *En août, beaucoup de Français sont en vacances.* (4+4) |
| l02.u4.k3 September to December | learn | 8 | 15 → 11 | septembre, *L'école commence en septembre.*, octobre, *Je pars en octobre.* **/** novembre, *Il pleut souvent en novembre.*, décembre, *Le vingt-cinq décembre, c'est Noël.* (4+4) |
| l02.u4.k4 Happy birthday! | practice | 3 | 13 → 11 | l'anniversaire, *Mon anniversaire est en avril.*, *Bon anniversaire !* (3) |
| l02.u4.k5 Checkpoint | checkpoint | – | 49 → 11 |  |

### Level 3

**3.1 My family**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l03.u1.k1 Parents | learn | 11 | 18 → 12 | la famille, le père, la mère, les parents, mon, *Mon père s'appelle Ali.* **/** ma, *Voici ma famille.*, *Ma mère est médecin.*, mes, *Mes parents habitent à Marseille.* (6+5) |
| l03.u1.k2 Brothers, sisters, children | learn | 9 | 16 → 12 | le frère, *J'ai un frère et une sœur.*, *Tu as des enfants ?*, *Mon fils a six ans.*, *Sa fille est petite.* **/** la sœur, l'enfant, le fils, la fille (5+4) |
| l03.u1.k3 Husband, wife, grandparents | learn | 8 | 15 → 12 | le mari, *Mon mari est français.*, *C'est ma femme, Sarah.*, *Mes grands-parents sont gentils.*, *Ma grand-mère est très drôle.*, la femme, le grand-père, la grand-mère (8) |
| l03.u1.k4 Listen: family | listening | – | 43 → 12 |  |
| l03.u1.k5 Checkpoint | checkpoint | – | 43 → 12 |  |

**3.2 People**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l03.u2.k1 Men, women, children | learn | 6 | 13 → 12 | l'homme, *L'homme est grand.*, le garçon, *Le garçon est timide.*, les gens, *Les gens sont sympas ici.* (6) |
| l03.u2.k2 He is, she is | learn | 8 | 15 → 12 | il est, *Il est jeune.*, elle est, *Elle est belle.*, ils sont, *Ils sont gentils.*, il s'appelle, *Il s'appelle Hugo.* (8) |
| l03.u2.k3 This is, there is | learn | 4 | 12 → 12 | c'est, *C'est mon père.*, il y a, *Il y a trois personnes dans ma famille.* (4) |
| l03.u2.k4 Present your family | speaking | – | 8 → 8 |  |
| l03.u2.k5 Checkpoint | checkpoint | – | 38 → 12 |  |

**3.3 What are they like?**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l03.u3.k1 Tall, small, young, old | learn | 6 | 15 → 12 | grand, *Mon frère est grand et brun.*, petit, jeune, âgé, *Mon grand-père est âgé.* (6) |
| l03.u3.k2 Personality | learn | 7 | 18 → 12 | beau, *C'est un beau garçon.*, gentil, sympa, drôle, *Elle est sympa et drôle.*, timide (7) |
| l03.u3.k3 Review | review | – | 30 → 12 |  |
| l03.u3.k4 Checkpoint | checkpoint | – | 30 → 12 |  |

**3.4 Hair and eyes**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l03.u4.k1 Hair | learn | 6 | 11 → 11 | les cheveux, *J'ai les cheveux longs.*, *Elle a les cheveux courts et noirs.*, les yeux, long, court (6) |
| l03.u4.k2 Colours | learn | 8 | 16 → 12 | blond, *Il a les yeux bleus.*, *Ma sœur est petite et blonde.*, brun, bleu, noir, marron, *J'ai les yeux marron.* (8) |
| l03.u4.k3 Describe someone | speaking | 1 | 8 → 8 |  |
| l03.u4.k4 Checkpoint | checkpoint | – | 28 → 12 |  |

### Level 4

**4.1 At the café**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l04.u1.k1 Drinks | learn | 8 | 14 → 13 | le café, *Un café au lait, s'il vous plaît.*, *Un thé sans sucre, s'il vous plaît.*, *Une carafe d'eau, s'il vous plaît.*, le thé, l'eau, le lait, le sucre (8) |
| l04.u1.k2 Breakfast | learn | 8 | 14 → 13 | le croissant, *Deux croissants, s'il vous plaît.*, le pain, le jus d'orange, je voudrais, *Je voudrais un croissant.*, je prends, *Je prends un jus d'orange.* (8) |
| l04.u1.k3 Order out loud | speaking | – | 8 → 8 |  |
| l04.u1.k4 Checkpoint | checkpoint | – | 25 → 13 |  |

**4.2 Food I like**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l04.u2.k1 Cheese, cake and more | learn | 9 | 15 → 13 | le fromage, *J'aime le fromage.*, *Un sandwich au fromage, s'il vous plaît.*, *Un gâteau au chocolat !*, la pomme, le sandwich, la salade, le gâteau, le chocolat (9) |
| l04.u2.k2 Meat, fish, chips | learn | 10 | 17 → 13 | le poulet, *Je ne mange pas de viande, mais je mange du poisson.*, le poisson, *Je n'aime pas le poisson.*, la viande **/** les frites, avec, *Le poulet avec des frites, s'il vous plaît.*, sans, *Une salade sans viande, s'il vous plaît.* (5+5) |
| l04.u2.k3 Eat, drink, love | learn | 8 | 14 → 13 | je mange, *Je mange du pain.*, je bois, *Je bois de l'eau.*, j'aime, j'ai faim, j'ai soif, *J'ai faim et j'ai soif.* (8) |
| l04.u2.k4 Listen: food | listening | – | 40 → 13 |  |
| l04.u2.k5 Checkpoint | checkpoint | – | 40 → 13 |  |

**4.3 At the restaurant**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l04.u3.k1 A table for two | learn | 8 | 15 → 13 | la table, *Une table pour deux personnes, s'il vous plaît.*, la carte, *La carte, s'il vous plaît.*, le serveur, *Le serveur est très gentil.*, encore, *Encore de l'eau, s'il vous plaît.* (8) |
| l04.u3.k2 The bill | practice | 5 | 13 → 13 | l'addition, *L'addition, s'il vous plaît.*, la carte bancaire, payer, *Je peux payer par carte ?* (5) |
| l04.u3.k3 Order a meal | speaking | – | 8 → 8 |  |
| l04.u3.k4 Checkpoint | checkpoint | – | 25 → 13 |  |

**4.4 Shopping**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l04.u4.k1 How much is it? | learn | 10 | 18 → 13 | combien, *C'est combien ?*, ça coûte, *Ça coûte trois euros.*, l'euro **/** le prix, *Quel est le prix du gâteau ?*, cher, *C'est trop cher !*, *Ce n'est pas cher.* (5+5) |
| l04.u4.k2 Bakery and market | learn | 11 | 19 → 13 | le marché, *Une baguette, s'il vous plaît.*, la boulangerie, *Je vais à la boulangerie.*, la baguette, le magasin **/** *Le magasin est fermé le dimanche.*, j'achète, *J'achète des fruits au marché.*, un kilo, *Un kilo de pommes, s'il vous plaît.* (6+5) |
| l04.u4.k3 Review | review | – | 34 → 13 |  |
| l04.u4.k4 Checkpoint | checkpoint | – | 34 → 13 |  |

### Level 5

**5.1 Places in town**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l05.u1.k1 Stations and streets | learn | 8 | 14 → 14 | la gare, *C'est la deuxième rue à droite.*, l'arrêt de bus, le métro, *Je prends le métro.*, l'hôtel, *L'hôtel est près de la gare.*, la rue (8) |
| l05.u1.k2 Shops and services | learn | 8 | 15 → 14 | la pharmacie, *Je cherche une pharmacie.*, la banque, *La banque est en face de la poste.*, le supermarché, *Le supermarché est à côté de la gare.*, l'hôpital, *L'hôpital est loin ?* (8) |
| l05.u1.k3 Listen: places | listening | – | 26 → 14 |  |
| l05.u1.k4 Checkpoint | checkpoint | – | 26 → 14 |  |

**5.2 Asking the way**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l05.u2.k1 Where is it? | learn | 9 | 18 → 14 | où, *Où est la gare, s'il vous plaît ?*, *Vous avez un plan de la ville ?*, je cherche, le plan, près, *L'arrêt de bus est tout près.*, loin, *C'est loin d'ici ?* (9) |
| l05.u2.k2 Left, right, straight on | learn | 6 | 13 → 13 | à gauche, à droite, tout droit, *Continuez tout droit.*, tournez, *Tournez à gauche, puis continuez tout droit.* (6) |
| l05.u2.k3 Next to, opposite | learn | 2 | 13 → 13 | à côté de, en face de (2) |
| l05.u2.k4 Ask the way | speaking | 1 | 8 → 8 |  |
| l05.u2.k5 Checkpoint | checkpoint | – | 39 → 14 |  |

**5.3 Transport**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l05.u3.k1 How do you get there? | learn | 10 | 17 → 14 | le bus, *Je prends le bus pour aller au travail.*, *Je prends un taxi pour l'aéroport.*, *Je vais au travail à vélo.*, le train, le taxi, la voiture, le vélo, à pied, *Tu y vas en voiture ou à pied ?* (10) |
| l05.u3.k2 Tickets and timetables | learn | 9 | 16 → 14 | le billet, *Un billet pour Paris, s'il vous plaît.*, *Le train part à dix heures.*, *Le bus arrive maintenant.*, un aller-retour, *Un aller-retour pour Lyon, s'il vous plaît.*, je vais, partir, arriver (9) |
| l05.u3.k3 Review | review | – | 30 → 14 |  |
| l05.u3.k4 Checkpoint | checkpoint | – | 30 → 14 |  |

**5.4 Time and everyday help**

| Lesson | Kind | New | Steps | Proposed parts (*sentences in italics*) |
|---|---|---|---|---|
| l05.u4.k1 What time is it? | learn | 9 | 16 → 14 | l'heure, *Quelle heure est-il ?*, à quelle heure, *À quelle heure part le train ?*, midi, *On mange à midi.*, maintenant, en retard, *Le train est en retard.* (9) |
| l05.u4.k2 Morning, afternoon, evening | learn | 8 | 15 → 14 | le matin, *Le matin, je bois du café.*, *Cet après-midi, je vais à la banque.*, *Ce soir, je reste à la maison.*, l'après-midi, le soir, désolé, *Désolé, je suis en retard.* (8) |
| l05.u4.k3 Can you help me? | learn | 4 | 13 → 13 | je peux, *Je peux vous aider ?*, vous pouvez, *Vous pouvez répéter, s'il vous plaît ?* (4) |
| l05.u4.k4 Everyday phrases | speaking | – | 8 → 8 |  |
| l05.u4.k5 Checkpoint | checkpoint | – | 37 → 14 |  |
