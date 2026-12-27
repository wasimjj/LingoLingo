import json
import shutil
import sys
from pathlib import Path

import pytest
import yaml

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import compile as cc  # noqa: E402

REPO = Path(__file__).resolve().parents[3]


def dump(path: Path, obj):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(yaml.safe_dump(obj, allow_unicode=True, sort_keys=False), encoding="utf-8")


def make_course(root: Path, cid: str, target: str, explain: list[str], overlays: dict, pron: dict | None = None,
                vocab=None, level=None, sentences=None, grammar=None):
    d = root / cid
    dump(d / "course.yaml", {"format": 3, "id": cid, "target": target, "version": 1, "explain_langs": explain,
                             "stages": [{"ordinal": 1, "cefr": ["Pre-A1"]}]})
    words = vocab if vocab is not None else [
        {"id": f"{cid}.v.a", "text": "alpha", "pos": "noun", "gender": "m", "ipa": "alfa", "syllables": ["al", "pha"],
         "stress": 1, "examples": [f"{cid}.s.1"], "related": [f"{cid}.v.b"]},
        {"id": f"{cid}.v.b", "text": "beta", "pos": "noun", "ipa": "beta", "syllables": ["be", "ta"], "stress": 0},
        {"id": f"{cid}.v.c", "text": "gamma", "pos": "noun"},
    ]
    dump(d / "vocab" / "core.yaml", words)
    dump(d / "sentences" / "core.yaml", sentences if sentences is not None else [{"id": f"{cid}.s.1", "text": "alpha beta"}])
    dump(d / "grammar" / "core.yaml", grammar if grammar is not None else [{"id": f"{cid}.g.1", "cefr": "Pre-A1", "examples": [f"{cid}.s.1"]}])
    dump(d / "levels" / "level-01.yaml", level or {
        "id": f"{cid}.l01", "ordinal": 1, "stage": 1, "cefr": "Pre-A1",
        "units": [{"id": f"{cid}.l01.u1", "grammar": [f"{cid}.g.1"], "lessons": [
            {"id": f"{cid}.l01.u1.k1", "kind": "learn", "vocab": [f"{cid}.v.a", f"{cid}.v.b"], "sentences": [f"{cid}.s.1"]},
            {"id": f"{cid}.l01.u1.k2", "kind": "learn", "vocab": [f"{cid}.v.b", f"{cid}.v.c"]},
            {"id": f"{cid}.l01.u1.k3", "kind": "review"},
        ]}],
        "test": {"pass_mark": 80}})
    for lang, ov in overlays.items():
        dump(d / "i18n" / lang / "strings.yaml", ov)
    for lang, entries in (pron or {}).items():
        dump(d / "pron" / f"{lang}.yaml", {"entries": entries})
    return d


def full_overlay(cid: str, word: str) -> dict:
    return {
        f"{cid}.s01": {"title": f"{word} stage"}, f"{cid}.l01": {"title": f"{word} level"},
        f"{cid}.l01.u1": {"title": f"{word} unit"},
        f"{cid}.v.a": {"gloss": [f"{word}-a"]}, f"{cid}.v.b": {"gloss": [f"{word}-b"]}, f"{cid}.v.c": {"gloss": [f"{word}-c"]},
        f"{cid}.s.1": {"tr": f"{word} sentence"}, f"{cid}.g.1": {"title": "G", "body": f"{word} grammar"},
    }


@pytest.fixture
def content(tmp_path):
    root = tmp_path / "content"
    root.mkdir()
    shutil.copy(REPO / "content" / "languages.yaml", root / "languages.yaml")
    return root


def run(root: Path, out: Path | None = None):
    rep = cc.Report()
    return rep, cc.compile_all(root, out, rep)


def test_repository_content_compiles_without_errors():
    rep, index = run(REPO / "content")
    assert rep.errors == []
    fr = next(c for c in index["courses"] if c["id"] == "fr")
    assert any(e["lang"] == "en" and e["complete"] for e in fr["explain"])


