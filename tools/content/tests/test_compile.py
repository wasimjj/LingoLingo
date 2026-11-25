import json
import sys
from pathlib import Path

import yaml

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
import compile as cc  # noqa: E402

REPO = Path(__file__).resolve().parents[3]


def write_course(root: Path, *, vocab=None, level_patch=None, course_patch=None) -> Path:
    d = root / "xx"
    (d / "levels").mkdir(parents=True)
    (d / "vocab").mkdir()
    course = {"format": 2, "id": "xx", "version": 3, "title": {"en": "Test"}, "native_title": "Tést", "locale": "fr-FR",
              "native_langs": ["en", "ur"], "stages": [{"ordinal": 1, "title": {"en": "S1"}, "cefr": ["Pre-A1"]}]}
    course.update(course_patch or {})
    vocab = vocab if vocab is not None else [
        {"id": "xx.v.a", "text": "a", "pos": "noun", "gloss": {"en": ["a"]}},
        {"id": "xx.v.b", "text": "b", "pos": "noun", "gloss": {"en": ["b"]}},
    ]
    level = {"id": "xx.l01", "ordinal": 1, "stage": 1, "cefr": "Pre-A1", "title": {"en": "L1"},
             "units": [{"id": "xx.l01.u1", "kind": "core", "title": {"en": "U1"}, "words": ["xx.v.a", "xx.v.b"],
                        "sentences": [{"text": "a b", "tr": {"en": "a b"}}]}]}
    level.update(level_patch or {})
    (d / "course.yaml").write_text(yaml.safe_dump(course, allow_unicode=True), encoding="utf-8")
    (d / "vocab" / "v.yaml").write_text(yaml.safe_dump(vocab, allow_unicode=True), encoding="utf-8")
    (d / "levels" / "level-01.yaml").write_text(yaml.safe_dump(level, allow_unicode=True), encoding="utf-8")
    return root


def run(root: Path, out: Path | None = None):
    rep = cc.Report()
    entries = cc.compile_all(root, out, rep)
    return rep, entries


def test_repository_content_compiles_without_errors():
    rep, entries = run(REPO / "content")
    assert rep.errors == []
    assert any(e["id"] == "fr-stage01" for e in entries)


def test_valid_course_builds_deterministic_pack(tmp_path):
    root = write_course(tmp_path / "c")
    rep, e1 = run(root, tmp_path / "out")
    assert rep.errors == [] and e1[0]["id"] == "xx-stage01" and e1[0]["version"] == 3
    pack = json.loads((tmp_path / "out" / "xx-stage01.json").read_text(encoding="utf-8"))
    assert set(pack["vocab"]) == {"xx.v.a", "xx.v.b"} and pack["levels"][0]["id"] == "xx.l01"
    _, e2 = run(root, tmp_path / "out2")
    assert e1[0]["sha256"] == e2[0]["sha256"]
    assert json.loads((tmp_path / "out" / "index.json").read_text())["packs"][0]["sha256"] == e1[0]["sha256"]
    # Missing Urdu on a draft item is a warning, not an error.
    assert any("missing 'ur'" in w for w in rep.warnings)


def test_unknown_word_and_bad_ids_are_errors(tmp_path):
    root = write_course(tmp_path / "c", level_patch={
        "id": "wrong", "units": [{"id": "xx.l01.u1", "title": {"en": "U"}, "words": ["xx.v.a", "xx.v.zzz"]}]})
    rep, _ = run(root)
    text = "\n".join(rep.errors)
    assert "unknown vocab id 'xx.v.zzz'" in text and "id must be 'xx.l01'" in text


def test_published_vocab_requires_ipa_and_all_languages(tmp_path):
    vocab = [{"id": "xx.v.a", "text": "a", "pos": "noun", "gloss": {"en": ["a"]}, "review": "published"},
             {"id": "xx.v.b", "text": "b", "pos": "noun", "gloss": {"en": ["b"], "ur": ["ب"]}, "review": "published",
              "ipa": "be", "respelling": {"en": "bay", "ur": "بے"}, "syllables": ["b"], "stress": 0}]
    rep, _ = run(write_course(tmp_path / "c", vocab=vocab))
    text = "\n".join(rep.errors)
    assert "vocab 'xx.v.a'" in text and "needs 'ipa'" in text and "gloss: missing 'ur'" in text
    assert "xx.v.b" not in text


def test_structural_rules(tmp_path):
    vocab = [{"id": "xx.v.a", "text": "a", "pos": "thing", "gloss": {"en": ["a"]}},
             {"id": "xx.v.a", "text": "a", "pos": "noun", "gloss": {"en": ["a"]}, "syllables": ["a"], "stress": 4}]
    root = write_course(tmp_path / "c", vocab=vocab, level_patch={"cefr": "A9", "stage": 7},
                        course_patch={"native_langs": ["ur"]})
    text = "\n".join(run(root)[0].errors)
    for expected in ("native_langs must include 'en'", "duplicate vocab id", "pos must be one of",
                     "stress must index", "unknown CEFR band 'A9'", "stage 7 is not defined"):
        assert expected in text, expected


def test_core_unit_needs_two_words(tmp_path):
    root = write_course(tmp_path / "c", level_patch={
        "units": [{"id": "xx.l01.u1", "title": {"en": "U"}, "words": ["xx.v.a"]}]})
    assert any("core unit needs at least 2 words" in e for e in run(root)[0].errors)
