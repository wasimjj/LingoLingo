"""One-off converter: app/src/main/assets/courses/<id>.json (format 1) -> content/<id>/ (format 2).

Each old unit becomes a level and each old lesson becomes a unit, so nothing authored so far is lost.
Converted items are marked review: draft_human (human-written, not yet reviewed for format 2 fields).

    server/.venv/Scripts/python tools/content/convert_v1.py fr
"""
from __future__ import annotations

import json
import re
import sys
import unicodedata
from pathlib import Path

import yaml

REPO = Path(__file__).resolve().parents[2]
ARTICLES = re.compile(r"^(le |la |les |l'|un |une |des |el |los |las |der |die |das |ein |eine )", re.I)


def slug(text: str) -> str:
    base = ARTICLES.sub("", text.strip())
    base = unicodedata.normalize("NFKD", base).encode("ascii", "ignore").decode().lower()
    return re.sub(r"[^a-z0-9]+", "-", base).strip("-")


def gender(text: str) -> str | None:
    t = text.lower()
    if t.startswith(("le ", "un ")):
        return "m"
    if t.startswith(("la ", "une ")):
        return "f"
    return None


def convert(course_id: str) -> None:
    src = json.loads((REPO / f"app/src/main/assets/courses/{course_id}.json").read_text(encoding="utf-8"))
    out = REPO / "content" / course_id
    (out / "levels").mkdir(parents=True, exist_ok=True)
    (out / "vocab").mkdir(parents=True, exist_ok=True)
    vocab: dict[str, dict] = {}
    for n, unit in enumerate(src["units"], start=1):
        units = []
        for m, lesson in enumerate(unit["lessons"], start=1):
            ids = []
            for w in lesson["words"]:
                vid = f"{course_id}.v.{slug(w['t'])}"
                entry = {"id": vid, "text": w["t"], "pos": "noun" if gender(w["t"]) else "expression",
                         "gloss": {"en": [w["n"], *w.get("nAlt", [])]}, "review": "draft_human"}
                if g := gender(w["t"]):
                    entry["gender"] = g
                if w.get("e"):
                    entry["emoji"] = w["e"]
                vocab.setdefault(vid, entry)
                ids.append(vid)
            sentences = []
            for s in lesson["sentences"]:
                item = {"text": s["t"], "tr": {"en": s["n"]}}
                if s.get("nAlt") or s.get("tAlt"):
                    item["alt"] = {k: v for k, v in (("en", s.get("nAlt")), ("target", s.get("tAlt"))) if v}
                sentences.append(item)
            u = {"id": f"{course_id}.l{n:02d}.u{m}", "kind": "core", "title": {"en": lesson["title"]},
                 "words": ids, "sentences": sentences}
            if m == 1 and unit.get("tip"):
                u["tip"] = {"en": unit["tip"]}
            units.append(u)
        level = {"id": f"{course_id}.l{n:02d}", "ordinal": n, "stage": 1, "cefr": "Pre-A1" if n == 1 else "A1.1",
                 "title": {"en": unit["title"]}, "description": {"en": unit["description"]}, "units": units}
        (out / "levels" / f"level-{n:02d}.yaml").write_text(_dump(level), encoding="utf-8")
    (out / "vocab" / "converted-v1.yaml").write_text(_dump(list(vocab.values())), encoding="utf-8")
    course = {"format": 2, "id": course_id, "version": 1, "title": {"en": src["title"]},
              "native_title": src["nativeTitle"], "locale": src["locale"], "flag": src["flag"],
              "native_langs": ["en", "ur"],
              "stages": [{"ordinal": 1, "title": {"en": "Absolute Beginner"}, "cefr": ["Pre-A1", "A1.1"]}]}
    if not (out / "course.yaml").exists():
        (out / "course.yaml").write_text(_dump(course), encoding="utf-8")
    print(f"converted {len(src['units'])} levels, {len(vocab)} vocab items -> {out.relative_to(REPO)}")


def _dump(obj) -> str:
    return yaml.safe_dump(obj, allow_unicode=True, sort_keys=False, width=110)


if __name__ == "__main__":
    convert(sys.argv[1] if len(sys.argv) > 1 else "fr")
