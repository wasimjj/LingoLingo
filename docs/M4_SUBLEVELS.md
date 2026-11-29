# Lesson parts

A long lesson is played in parts and stays one lesson: same id, same content, same unit and level totals. Rules: `domain/LessonParts.kt`.

| Level | New items per part, at most | Items per part (learn, practice) | Parts per lesson (learn, practice) | Steps per part, every kind |
|---|---|---|---|---|
| 1 | 6 | 3–6 | 1–3 | 7–13 |
| 2 | 7 | 4–7 | 1–2 | 8–13 |
| 3 | 8 | 4–8 | 1–2 | 8–15 |
| 4 | 9 | 5–9 | 1–2 | 8–15 |
| 5 | 10 | 5–10 | 1–2 | 8–17 |

- **No question is dropped.** The earlier step limit, which sampled checkpoints and dropped second questions, is gone. Listening, review and checkpoint
  lessons are split too. A test compares the parts of every lesson of every course with the whole lesson, question by question and kind by kind.
- **Matching** is in every part that has three words to match, filled up with the words of earlier parts.
- A sentence comes after the lesson's word it is built from. The cut follows from the content alone, so it is the same every time.
- Level tests are not lessons and are unchanged. A teacher has not checked the cuts.

## Saving

| | |
|---|---|
| Finished part | one record `part|course|lesson|parts|n` of kind `pref`, with its first answers. The set only grows, so two devices add up. No server change, no migration |
| Leaving in the middle of a part | that part starts again; finished parts stay; nothing is earned |
| Last part | lesson record, accuracy from the first answers of all parts, XP once (key `lesson|course|lesson`, so also once over two devices), parts cleared |
| Repeating a completed lesson | from part 1, 0 XP, best score kept. A 0 XP event keeps the day's activity, so streak rules are unchanged |
| Lessons completed before | complete, nothing written. Repeating one earns 0 XP |
| Lessons begun before | nothing was saved in the middle of a lesson, so they start at part 1 |
| Content that cuts a lesson differently later | the number of parts is in the key: open parts of the old cut no longer apply, a completed lesson stays complete |
| Review schedule | each word once per lesson, when its own part is finished. Words repeated in a later part's matching are not scheduled again |

Known limit: if two phones complete the same lesson offline with different scores, each keeps its own XP number (10 or 15) for it; the event is still one.

## Every French lesson

### Level 1

| Lesson | Kind | Parts | Steps per part | What each part contains |
|---|---|---|---|---|
| l01.u1.k1 Saying hello | learn | 2 | 8 + 8 | bonjour, salut, *Bonjour, madame.*, *Salut ! Ça va ?* **/** bonsoir, au revoir, à bientôt, *Au revoir, à bientôt !* |
| l01.u1.k2 Please and thank you | learn | 2 | 10 + 9 | merci, merci beaucoup, de rien, *Merci beaucoup, madame.*, *De rien, monsieur.* **/** s'il vous plaît, s'il te plaît, *Un café, s'il vous plaît.*, *Aide-moi, s'il te plaît.* |
| l01.u1.k3 Excuse me | learn | 3 | 9 + 9 + 9 | pardon, excusez-moi, oui, non, *Oui, merci.* **/** madame, monsieur, *Non, merci.*, *Pardon, madame.* **/** bonne journée, *Excusez-moi, monsieur.*, *Bonsoir, monsieur.*, *Bonne journée, monsieur !* |
| l01.u1.k4 Listen and recognise | listening | 5 | 10 + 10 + 12 + 13 + 13 |  |
| l01.u1.k5 Checkpoint | checkpoint | 5 | 10 + 10 + 12 + 13 + 13 |  |
| l01.u2.k1 My name is… | learn | 2 | 10 + 11 | je m'appelle, enchanté, le prénom, *Je m'appelle Léa.*, *Enchanté, je m'appelle Paul.* **/** le nom, *Mon prénom, c'est Karim.*, *Votre nom, s'il vous plaît ?*, *Comment tu t'appelles ?*, *Comment vous appelez-vous ?* |
| l01.u2.k2 I am, you are | learn | 2 | 10 + 11 | je suis, tu es, vous êtes, *Je suis Sam.*, *Tu es mon ami.* **/** et, aussi, *Vous êtes madame Diallo ?*, *Je m'appelle Léa, et toi ?*, *Moi aussi.* |
| l01.u2.k3 Friends | practice | 2 | 8 + 7 | un ami, une amie, *Tu es mon ami.*, *C'est mon amie Inès.* **/** je suis, je m'appelle, *Je m'appelle Léa, et toi ?* |
| l01.u2.k4 Introduce yourself | speaking | 1 | 8 | *Je m'appelle Léa.*, *Enchanté, je m'appelle Paul.*, *Comment vous appelez-vous ?*, *Je m'appelle Léa, et toi ?* |
| l01.u2.k5 Checkpoint | checkpoint | 4 | 12 + 11 + 13 + 11 |  |
| l01.u3.k1 How are you? | learn | 2 | 11 + 13 | ça va, bien, très bien, pas mal, *Ça va bien, merci.*, *Très bien, merci. Et vous ?* **/** mal, fatigué, *Pas mal, et toi ?*, *Ça va mal aujourd'hui.*, *Je suis fatigué.*, *Comment allez-vous ?* |
| l01.u3.k2 Help! Say it again | learn | 2 | 8 + 9 | je ne comprends pas, répétez, *Pardon, je ne comprends pas.*, *Répétez, s'il vous plaît.* **/** lentement, d'accord, *Plus lentement, s'il vous plaît.*, *D'accord, merci !* |
| l01.u3.k3 Languages | learn | 1 | 11 | je parle, un peu, anglais, français, *Vous parlez anglais ?*, *Je parle un peu français.* |
| l01.u3.k4 Speak up | speaking | 1 | 8 | *Pardon, je ne comprends pas.*, *Répétez, s'il vous plaît.*, *Plus lentement, s'il vous plaît.*, *Je parle un peu français.* |
| l01.u3.k5 Checkpoint | checkpoint | 5 | 11 + 11 + 10 + 10 + 11 |  |