def test_same_engine_serves_any_language_pair(content, tmp_path):
    """French explained in English (shipping) and Urdu (partial); English explained in French."""
    make_course(content, "fr", "fr", ["en"], {"en": full_overlay("fr", "en"), "ur": {"fr.v.a": {"gloss": ["الف"]}}},
                pron={"en": {"fr.v.a": {"respelling": "AL-fah"}}, "ur": {"fr.v.a": {"respelling": "الفا"}}})
    make_course(content, "en", "en", ["fr"], {"fr": full_overlay("en", "fr")})
    rep, index = run(content, tmp_path / "out")
    assert rep.errors == [], rep.errors
    packs = {p["id"]: p for p in index["packs"]}
    assert set(packs) == {"fr-en-s01", "fr-ur-s01", "en-fr-s01"}
    assert packs["fr-en-s01"]["complete"] and not packs["fr-ur-s01"]["complete"]

    fr_en = json.loads((tmp_path / "out" / "fr-en-s01.json").read_text(encoding="utf-8"))
    fr_ur = json.loads((tmp_path / "out" / "fr-ur-s01.json").read_text(encoding="utf-8"))
    en_fr = json.loads((tmp_path / "out" / "en-fr-s01.json").read_text(encoding="utf-8"))
    # Source data is identical; only the overlay differs.
    assert fr_en["vocab"]["fr.v.a"]["text"] == fr_ur["vocab"]["fr.v.a"]["text"] == "alpha"
    assert fr_en["vocab"]["fr.v.a"]["gloss"] == ["en-a"] and fr_ur["vocab"]["fr.v.a"]["gloss"] == ["الف"]
    assert fr_en["vocab"]["fr.v.a"]["respelling"] == "AL-fah" and fr_ur["vocab"]["fr.v.a"]["respelling"] == "الفا"
    # Untranslated Urdu texts fall back to English, item by item.
    assert fr_ur["vocab"]["fr.v.b"]["gloss"] == ["en-b"] and fr_ur["sentences"]["fr.s.1"]["tr"] == "en sentence"
    assert en_fr["course"]["target"] == "en" and en_fr["pack"]["explain"] == "fr"
    assert en_fr["vocab"]["en.v.b"]["gloss"] == ["fr-b"]
    # Review lessons resolve to the items of earlier lessons; the level test covers the whole level.
    lessons = fr_en["levels"][0]["units"][0]["lessons"]
    assert lessons[2]["vocab"] == ["fr.v.a", "fr.v.b", "fr.v.c"] and lessons[2]["sentences"] == ["fr.s.1"]
    assert fr_en["levels"][0]["test"]["vocab"] == ["fr.v.a", "fr.v.b", "fr.v.c"]
    assert fr_en["grammar"]["fr.g.1"]["body"] == "en grammar"
    langs = {lang["code"] for lang in index["languages"]}
    assert {"fr", "en", "ur", "ja"} <= langs


def test_missing_shipping_translation_is_an_error_but_other_languages_only_warn(content):
    ov = full_overlay("fr", "en")
    del ov["fr.v.c"]
    make_course(content, "fr", "fr", ["en"], {"en": ov, "ur": {}})
    rep, _ = run(content)
    assert any("fr/en" in e and "'fr.v.c' has no 'gloss'" in e for e in rep.errors)
    assert any(w.startswith("fr/ur") for w in rep.warnings)


def test_unknown_languages_and_self_explanation_rejected(content):
    make_course(content, "fr", "fr", ["fr", "xx"], {"zz": {}})
    text = "\n".join(run(content)[0].errors)
    assert "cannot be explained in its own learning language" in text
    assert "explain language 'xx'" in text


def test_overlay_fields_and_ids_are_checked(content):
    ov = full_overlay("fr", "en")
    ov["fr.v.a"]["tr"] = "wrong field"
    ov["fr.v.nope"] = {"gloss": ["x"]}
    make_course(content, "fr", "fr", ["en"], {"en": ov})
    text = "\n".join(run(content)[0].errors)
    assert "field 'tr' not allowed for vocab" in text and "unknown id 'fr.v.nope'" in text


