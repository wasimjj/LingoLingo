# Database design

Two stores share one logical model:
- **Server:** PostgreSQL (SQLite in development). This is the source of truth for accounts, sync, content and analytics.
- **Device:** Room (SQLite). It holds the learner's working copy and the downloaded content packs, and syncs when online.

Content is authored as YAML in `content/`, compiled into packs and imported into the content tables (ADR-5). IDs are stable strings such as `fr.l012.u3` and `fr.v.bonjour`, so files, DB rows and progress rows always match.

## 1. Content schema

```
language(code PK, name, native_name, script, rtl bool)
course(id PK, target_lang→language, version, status)                       -- e.g. "fr"
cefr_band(code PK)                                                          -- A1.1 … C2
stage(id PK, course_id, ordinal 1-10, title, cefr_from, cefr_to, theme)
level(id PK, stage_id, ordinal 1-100, title, cefr_band, can_do jsonb, exam_id)
unit(id PK, level_id, ordinal, title, kind[core|grammar|speaking|story|checkpoint],
     grammar_ids text[], scenario_id null)
step(id PK, unit_id, ordinal, type, params jsonb)                            -- type = step kind; params refer to items
vocab_item(id PK, course_id, lemma, pos, gender, plural, register, freq_rank,
           ipa, syllables text[], stress_index, audio jsonb, image_asset_id, review_status)
vocab_sense(id PK, vocab_id, native_lang, gloss, alt_glosses text[], note)
vocab_respelling(vocab_id, native_lang, text, source[rule|human], reviewed_by, PK(vocab_id,native_lang))
vocab_example(id PK, vocab_id, text, ipa, audio jsonb, translations jsonb)
vocab_relation(from_id, to_id, kind[synonym|antonym|family|collocation])
common_mistake(id PK, item_id, native_lang null, description, translations jsonb)
grammar_rule(id PK, course_id, cefr_band, title, body_md jsonb /*per native lang*/, examples jsonb)
sentence(id PK, course_id, text, ipa, audio jsonb, translations jsonb, alt_answers jsonb, grammar_ids)
phoneme(lang, symbol, PK(lang,symbol), description jsonb, mouth_tip jsonb, image_asset_id)
respelling_rule(target_lang, native_lang, ipa_pattern, output, priority, context)
scenario(id PK, course_id, category, title, cefr_min, cefr_max, location, persona_id,
         objectives jsonb, success_criteria jsonb, vocab_ids text[], expressions jsonb,
         branches jsonb, culture_note jsonb, background_asset_id, review_status)
persona(id PK, name, role, personality, voice jsonb, avatar_rig_id, system_style)
exam(id PK, scope[level|stage|placement], item_bank jsonb, pass_mark)
asset(id PK, kind, path, variants jsonb, source_workflow, prompt_hash, license, created_at)
content_pack(id PK, course_id, stage_ordinal, version, sha256, size_bytes, published_at)
```

`review_status` is one of `draft_ai`, `draft_human`, `reviewed` or `published`. The app shows only `published` content by default. The CMS can preview drafts.

## 2. User schema

```
account(id PK uuid, email unique, password_hash, created_at, role[user|admin], locale, deleted_at)
profile(id PK uuid, account_id null /*guest = local only*/, display_name, kind[adult|child],
        native_lang, ui_lang, avatar_choice, birth_year null, created_at)
enrollment(profile_id, course_id, current_level_id, placement_result jsonb, goal[travel|france_life|delf_a2|…],
           daily_minutes, started_at, PK(profile_id, course_id))
consent(profile_id, kind[voice_scoring|voice_retention|analytics|ai_chat], granted bool, at)
refresh_token(id PK, account_id, token_hash, expires_at, revoked_at)

step_progress(profile_id, step_id, completed_at, score, attempts, PK(profile_id, step_id))
unit_progress(profile_id, unit_id, status, best_score, completed_at, PK)
level_progress(profile_id, level_id, status, exam_score, certificate_id null, PK)
certificate(id PK, profile_id, scope_id, issued_at, verification_code)

srs_card(profile_id, item_id, item_kind[vocab|sentence|grammar|phoneme],
         stability, difficulty, due_at, last_review_at, reps, lapses, state, PK(profile_id,item_id))
review_log(id PK, profile_id, item_id, at, rating 1-4, elapsed_days, scheduled_days, source)

mistake(id PK, profile_id, skill[speaking|writing|grammar|vocabulary|listening], item_id null,
        context_kind[lesson|scenario|chat|studio], context_id, learner_text, correct_text,
        explanation, error_tag, count, first_at, last_at, resolved_at null)

xp_event(id PK, profile_id, at, amount, source, ref_id)            -- daily, weekly and league totals are derived from this
streak(profile_id PK, current, longest, last_day, freezes)
achievement(id PK, title jsonb, criteria jsonb, tier, icon_asset_id)
profile_achievement(profile_id, achievement_id, unlocked_at, PK)
daily_challenge(id PK, date, course_id, spec jsonb)
challenge_progress(profile_id, challenge_id, progress, completed_at, PK)
league(id PK, week_start, tier, cohort_no)  league_member(league_id, profile_id, xp, rank, PK)

conversation(id PK, profile_id, kind[chat|scenario|call|interview], scenario_id null, persona_id,
             mode[learning|immersion], cefr_band, started_at, ended_at, summary jsonb, score jsonb)
conversation_turn(id PK, conversation_id, ordinal, role, text, audio_asset_id null,
                  corrections jsonb, latency_ms, tokens_in, tokens_out)
pronunciation_attempt(id PK, profile_id, item_id, at, overall, report jsonb, audio_asset_id null)
learner_memory(profile_id, key, value jsonb, updated_at, PK)       -- interests, job, recurring errors (for prompts)
ai_usage(id PK, profile_id, at, provider, model, purpose, tokens_in, tokens_cached, tokens_out, cost_usd, latency_ms)
analytics_daily(profile_id, day, minutes, speaking_seconds, words_learned, accuracy jsonb, PK)
```

## 3. Indexes and constraints

- `srs_card (profile_id, due_at)`: this is the review queue.
- `mistake (profile_id, resolved_at, skill)`.
- `xp_event (profile_id, at)`.
- `conversation_turn (conversation_id, ordinal)`.
- `ai_usage (at)` and `ai_usage (profile_id, at)` for budget checks.
- Child profiles: a check constraint, enforced in the service layer, bars them from `league_member` unless a parent opted in.

## 4. Device (Room) subset

Content tables are filled from the downloaded packs. The user tables `step_progress`, `unit_progress`, `level_progress`, `srs_card`, `review_log`, `mistake`, `xp_event`, `streak`, `profile_achievement`, `pronunciation_attempt` (metadata only) and `outbox` are mirrored on the device.

**Sync:** each mutation writes to `outbox(id, entity, payload, created_at)`. `POST /sync` pushes the outbox and pulls server changes since a cursor.
- Conflicts on progress resolve last-writer-wins per row, except two cases.
- XP is append-only events.
- SRS keeps the row with the later `last_review_at`.

**Migration from today:** on first launch of the new version, `profile_v1` JSON is read once. It is converted into `streak`, `xp_event` (one event per stored day), `unit_progress` (old lessons map to stage 1 units by id) and `mistake`. The JSON is then kept as a backup for one release.