### Level 2

| Lesson | Kind | Parts | Steps per part | What each part contains |
|---|---|---|---|---|
| l02.u1.k1 Zero to five | learn | 2 | 9 + 9 | zéro, un, deux, trois, *Deux cafés, s'il vous plaît.* **/** quatre, cinq, *J'ai trois enfants.*, *Quatre, cinq, six.* |
| l02.u1.k2 Six to ten | learn | 2 | 8 + 9 | six, sept, huit, *Une semaine, c'est sept jours.* **/** neuf, dix, *J'ai huit ans.*, *Neuf, dix !* |
| l02.u1.k3 Bigger numbers | learn | 2 | 8 + 8 | onze, douze, *Il est onze heures.*, *Un an, c'est douze mois.* **/** quinze, vingt, trente, *Il y a trente et un jours en janvier.* |
| l02.u1.k4 Listen to numbers | listening | 4 | 12 + 11 + 12 + 11 |  |
| l02.u1.k5 Checkpoint | checkpoint | 4 | 12 + 11 + 12 + 11 |  |
| l02.u2.k1 How old are you? | learn | 2 | 10 + 9 | j'ai, quel âge, un an, *Tu as quel âge ?*, *Quel âge avez-vous ?* **/** vingt, quinze, *J'ai vingt ans.*, *Elle a quinze ans.* |
| l02.u2.k2 Where do you live? | learn | 2 | 8 + 9 | j'habite, la ville, *J'habite à Lyon.*, *C'est une grande ville.* **/** le pays, l'adresse, *Vous venez de quel pays ?*, *Quelle est votre adresse ?* |
| l02.u2.k3 Phone numbers | learn | 1 | 11 | le téléphone, le numéro, zéro, six, *Votre numéro de téléphone, s'il vous plaît ?*, *Mon numéro de téléphone commence par zéro six.* |
| l02.u2.k4 Introduce yourself | speaking | 1 | 8 | *J'ai vingt ans.*, *J'habite à Lyon.*, *Quel âge avez-vous ?*, *Votre numéro de téléphone, s'il vous plaît ?* |
| l02.u2.k5 Checkpoint | checkpoint | 4 | 11 + 12 + 11 + 11 |  |
| l02.u3.k1 Monday to Thursday | learn | 2 | 8 + 9 | lundi, mardi, *Lundi, je travaille.*, *À mardi !* **/** mercredi, jeudi, *Aujourd'hui, on est mercredi.*, *Jeudi ou vendredi ?* |
| l02.u3.k2 The weekend | learn | 1 | 13 | vendredi, samedi, dimanche, la semaine, *Le samedi et le dimanche, je ne travaille pas.*, *Hier, c'était dimanche.*, *Une semaine, c'est sept jours.* |
| l02.u3.k3 Today and tomorrow | learn | 1 | 13 | aujourd'hui, demain, hier, lundi, *Aujourd'hui, on est mercredi.*, *À demain !*, *Hier, c'était dimanche.* |
| l02.u3.k4 Review | review | 3 | 12 + 12 + 12 |  |
| l02.u3.k5 Checkpoint | checkpoint | 3 | 12 + 12 + 12 |  |
| l02.u4.k1 January to April | learn | 2 | 10 + 9 | janvier, février, mars, *Le premier janvier, c'est le Nouvel An.*, *En février, il fait froid.* **/** avril, le mois, *Le rendez-vous est le trois mars.*, *Un an, c'est douze mois.* |
| l02.u4.k2 May to August | learn | 2 | 8 + 9 | mai, juin, *Le huit mai est un jour férié.*, *Les vacances commencent en juin.* **/** juillet, août, *Le quatorze juillet, c'est la fête nationale.*, *En août, beaucoup de Français sont en vacances.* |
| l02.u4.k3 September to December | learn | 2 | 8 + 9 | septembre, octobre, *L'école commence en septembre.*, *Je pars en octobre.* **/** novembre, décembre, *Il pleut souvent en novembre.*, *Le vingt-cinq décembre, c'est Noël.* |
| l02.u4.k4 Happy birthday! | practice | 1 | 13 | l'anniversaire, avril, un an, j'ai, *Mon anniversaire est en avril.*, *J'ai vingt ans.*, *Bon anniversaire !* |
| l02.u4.k5 Checkpoint | checkpoint | 5 | 13 + 11 + 12 + 12 + 13 |  |