def test_ipa_is_required_only_once_reviewed(content):
    vocab = [{"id": "fr.v.a", "text": "a", "pos": "noun", "review": "reviewed"},
             {"id": "fr.v.b", "text": "b", "pos": "noun"},
             {"id": "fr.v.c", "text": "c", "pos": "noun", "ipa": "/se/", "syllables": ["c"], "stress": 3}]
    make_course(content, "fr", "fr", ["en"], {"en": full_overlay("fr", "en")}, vocab=vocab,
                sentences=[{"id": "fr.s.1", "text": "a b"}])
    rep, _ = run(content)
    text = "\n".join(rep.errors)
    assert "vocab 'fr.v.a': no 'ipa'" in text
    assert "without slashes" in text and "stress must index" in text
    assert any("vocab 'fr.v.b': no 'ipa' yet" in w for w in rep.warnings)


def test_audio_review_is_its_own_status(content):
    vocab = [{"id": "fr.v.a", "text": "a", "pos": "noun", "ipa": "a", "syllables": ["a"], "review": "reviewed"},
             {"id": "fr.v.b", "text": "b", "pos": "noun", "audio_review": "native_checked"},
             {"id": "fr.v.c", "text": "c", "pos": "noun", "audio_review": "yes"}]
    make_course(content, "fr", "fr", ["en"], {"en": full_overlay("fr", "en")}, vocab=vocab,
                sentences=[{"id": "fr.s.1", "text": "a b"}])
    text = "\n".join(run(content)[0].errors)
    # Reviewed without an audio check is fine, and so is the other way round; only unknown values fail.
    assert "fr.v.a" not in text and "fr.v.b': audio" not in text
    assert "vocab 'fr.v.c': audio_review must be one of" in text


def test_structure_rules(content):
    level = {"id": "fr.l01", "ordinal": 1, "stage": 3, "cefr": "A9", "units": [
        {"id": "fr.l01.u2", "lessons": [{"id": "fr.l01.u2.kx", "kind": "review"},
                                        {"id": "fr.l01.u2.k2", "kind": "learn", "vocab": ["fr.v.a", "fr.v.zzz"]}]}]}
    make_course(content, "fr", "fr", ["en"], {"en": full_overlay("fr", "en")}, level=level)
    text = "\n".join(run(content)[0].errors)
    for expected in ("stage 3 is not defined", "unknown CEFR 'A9'", "unit id must be 'fr.l01.u1'",
                     "lesson id must be 'fr.l01.u2.k1'", "cannot be the first lesson", "unknown vocab 'fr.v.zzz'"):
        assert expected in text, expected


def test_build_is_deterministic(content, tmp_path):
    make_course(content, "fr", "fr", ["en"], {"en": full_overlay("fr", "en")})
    _, a = run(content, tmp_path / "a")
    _, b = run(content, tmp_path / "b")
    assert a["packs"][0]["sha256"] == b["packs"][0]["sha256"]


def _scenario(**over):
    sc = {"id": "fr.sc.t", "category": "cafe", "cefr": "A1.1", "unlock_level": 1, "characters": [{"id": "w"}],
          "objectives": ["order"], "start": "t1", "turns": [
              {"id": "t1", "by": "w", "say": "Bonjour ?", "replies": [
                  {"id": "coffee", "objective": "order", "next": "end", "accept": ["Un café."], "keywords": [["café"]]}]},
              {"id": "end", "by": "w", "say": "Voilà.", "end": True}]}
    sc.update(over)
    return sc


def _scenario_overlay(sc_id="fr.sc.t"):
    return {sc_id: {"title": "T", "description": "D", "characters": {"w": "Waiter"}, "objectives": {"order": "Order"},
                    "turns": {"t1": "Hello?", "end": "Here."}, "hints": {"t1": "Ask for a coffee."}}}


