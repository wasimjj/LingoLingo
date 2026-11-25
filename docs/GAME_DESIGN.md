# Game and learning design

## 1. Structure

**Course → 10 Stages → 100 Levels → 3–5 Units per level → 5–10 Steps per unit.**

A unit is the playable "lesson". A level ends with a **revision checkpoint** that draws on SRS items due from that level and earlier ones. A stage ends with a **stage exam**, which awards a certificate.

## 2. Stage ↔ CEFR mapping

Levels are not CEFR levels. CEFR bands need very different amounts of study time (A1 ≈ 60–100 guided hours, B1 ≈ 350–400 cumulative, B2 ≈ 500–600). The mapping below follows the owner's decision for the MVP: **levels 1–20 take a learner from zero to the B1 threshold (B1.1)**. Early levels are therefore large: each one is about 8–12 hours of study across its units. Levels 21–100 spread the much longer road from B1 to C1 over 80 levels.

| Stage | Name | Levels | CEFR band of its levels | Focus |
|---|---|---|---|---|
| 1 | Absolute Beginner | 1–10 | L1–3 Pre-A1 · L4–7 A1.1–A1.2 · L8–10 A2.1 | Sounds, greetings, numbers, survival phrases, present tense, café and shop basics |
| 2 | Beginner Foundations | 11–20 | L11–16 A2.1–A2.2 · L17–20 B1.1 | Past and near future, transport, appointments, simple problems, opinions, first administrative tasks |
| 3 | Everyday Basics | 21–30 | B1.1 | Everyday situations handled independently, longer exchanges |
| 4 | Elementary Communication | 31–40 | B1.2 | Stories, plans, explaining problems, phone calls |
| 5 | Practical Conversations | 41–50 | B1.2 (B1 complete) | Services, administration, workplace basics |
| 6 | Intermediate Communication | 51–60 | B2.1 | Arguing a point, the subjunctive, news |
| 7 | Independent Speaker | 61–70 | B2.1–B2.2 | Complaints, negotiation, spontaneous talk |
| 8 | Advanced Communication | 71–80 | B2.2 | Nuance, idioms, formal writing |
| 9 | Professional Communication | 81–90 | C1.1 | Meetings, presentations, interviews, reports |
| 10 | Fluent Communication | 91–100 | C1.2 (C2-oriented) | Implicit meaning, humour, debate, register mastery |

Stage names come from the product brief. Stages 3–5 keep "everyday" themes but are taught at B1 depth: longer exchanges, less support, more independence.

**C2 is not claimed.** Stage 10 aims at C1 with C2-type tasks. Each level lists its CEFR can-do statements, so progress maps to CEFR honestly.

**MVP (levels 1–20) at a glance:** about 900–1,100 words, about 35 grammar points, 30 scenarios (A1: 10, A2: 12, B1: 8), each with English and Urdu translations and pronunciation guides.

## 3. Content budget per level (French, guideline)

| Levels | New words per level | Grammar points per level | Scenarios per level | Listening speed |
|---|---|---|---|---|
| 1–10 | 40–50 | 1–2 | 1–2 (scripted + AI) | 0.75× → 0.9× |
| 11–20 | 50–60 | 2 | 1–2 | 0.9× → 1.0× |
| 21–50 | 30–40 | 1–2 | 2 | 1.0× |
| 51–80 | 30–40 | 1–2 | 2–3 | 1.0–1.1×, with background noise |
| 81–100 | 30–40 (incl. expressions) | 1–2 | 3 | Natural, accents, overlapping speech |

That totals about 3,800 lexical items and about 150 grammar points per course, which is in line with a C1 vocabulary core.

## 4. Unit templates

Each unit is generated from items plus a template, so content authors write **items, grammar and scenarios**, not individual exercises.