### Level 3

| Lesson | Kind | Parts | Steps per part | What each part contains |
|---|---|---|---|---|
| l03.u1.k1 Parents | learn | 2 | 10 + 11 | la famille, le père, la mère, les parents, mon, *Mon père s'appelle Ali.* **/** ma, mes, *Voici ma famille.*, *Ma mère est médecin.*, *Mes parents habitent à Marseille.* |
| l03.u1.k2 Brothers, sisters, children | learn | 2 | 9 + 9 | le frère, la sœur, l'enfant, le fils, *J'ai un frère et une sœur.* **/** la fille, *Mon fils a six ans.*, *Sa fille est petite.*, *Tu as des enfants ?* |
| l03.u1.k3 Husband, wife, grandparents | learn | 1 | 15 | le mari, la femme, le grand-père, la grand-mère, *Mon mari est français.*, *C'est ma femme, Sarah.*, *Ma grand-mère est très drôle.*, *Mes grands-parents sont gentils.* |
| l03.u1.k4 Listen: family | listening | 4 | 11 + 14 + 13 + 14 |  |
| l03.u1.k5 Checkpoint | checkpoint | 4 | 11 + 14 + 13 + 14 |  |
| l03.u2.k1 Men, women, children | learn | 1 | 13 | l'homme, le garçon, les gens, la fille, *L'homme est grand.*, *Le garçon est timide.*, *Les gens sont sympas ici.* |
| l03.u2.k2 He is, she is | learn | 1 | 15 | il est, elle est, ils sont, il s'appelle, *Il est jeune.*, *Elle est belle.*, *Ils sont gentils.*, *Il s'appelle Hugo.* |
| l03.u2.k3 This is, there is | learn | 1 | 12 | c'est, il y a, la famille, *C'est mon père.*, *C'est ma femme, Sarah.*, *Il y a trois personnes dans ma famille.* |
| l03.u2.k4 Present your family | speaking | 1 | 8 | *Voici ma famille.*, *J'ai un frère et une sœur.*, *Il s'appelle Hugo.*, *C'est mon père.* |
| l03.u2.k5 Checkpoint | checkpoint | 4 | 10 + 13 + 12 + 11 |  |
| l03.u3.k1 Tall, small, young, old | learn | 1 | 15 | grand, petit, jeune, âgé, *Mon frère est grand et brun.*, *Il est jeune.*, *Mon grand-père est âgé.*, *Sa fille est petite.* |
| l03.u3.k2 Personality | learn | 2 | 9 + 11 | beau, gentil, sympa, drôle, *C'est un beau garçon.* **/** timide, *Elle est sympa et drôle.*, *Le garçon est timide.*, *Elle est belle.*, *Ils sont gentils.* |
| l03.u3.k3 Review | review | 3 | 11 + 11 + 13 |  |
| l03.u3.k4 Checkpoint | checkpoint | 3 | 11 + 11 + 13 |  |
| l03.u4.k1 Hair | learn | 1 | 11 | les cheveux, les yeux, long, court, *J'ai les cheveux longs.*, *Elle a les cheveux courts et noirs.* |
| l03.u4.k2 Colours | learn | 2 | 9 + 9 | blond, brun, bleu, noir, *Mon frère est grand et brun.* **/** marron, *J'ai les yeux marron.*, *Il a les yeux bleus.*, *Ma sœur est petite et blonde.* |
| l03.u4.k3 Describe someone | speaking | 1 | 8 | *Comment est ton frère ?*, *J'ai les cheveux longs.*, *Il a les yeux bleus.*, *Elle est sympa et drôle.* |
| l03.u4.k4 Checkpoint | checkpoint | 3 | 12 + 10 + 11 |  |

### Level 4

| Lesson | Kind | Parts | Steps per part | What each part contains |
|---|---|---|---|---|
| l04.u1.k1 Drinks | learn | 1 | 14 | le café, le thé, l'eau, le lait, le sucre, *Un café au lait, s'il vous plaît.*, *Un thé sans sucre, s'il vous plaît.*, *Une carafe d'eau, s'il vous plaît.* |
| l04.u1.k2 Breakfast | learn | 1 | 14 | le croissant, le pain, le jus d'orange, je voudrais, je prends, *Je voudrais un croissant.*, *Je prends un jus d'orange.*, *Deux croissants, s'il vous plaît.* |
| l04.u1.k3 Order out loud | speaking | 1 | 8 | *Un café au lait, s'il vous plaît.*, *Je voudrais un croissant.*, *Un thé sans sucre, s'il vous plaît.*, *Deux croissants, s'il vous plaît.* |
| l04.u1.k4 Checkpoint | checkpoint | 2 | 13 + 15 |  |
| l04.u2.k1 Cheese, cake and more | learn | 1 | 15 | le fromage, la pomme, le sandwich, la salade, le gâteau, le chocolat, *J'aime le fromage.*, *Un sandwich au fromage, s'il vous plaît.*, *Un gâteau au chocolat !* |
| l04.u2.k2 Meat, fish, chips | learn | 2 | 10 + 10 | le poulet, le poisson, la viande, *Je n'aime pas le poisson.*, *Je ne mange pas de viande, mais je mange du poisson.* **/** les frites, avec, sans, *Le poulet avec des frites, s'il vous plaît.*, *Une salade sans viande, s'il vous plaît.* |
| l04.u2.k3 Eat, drink, love | learn | 1 | 14 | je mange, je bois, j'aime, j'ai faim, j'ai soif, *Je mange du pain.*, *Je bois de l'eau.*, *J'ai faim et j'ai soif.* |
| l04.u2.k4 Listen: food | listening | 4 | 11 + 12 + 14 + 12 |  |
| l04.u2.k5 Checkpoint | checkpoint | 4 | 11 + 12 + 14 + 12 |  |
| l04.u3.k1 A table for two | learn | 1 | 15 | la table, la carte, le serveur, encore, *Une table pour deux personnes, s'il vous plaît.*, *La carte, s'il vous plaît.*, *Le serveur est très gentil.*, *Encore de l'eau, s'il vous plaît.* |
| l04.u3.k2 The bill | practice | 1 | 13 | l'addition, la carte bancaire, payer, je prends, *L'addition, s'il vous plaît.*, *Je peux payer par carte ?*, *Le poulet avec des frites, s'il vous plaît.* |
| l04.u3.k3 Order a meal | speaking | 1 | 8 | *Une table pour deux personnes, s'il vous plaît.*, *La carte, s'il vous plaît.*, *L'addition, s'il vous plaît.*, *Je peux payer par carte ?* |
| l04.u3.k4 Checkpoint | checkpoint | 2 | 15 + 13 |  |
| l04.u4.k1 How much is it? | learn | 2 | 10 + 11 | combien, ça coûte, l'euro, *C'est combien ?*, *Ça coûte trois euros.* **/** le prix, cher, *Quel est le prix du gâteau ?*, *C'est trop cher !*, *Ce n'est pas cher.* |
| l04.u4.k2 Bakery and market | learn | 2 | 11 + 11 | le marché, la boulangerie, la baguette, le magasin, *Je vais à la boulangerie.*, *Une baguette, s'il vous plaît.* **/** j'achète, un kilo, *Le magasin est fermé le dimanche.*, *J'achète des fruits au marché.*, *Un kilo de pommes, s'il vous plaît.* |
| l04.u4.k3 Review | review | 3 | 13 + 13 + 14 |  |
| l04.u4.k4 Checkpoint | checkpoint | 3 | 13 + 13 + 14 |  |