def test_scenarios_validate_and_pack(content, tmp_path):
    d = make_course(content, "fr", "fr", ["en"], {"en": {**full_overlay("fr", "en"), **_scenario_overlay()}})
    dump(d / "scenarios" / "s.yaml", [_scenario()])
    rep, index = run(content, tmp_path / "out")
    assert rep.errors == [], rep.errors
    pack = json.loads((tmp_path / "out" / "fr-en-s01.json").read_text(encoding="utf-8"))
    sc = pack["scenarios"]["fr.sc.t"]
    assert sc["title"] == "T" and sc["turns"][0]["tr"] == "Hello?" and sc["turns"][0]["hint"] == "Ask for a coffee."
    assert pack["levels"][0]["scenarios"] == ["fr.sc.t"]  # attached to its unlock level automatically


def test_unapproved_story_scenes_stay_out_of_the_store_app(content, tmp_path):
    d = make_course(content, "fr", "fr", ["en"], {"en": {**full_overlay("fr", "en"), **_scenario_overlay()}})

    def shipped(name, review, **how):
        dump(d / "scenarios" / "s.yaml", [_scenario(story=True, review=review)])
        cc.compile_all(content, tmp_path / name, cc.Report(), **how)
        return json.loads((tmp_path / name / "fr-en-s01.json").read_text(encoding="utf-8"))["scenarios"]
    assert shipped("debug", "draft_ai")["fr.sc.t"]["story"] is True
    assert "fr.sc.t" in shipped("qa", "draft_ai", release=True, all_levels=True)
    assert shipped("store", "draft_ai", release=True) == {}
    assert "fr.sc.t" in shipped("approved", "reviewed", release=True)


def test_scenario_structure_errors(content):
    bad = _scenario(objectives=["order", "pay"], turns=[
        {"id": "t1", "by": "ghost", "say": "?", "replies": [
            {"id": True, "objective": "order", "next": "nowhere", "accept": []}]},
        {"id": "orphan", "by": "w", "say": "!", "end": True}])
    ov = _scenario_overlay()
    del ov["fr.sc.t"]["hints"]
    d = make_course(content, "fr", "fr", ["en"], {"en": {**full_overlay("fr", "en"), **ov}})
    dump(d / "scenarios" / "s.yaml", [bad])
    text = "\n".join(run(content)[0].errors)
    for expected in ("speaker 'ghost' is not a character", "next turn 'nowhere' does not exist",
                     "needs at least one accepted answer", "objective 'pay' can never be met",
                     "turn 'orphan' is unreachable", "reply ids must be unique snake_case strings",
                     "hints.t1 is not translated"):
        assert expected in text, expected


# --- M3+ Phase 1a: unit facts, learning-outcome review states, CEFR coverage ---------------------------------


def _two_unit_level(cid="fr", cefr="Pre-A1"):
    return {"id": f"{cid}.l01", "ordinal": 1, "stage": 1, "cefr": cefr, "units": [
        {"id": f"{cid}.l01.u1", "grammar": [f"{cid}.g.1"], "lessons": [
            {"id": f"{cid}.l01.u1.k1", "kind": "learn", "vocab": [f"{cid}.v.a", f"{cid}.v.b"], "sentences": [f"{cid}.s.1"]},
            {"id": f"{cid}.l01.u1.k2", "kind": "review"}]},
        {"id": f"{cid}.l01.u2", "grammar": [f"{cid}.g.2"], "lessons": [
            # fr.v.b and fr.s.1 are re-used here; only fr.v.c is new in unit 2
            {"id": f"{cid}.l01.u2.k1", "kind": "learn", "vocab": [f"{cid}.v.b", f"{cid}.v.c"], "sentences": [f"{cid}.s.1"]}]}],
        "test": {"pass_mark": 80}}


def _grammar(cid="fr", second="A1.2"):
    return [{"id": f"{cid}.g.1", "cefr": "A1.1", "examples": [f"{cid}.s.1"]}, {"id": f"{cid}.g.2", "cefr": second}]