| Unit kind | Typical steps (5–10) |
|---|---|
| Core (vocabulary) | Learn words (word pages) → picture match → listen and identify → translate → fill the blank → build a sentence → listen and repeat |
| Grammar | Explanation card → pattern spotting → grammar challenge × 3 → build a sentence → translate |
| Speaking | Listen and repeat → pronunciation assessment × 2 → speak to the AI (a short guided exchange) |
| Story / reading | Reading comprehension → listening comprehension → vocabulary review |
| Scenario | Preview vocabulary and expressions → scripted demo dialogue → AI roleplay → recap and score |
| Checkpoint | Mixed SRS review of the level → mini exam (≥ 80% to pass, retryable without penalty) |

## 5. Mistake system (instead of hearts)

- **Default:** no lives. A wrong answer requeues the item (max 2 retries, as today) and adds it to the mistake notebook and SRS.
- **Challenge mode** (optional per unit): 3 lives and ×1.5 XP. Losing all lives ends the run, with no lockout.
- **Exams:** the pass mark is a percentage, with unlimited retries and a 10-minute cool-down suggestion that is shown but not enforced.

## 6. Rewards

| Mechanic | Rule |
|---|---|
| XP | 10 per unit, +5 perfect, +5 challenge mode. Scenarios 15–30 by score. Pronunciation 2 per attempt that scores ≥ "Close". Reviews 5. |
| Streak | As today: freezes earned every 7 days (max 2). New: "streak repair" within 48 h by completing 2 extra units. |
| Daily goal | XP *or* minutes (5/10/15/20). |
| Daily challenges | 3 per day, generated from the plan (e.g. "Speak for 3 minutes", "Review 20 due cards", "Score ≥ 80 on /ʁ/"). |
| Weekly leagues | Opt-in. Cohorts of about 30 by XP band. Top 7 move up and bottom 5 move down. Only real users, no bots. Hidden for child profiles. |
| Achievements | About 60, tiered (bronze, silver, gold). Examples: "First conversation", "100 words", "Nasal master", "10 scenarios ≥ 90", "Streak 30". |
| Certificates | A stage exam pass produces a PDF/PNG certificate with a verification code, labelled "MultiLingo stage certificate (not an official CEFR exam)". |
| Skill tree | A radar or tree of 5 skills (vocabulary, grammar, listening, speaking, writing), each with a level from its activity. |

## 7. Placement test

Adaptive testing over the exam item bank:
- Start at level 15.
- Each item adjusts the ability estimate (Elo-style).
- Step size halves after each reversal.
- Stop after 20 items or when the step size falls below 2 levels.
- Includes 2 listening and 1 optional speaking item.

The learner is placed at the start of the stage that contains the estimate, with earlier stages marked "tested out". Checkpoints there are still available for review.

## 8. Spaced repetition

FSRS-style memory model per item: stability, difficulty and due date.
- Ratings come from performance: wrong = Again, correct after a retry = Hard, correct = Good, fast and correct = Easy.
- The daily review queue is capped (e.g. 50) and ordered by retrievability.
- Revision checkpoints and the "Daily revision" step take items from this queue, replacing today's random practice.

## 9. Characters and reactions

**Mascot: "Kami", a chameleon** (an original design). It changes colour with each language and mood, which is a natural fit for a multilingual app and is clearly different from other mascots.

Reaction states: idle, talking, listening, happy, sad, thinking, celebrating, explaining, pointing, questioning, surprised, walking.

| Event | Reaction |
|---|---|
| Correct answer | Happy (short), plus colour flash |
| Combo of 5 | Celebrating |
| Wrong answer | Encouraging (sad → thinking) with a tip |
| Hint | Pointing |
| Challenge start | Surprised |
| Tutor speaking | Talking, with visemes |
| Learner speaking | Listening |

Tutor personas (human characters, each with its own rig and voice):

| Persona | Role |
|---|---|
| Léa | Friendly teacher |
| M. Bernard | Strict coach |
| Sam | Patient beginner tutor |
| Camille | Native conversation partner |
| Mme Diallo | Professional interviewer |
| Théo | Casual friend |
| Inès | Travel assistant |

Unlockable mascot skins and extra companions are earned through achievements, not purchases.

**Reduce motion** turns all reactions into static poses.
