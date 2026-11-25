"""MultiLingo content compiler (format 2).

Reads authored YAML under content/<course>/ and writes versioned JSON packs plus an index:

    content-packs/build/index.json
    content-packs/build/<course>-stageNN.json

Usage:
    server/.venv/Scripts/python tools/content/compile.py            # validate + build all courses
    server/.venv/Scripts/python tools/content/compile.py --check    # validate only (CI)

Exit code 1 if any error is found. Warnings (e.g. missing Urdu on draft items) do not fail the build.
The format is documented in docs/CONTENT_FORMAT.md.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
from dataclasses import dataclass, field
from pathlib import Path

import yaml

REPO = Path(__file__).resolve().parents[2]
CEFR = ["Pre-A1", "A1.1", "A1.2", "A2.1", "A2.2", "B1.1", "B1.2", "B2.1", "B2.2", "C1.1", "C1.2", "C2"]
REVIEW = ["draft_ai", "draft_human", "reviewed", "published"]
UNIT_KINDS = ["core", "grammar", "speaking", "story", "scenario", "checkpoint"]
POS = ["noun", "verb", "adjective", "adverb", "pronoun", "determiner", "preposition", "conjunction",
       "interjection", "number", "phrase", "expression"]
ID = re.compile(r"^[a-z0-9]+(?:[._-][a-z0-9]+)*$")


@dataclass
class Report:
    errors: list[str] = field(default_factory=list)
    warnings: list[str] = field(default_factory=list)

    def err(self, where: str, msg: str):
        self.errors.append(f"{where}: {msg}")

    def warn(self, where: str, msg: str):
        self.warnings.append(f"{where}: {msg}")


def _load(path: Path):
    with path.open(encoding="utf-8") as f:
        return yaml.safe_load(f)


def _texts(rep: Report, where: str, value, langs: list[str], required: list[str], strict: bool):
    """Validates a {lang: text} map. `required` langs must exist; others in `langs` are warned (or errors if strict)."""
    if not isinstance(value, dict):
        rep.err(where, "expected a map of language -> text")
        return
    for lang in value:
        if lang not in langs:
            rep.err(where, f"unknown language '{lang}'")
    for lang in langs:
        if lang not in value or value[lang] in (None, "", []):
            (rep.err if lang in required or strict else rep.warn)(where, f"missing '{lang}'")


def load_course(course_dir: Path, rep: Report) -> dict | None:
    path = course_dir / "course.yaml"
    if not path.is_file():
        rep.err(str(course_dir), "course.yaml not found")
        return None
    course = _load(path)
    where = f"{course_dir.name}/course.yaml"
    if course.get("format") != 2:
        rep.err(where, "format must be 2")
    for key in ("id", "locale", "native_title", "native_langs", "stages", "version"):
        if key not in course:
            rep.err(where, f"missing '{key}'")
    if rep.errors:
        return None
    langs = course["native_langs"]
    if "en" not in langs:
        rep.err(where, "native_langs must include 'en'")
    _texts(rep, f"{where} title", course.get("title"), langs, ["en"], False)
    ordinals = [s.get("ordinal") for s in course["stages"]]
    if ordinals != list(range(1, len(ordinals) + 1)):
        rep.err(where, "stage ordinals must be 1..n in order")
    for s in course["stages"]:
        _texts(rep, f"{where} stage {s.get('ordinal')}", s.get("title"), langs, ["en"], False)
        for c in s.get("cefr", []):
            if c not in CEFR:
                rep.err(where, f"stage {s.get('ordinal')}: unknown CEFR band '{c}'")

    vocab: dict[str, dict] = {}
    for vf in sorted((course_dir / "vocab").glob("*.yaml")):
        for i, v in enumerate(_load(vf) or []):
            vw = f"{vf.relative_to(course_dir)}[{i}]"
            vid = v.get("id")
            if not vid or not ID.match(str(vid)):
                rep.err(vw, f"invalid id {vid!r}")
                continue
            if vid in vocab:
                rep.err(vw, f"duplicate vocab id '{vid}'")
            vocab[vid] = v
            _validate_vocab(rep, f"vocab '{vid}'", v, langs)
    course["_vocab"] = vocab

    levels = []
    for lf in sorted((course_dir / "levels").glob("*.yaml")):
        lvl = _load(lf)
        lvl["_file"] = lf.name
        levels.append(lvl)
    levels.sort(key=lambda l: l.get("ordinal", 0))
    course["_levels"] = levels
    _validate_levels(rep, course, langs)
    return course


def _validate_vocab(rep: Report, where: str, v: dict, langs: list[str]):
    review = v.get("review", "draft_ai")
    if review not in REVIEW:
        rep.err(where, f"review must be one of {REVIEW}")
    strict = review == "published"
    if not v.get("text"):
        rep.err(where, "missing 'text'")
    if v.get("pos") not in POS:
        rep.err(where, f"pos must be one of {POS}")
    if v.get("gender") not in (None, "m", "f", "mf"):
        rep.err(where, "gender must be m, f or mf")
    _texts(rep, f"{where} gloss", v.get("gloss"), langs, ["en"], strict)
    for lang, glosses in (v.get("gloss") or {}).items():
        if not isinstance(glosses, list) or not all(isinstance(g, str) and g.strip() for g in glosses):
            rep.err(where, f"gloss.{lang} must be a non-empty list of strings")
    if strict or "ipa" in v:
        if not v.get("ipa"):
            rep.err(where, "published vocab needs 'ipa'")
    if strict or "respelling" in v:
        _texts(rep, f"{where} respelling", v.get("respelling"), langs, [], strict)
    syl = v.get("syllables")
    if syl is not None:
        if not isinstance(syl, list) or not syl:
            rep.err(where, "syllables must be a non-empty list")
        elif "stress" in v and not (0 <= int(v["stress"]) < len(syl)):
            rep.err(where, "stress must index into syllables")


def _validate_levels(rep: Report, course: dict, langs: list[str]):
    stages = {s["ordinal"] for s in course["stages"]}
    seen_units: set[str] = set()
    expected = 1
    for lvl in course["_levels"]:
        where = f"levels/{lvl['_file']}"
        if lvl.get("ordinal") != expected:
            rep.err(where, f"ordinal should be {expected} (levels must be consecutive)")
        expected = (lvl.get("ordinal") or expected) + 1
        if lvl.get("id") != f"{course['id']}.l{lvl.get('ordinal', 0):02d}":
            rep.err(where, f"id must be '{course['id']}.l{lvl.get('ordinal', 0):02d}'")
        if lvl.get("stage") not in stages:
            rep.err(where, f"stage {lvl.get('stage')} is not defined in course.yaml")
        if lvl.get("cefr") not in CEFR:
            rep.err(where, f"unknown CEFR band {lvl.get('cefr')!r}")
        _texts(rep, f"{where} title", lvl.get("title"), langs, ["en"], False)
        units = lvl.get("units") or []
        if not units:
            rep.err(where, "a level needs at least one unit")
        for j, u in enumerate(units):
            uw = f"{where} unit {j + 1}"
            uid = u.get("id", "")
            if not str(uid).startswith(f"{lvl.get('id')}.u") or uid in seen_units:
                rep.err(uw, f"unit id {uid!r} must be unique and start with '{lvl.get('id')}.u'")
            seen_units.add(uid)
            if u.get("kind", "core") not in UNIT_KINDS:
                rep.err(uw, f"kind must be one of {UNIT_KINDS}")
            _texts(rep, f"{uw} title", u.get("title"), langs, ["en"], False)
            if "tip" in u:
                _texts(rep, f"{uw} tip", u["tip"], langs, ["en"], False)
            for w in u.get("words", []):
                if w not in course["_vocab"]:
                    rep.err(uw, f"unknown vocab id '{w}'")
            if u.get("kind", "core") == "core" and len(u.get("words", [])) < 2:
                rep.err(uw, "a core unit needs at least 2 words")
            for k, s in enumerate(u.get("sentences", [])):
                sw = f"{uw} sentence {k + 1}"
                if not s.get("text"):
                    rep.err(sw, "missing 'text'")
                _texts(rep, f"{sw} tr", s.get("tr"), langs, ["en"], False)


def build_packs(course: dict) -> list[tuple[str, dict]]:
    """One pack per stage that has levels. Packs are self-contained (they embed the vocab they use)."""
    packs = []
    for stage in course["stages"]:
        levels = [l for l in course["_levels"] if l["stage"] == stage["ordinal"]]
        if not levels:
            continue
        used = sorted({w for l in levels for u in l["units"] for w in u.get("words", [])})
        pack = {
            "format": 2,
            "course": {k: course[k] for k in ("id", "title", "native_title", "locale", "flag", "native_langs", "version")
                       if k in course},
            "stage": {k: stage[k] for k in ("ordinal", "title", "cefr") if k in stage},
            "levels": [{k: v for k, v in l.items() if not k.startswith("_")} for l in levels],
            "vocab": {w: course["_vocab"][w] for w in used},
        }
        packs.append((f"{course['id']}-stage{stage['ordinal']:02d}", pack))
    return packs


def compile_all(content_dir: Path, out_dir: Path | None, rep: Report) -> list[dict]:
    entries = []
    for course_dir in sorted(p for p in content_dir.iterdir() if p.is_dir() and (p / "course.yaml").exists()):
        course = load_course(course_dir, rep)
        if course is None or rep.errors:
            continue
        for pack_id, pack in build_packs(course):
            data = json.dumps(pack, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode("utf-8")
            entry = {"id": pack_id, "course": course["id"], "stage": pack["stage"]["ordinal"],
                     "version": course["version"], "file": f"{pack_id}.json",
                     "sha256": hashlib.sha256(data).hexdigest(), "size": len(data),
                     "levels": [l["ordinal"] for l in pack["levels"]]}
            entries.append(entry)
            if out_dir is not None:
                out_dir.mkdir(parents=True, exist_ok=True)
                (out_dir / entry["file"]).write_bytes(data)
    if out_dir is not None and not rep.errors:
        (out_dir / "index.json").write_text(json.dumps({"format": 2, "packs": entries}, indent=2), encoding="utf-8")
    return entries


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--content", type=Path, default=REPO / "content")
    ap.add_argument("--out", type=Path, default=REPO / "content-packs" / "build")
    ap.add_argument("--check", action="store_true", help="validate only")
    args = ap.parse_args(argv)
    rep = Report()
    entries = compile_all(args.content, None if args.check else args.out, rep)
    for w in rep.warnings:
        print(f"warning: {w}")
    for e in rep.errors:
        print(f"error: {e}", file=sys.stderr)
    print(f"{len(entries)} pack(s), {len(rep.errors)} error(s), {len(rep.warnings)} warning(s)")
    return 1 if rep.errors else 0


if __name__ == "__main__":
    sys.exit(main())