def _overlay_two_units(goals_u1=None, goals_level=None):
    ov = full_overlay("fr", "en")
    ov["fr.l01.u2"] = {"title": "en unit 2"}
    ov["fr.g.2"] = {"title": "G2", "body": "b"}
    if goals_u1 is not None:
        ov["fr.l01.u1"]["goals"] = goals_u1
    if goals_level is not None:
        ov["fr.l01"]["goals"] = goals_level
    return ov


def _approved(text, review="reviewed"):
    return {"text": text, "review": review, "approved": cc.text_hash(text)}


def _pack(content, tmp_path, release=False, name="out"):
    rep = cc.Report()
    cc.compile_all(content, tmp_path / name, rep, release)
    assert rep.errors == [], rep.errors
    return rep, json.loads((tmp_path / name / "fr-en-s01.json").read_text(encoding="utf-8"))


def test_unit_new_words_count_first_appearance_only(content, tmp_path):
    make_course(content, "fr", "fr", ["en"], {"en": _overlay_two_units()}, level=_two_unit_level(), grammar=_grammar())
    _, pack = _pack(content, tmp_path)
    u1, u2 = pack["levels"][0]["units"]
    assert u1["new_vocab"] == ["fr.v.a", "fr.v.b"] and u1["new_sentences"] == ["fr.s.1"]
    assert u2["new_vocab"] == ["fr.v.c"] and u2["new_sentences"] == []  # re-used items are not counted twice
    assert len(u1["lessons"]) == 2 and u1["grammar"] == ["fr.g.1"]


def test_level_coverage_collapses_sub_bands_and_warns_on_mismatch(content, tmp_path):
    make_course(content, "fr", "fr", ["en"], {"en": _overlay_two_units()}, level=_two_unit_level(cefr="Pre-A1"),
                grammar=_grammar(second="A1.2"))
    rep, pack = _pack(content, tmp_path)
    assert pack["levels"][0]["coverage"] == ["A1"]  # A1.1 + A1.2 -> A1
    assert any("cefr 'Pre-A1' does not match the grammar it teaches (covers parts of A1)" in w for w in rep.warnings)


def test_level_coverage_lists_several_bands_in_cefr_order(content, tmp_path):
    make_course(content, "fr", "fr", ["en"], {"en": _overlay_two_units()}, level=_two_unit_level(cefr="A1.1"),
                grammar=[{"id": "fr.g.1", "cefr": "A2.1", "examples": ["fr.s.1"]}, {"id": "fr.g.2", "cefr": "A1.2"}])
    rep, pack = _pack(content, tmp_path)
    assert pack["levels"][0]["coverage"] == ["A1", "A2"]
    assert not any("does not match" in w for w in rep.warnings)


def test_plain_string_goals_are_unreviewed_drafts(content, tmp_path):
    """Existing level goals (plain strings) must never be published just because earlier builds showed them (Q1)."""
    make_course(content, "fr", "fr", ["en"], {"en": _overlay_two_units(goals_level=["Say hello"])},
                level=_two_unit_level(), grammar=_grammar())
    _, pack = _pack(content, tmp_path)
    lvl = pack["levels"][0]
    assert lvl["outcomes"] == [{"text": "Say hello", "review": "draft_ai"}]
    assert lvl["goals"] == []  # the plain field older apps read shows approved outcomes only


