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