### Level 5

| Lesson | Kind | Parts | Steps per part | What each part contains |
|---|---|---|---|---|
| l05.u1.k1 Stations and streets | learn | 1 | 14 | la gare, l'arrêt de bus, le métro, l'hôtel, la rue, *Je prends le métro.*, *L'hôtel est près de la gare.*, *C'est la deuxième rue à droite.* |
| l05.u1.k2 Shops and services | learn | 1 | 15 | la pharmacie, la banque, le supermarché, l'hôpital, *Je cherche une pharmacie.*, *La banque est en face de la poste.*, *Le supermarché est à côté de la gare.*, *L'hôpital est loin ?* |
| l05.u1.k3 Listen: places | listening | 2 | 14 + 15 |  |
| l05.u1.k4 Checkpoint | checkpoint | 2 | 14 + 15 |  |
| l05.u2.k1 Where is it? | learn | 2 | 10 + 11 | où, je cherche, le plan, *Où est la gare, s'il vous plaît ?*, *Je cherche une pharmacie.* **/** près, loin, *Vous avez un plan de la ville ?*, *L'arrêt de bus est tout près.*, *C'est loin d'ici ?* |
| l05.u2.k2 Left, right, straight on | learn | 1 | 13 | à gauche, à droite, tout droit, tournez, *C'est la deuxième rue à droite.*, *Continuez tout droit.*, *Tournez à gauche, puis continuez tout droit.* |
| l05.u2.k3 Next to, opposite | learn | 1 | 13 | à côté de, en face de, près, la banque, *Le supermarché est à côté de la gare.*, *L'hôtel est près de la gare.*, *La banque est en face de la poste.* |
| l05.u2.k4 Ask the way | speaking | 1 | 8 | *Où est la gare, s'il vous plaît ?*, *Tournez à gauche, puis continuez tout droit.*, *C'est loin d'ici ?*, *Vous pouvez m'aider, s'il vous plaît ?* |
| l05.u2.k5 Checkpoint | checkpoint | 3 | 15 + 15 + 15 |  |
| l05.u3.k1 How do you get there? | learn | 1 | 17 | le bus, le train, le taxi, la voiture, le vélo, à pied, *Je prends le bus pour aller au travail.*, *Je prends un taxi pour l'aéroport.*, *Je vais au travail à vélo.*, *Tu y vas en voiture ou à pied ?* |
| l05.u3.k2 Tickets and timetables | learn | 1 | 16 | le billet, un aller-retour, je vais, partir, arriver, *Un billet pour Paris, s'il vous plaît.*, *Un aller-retour pour Lyon, s'il vous plaît.*, *Le train part à dix heures.*, *Le bus arrive maintenant.* |
| l05.u3.k3 Review | review | 2 | 17 + 16 |  |
| l05.u3.k4 Checkpoint | checkpoint | 2 | 17 + 16 |  |
| l05.u4.k1 What time is it? | learn | 1 | 16 | l'heure, à quelle heure, midi, maintenant, en retard, *Quelle heure est-il ?*, *À quelle heure part le train ?*, *On mange à midi.*, *Le train est en retard.* |
| l05.u4.k2 Morning, afternoon, evening | learn | 1 | 15 | le matin, l'après-midi, le soir, désolé, *Le matin, je bois du café.*, *Ce soir, je reste à la maison.*, *Désolé, je suis en retard.*, *Cet après-midi, je vais à la banque.* |
| l05.u4.k3 Can you help me? | learn | 1 | 13 | je peux, vous pouvez, désolé, je cherche, *Je peux vous aider ?*, *Vous pouvez m'aider, s'il vous plaît ?*, *Vous pouvez répéter, s'il vous plaît ?* |
| l05.u4.k4 Everyday phrases | speaking | 1 | 8 | *Désolé, je suis en retard.*, *À quelle heure part le train ?*, *Vous pouvez répéter, s'il vous plaît ?*, *Je peux vous aider ?* |
| l05.u4.k5 Checkpoint | checkpoint | 3 | 14 + 15 + 14 |  |