def test_release_packs_keep_only_reviewed_and_published_outcomes(content, tmp_path):
    goals = [{"text": "Greet people", "review": "draft_ai"}, {"text": "Say thank you", "review": "draft_human"},
             _approved("Say goodbye"), _approved("Introduce yourself", "published")]
    make_course(content, "fr", "fr", ["en"], {"en": _overlay_two_units(goals_u1=goals, goals_level=goals)},
                level=_two_unit_level(), grammar=_grammar())
    _, dev = _pack(content, tmp_path, name="dev")
    _, rel = _pack(content, tmp_path, release=True, name="rel")
    assert [g["review"] for g in dev["levels"][0]["units"][0]["outcomes"]] == ["draft_ai", "draft_human", "reviewed", "published"]
    for pack in (dev, rel):
        assert pack["levels"][0]["goals"] == ["Say goodbye", "Introduce yourself"]
    kept = [{"text": g["text"], "review": g["review"]} for g in goals[2:]]
    assert rel["levels"][0]["units"][0]["outcomes"] == kept
    assert rel["levels"][0]["outcomes"] == kept
    text = (tmp_path / "rel" / "fr-en-s01.json").read_text(encoding="utf-8")
    assert "Greet people" not in text and "Say thank you" not in text  # no draft text anywhere in a release pack


def test_invalid_goal_states_are_rejected(content):
    make_course(content, "fr", "fr", ["en"], {"en": _overlay_two_units(
        goals_u1=[{"text": "x", "review": "approved"}, {"text": " "}, {"text": "y", "extra": 1}], goals_level="not a list")},
        level=_two_unit_level(), grammar=_grammar())
    text = "\n".join(run(content)[0].errors)
    assert "goal 1: review must be one of" in text and "goal 2 must be text" in text and "goal 3 must be text" in text
    assert "goals must be a list" in text


def test_review_sheet_and_coverage_table(content, tmp_path):
    make_course(content, "fr", "fr", ["en"], {"en": _overlay_two_units(
        goals_u1=[{"text": "Greet people", "review": "draft_ai"}, _approved("Done", "published")])},
        level=_two_unit_level(cefr="A1.1"), grammar=_grammar())
    loaded = []
    cc.compile_all(content, None, cc.Report(), loaded=loaded)
    sheet = cc.review_sheet(loaded[0])
    assert "fr.l01.u1 (draft_ai): Greet people" in sheet and "Done" not in sheet and "1 outcome(s) not yet reviewed" in sheet
    table = cc.coverage_markdown(loaded)
    assert "| 1 | A1.1 | 1 × A1.1, 1 × A1.2 | Covers parts of A1 |" in table


def test_real_course_unit_facts_and_cefr_coverage():
    rep, loaded = cc.Report(), []
    cc.compile_all(REPO / "content", None, rep, loaded=loaded)
    assert rep.errors == []
    fr = next(c for c in loaded if c.id == "fr")
    assert {lv["ordinal"]: fr.level_coverage(lv) for lv in fr.levels} == {
        1: ["Pre-A1"], 2: ["A1"], 3: ["A1"], 4: ["A1"], 5: ["A1", "A2"], 6: ["A1", "A2"], 7: ["A2"], 8: ["A1", "A2"], 9: ["A2"], 10: ["A2"], 11: ["A2"], 12: ["A2"], 13: ["A2"], 14: ["A2"], 15: ["B1"], 16: ["B1"], 17: ["B1"], 18: ["B1"], 19: ["B1"], 20: ["B1"],
        **{n: ["B1"] for n in range(21, 31)}, **{n: ["B2"] for n in range(31, 41)},
        **{n: ["C1"] for n in range(41, len(fr.levels) + 1)}}
    assert not [w for w in rep.warnings if "does not match the grammar" in w]  # after the level 2 fix (Q3)
    lvl2 = next(lv for lv in fr.levels if lv["ordinal"] == 2)
    assert lvl2["id"] == "fr.l02" and lvl2["cefr"] == "A1.1" and len(lvl2["units"]) == 4
    first_v, _ = fr.first_units()
    assert set(first_v) == {v for lv in fr.levels for u in lv["units"] for k in u["lessons"] for v in k.get("vocab", [])}


def test_release_check_rejects_drafts_and_debug_packs(content, tmp_path):
    """The release build gate: a debug pack, a draft outcome or an unapproved goal string fails it; a --release pack passes."""
    goals = [{"text": "Greet people", "review": "draft_ai"}, _approved("Say goodbye")]
    make_course(content, "fr", "fr", ["en"], {"en": _overlay_two_units(goals_u1=goals, goals_level=goals)},
                level=_two_unit_level(), grammar=_grammar())
    _, dev = _pack(content, tmp_path, name="dev")
    _, rel = _pack(content, tmp_path, release=True, name="rel")
    assert dev["pack"]["release"] is False and rel["pack"]["release"] is True
    assert cc.verify_release(tmp_path / "rel") == []
    assert cc.main(["--verify-release", str(tmp_path / "rel")]) == 0
    problems = "\n".join(cc.verify_release(tmp_path / "dev"))
    assert "not built with --release" in problems
    assert "fr.l01: outcome in state 'draft_ai': Greet people" in problems
    assert "fr.l01.u1: outcome in state 'draft_ai': Greet people" in problems
    assert cc.main(["--verify-release", str(tmp_path / "dev")]) == 1
    # A hand-edited release pack that smuggles a draft back in (as an outcome or as a plain goal string) is caught too.
    f = tmp_path / "rel" / "fr-en-s01.json"
    tampered = json.loads(f.read_text(encoding="utf-8"))
    tampered["levels"][0]["goals"].append("Greet people")
    tampered["levels"][0]["units"][1]["outcomes"] = [{"text": "Count", "review": "draft_human"}]
    f.write_text(json.dumps(tampered), encoding="utf-8")
    problems = "\n".join(cc.verify_release(tmp_path / "rel"))
    assert "goal without an approved outcome: Greet people" in problems and "state 'draft_human': Count" in problems
    assert cc.verify_release(tmp_path / "missing") != []  # an empty or missing folder is never a valid release


def test_levels_without_grammar_report_cefr_coverage_as_unavailable():
    """The de/es demo courses teach no grammar topics: coverage is empty (unavailable), never derived from the label."""
    rep, loaded = cc.Report(), []
    cc.compile_all(REPO / "content", None, rep, loaded=loaded)
    for cid in ("de", "es"):
        c = next(x for x in loaded if x.id == cid)
        assert c.grammar == {} and all(c.level_coverage(lv) == [] for lv in c.levels)
        assert all(lv["cefr"] in cc.CEFR for lv in c.levels)  # the hand-written label exists but is not used as coverage
    unavailable = [w for w in rep.warnings if "CEFR coverage unavailable" in w]
    assert sorted(w.split(":")[0] for w in unavailable) == [
        "de/levels/level-01.yaml", "de/levels/level-02.yaml",
        "es/levels/level-01.yaml", "es/levels/level-02.yaml", "es/levels/level-03.yaml"]
    table = cc.coverage_markdown(loaded)
    assert "| 1 | Pre-A1 | — | Unavailable (no grammar topics; no CEFR line) |" in table


def test_release_stops_at_release_levels(tmp_path):
    """French release builds ship Levels 1-20 only (course.yaml release_levels); debug builds keep every level."""
    for release, name in ((False, "dev"), (True, "rel")):
        rep = cc.Report()
        index = cc.compile_all(REPO / "content", tmp_path / name, rep, release)
        assert rep.errors == [], rep.errors
        fr = [p for p in index["packs"] if p["course"] == "fr" and p["explain"] == "en"]
        top = max(lv for p in fr for lv in p["levels"])
        assert top == (20 if release else len(list((REPO / "content" / "fr" / "levels").glob("level-*.yaml"))))
        assert next(c for c in index["courses"] if c["id"] == "fr")["levels"][-1] == top
        assert (tmp_path / name / "fr-en-s03.json").exists() is not release
    rep = cc.Report()  # the QA app's release build keeps every level, still with approved outcomes only
    index = cc.compile_all(REPO / "content", tmp_path / "qa", rep, True, all_levels=True)
    assert rep.errors == [] and max(lv for p in index["packs"] if p["course"] == "fr" for lv in p["levels"]) == len(list((REPO / "content" / "fr" / "levels").glob("level-*.yaml")))
