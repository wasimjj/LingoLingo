"""Converts an M1 course (app/src/main/assets/courses/<id>.json, format 1) to content format 3.

Each old unit becomes a level with one unit; each old lesson keeps its position:
    es-u2-l3  →  es.l02.u1.k3
The mapping is also written to content/<id>/v1-map.json so the app can migrate saved M1 progress.
French is not converted: it has a new, richer curriculum (old French progress keeps XP and streaks).

    server/.venv/Scripts/python tools/content/convert_v1.py es
"""
from __future__ import annotations

import json
import re
import sys
import unicodedata
from pathlib import Path

import yaml

REPO = Path(__file__).resolve().parents[2]
ARTICLES = re.compile(r"^(el |la |los |las |un |una |der |die |das |ein |eine |le |la |les |l'|un |une )", re.I)
GENDER_M = ("el ", "un ", "der ", "ein ", "le ")
GENDER_F = ("la ", "una ", "die ", "eine ", "une ")


def slug(text: str) -> str:
    base = unicodedata.normalize("NFKD", text.strip()).encode("ascii", "ignore").decode().lower()
    return re.sub(r"[^a-z0-9]+", "-", base).strip("-")[:48] or "x"


def convert(cid: str) -> None:
    src = json.loads((REPO / f"app/src/main/assets/courses/{cid}.json").read_text(encoding="utf-8"))
    out = REPO / "content" / cid
    for d in ("levels", "vocab", "sentences", "i18n/en"):
        (out / d).mkdir(parents=True, exist_ok=True)
    vocab, sentences, overlay, v1map = {}, {}, {}, {"lessons": {}, "items": {}}
    overlay[cid] = {"title": src["title"]}
    overlay[f"{cid}.s01"] = {"title": "Beginner"}
    for n, unit in enumerate(src["units"], start=1):
        lid, uid = f"{cid}.l{n:02d}", f"{cid}.l{n:02d}.u1"
        overlay[lid] = {"title": unit["title"], "description": unit["description"]}
        overlay[uid] = {"title": unit["title"], "tip": unit["tip"]}
        lessons = []
        for m, lesson in enumerate(unit["lessons"], start=1):
            kid = f"{uid}.k{m}"
            overlay[kid] = {"title": lesson["title"]}
            v1map["lessons"][lesson["id"]] = kid
            v_ids, s_ids = [], []
            for i, w in enumerate(lesson["words"]):
                vid = f"{cid}.v.{slug(w['t'])}"
                if vid not in vocab:
                    t = w["t"].lower()
                    entry = {"id": vid, "text": w["t"], "pos": "noun" if t.startswith(GENDER_M + GENDER_F) else "expression",
                             "review": "draft_human"}
                    if t.startswith(GENDER_M):
                        entry["gender"] = "m"
                    elif t.startswith(GENDER_F):
                        entry["gender"] = "f"
                    if w.get("e"):
                        entry["emoji"] = w["e"]
                    vocab[vid] = entry
                    overlay[vid] = {"gloss": [w["n"], *w.get("nAlt", [])]}
                v_ids.append(vid)
                v1map["items"][f"{lesson['id']}|w|{i}"] = vid
            for i, s in enumerate(lesson["sentences"]):
                sid = f"{cid}.s.{slug(s['t'])}"
                if sid not in sentences:
                    sentences[sid] = {"id": sid, "text": s["t"], **({"alt": s["tAlt"]} if s.get("tAlt") else {})}
                    overlay[sid] = {"tr": s["n"], **({"alt": s["nAlt"]} if s.get("nAlt") else {})}
                s_ids.append(sid)
                v1map["items"][f"{lesson['id']}|s|{i}"] = sid
            lessons.append({"id": kid, "kind": "learn", "vocab": v_ids, "sentences": s_ids})
        lessons.append({"id": f"{uid}.k{len(lessons) + 1}", "kind": "checkpoint"})
        overlay[lessons[-1]["id"]] = {"title": "Checkpoint"}
        level = {"id": lid, "ordinal": n, "stage": 1, "cefr": "Pre-A1" if n == 1 else "A1.1",
                 "units": [{"id": uid, "lessons": lessons}], "test": {"pass_mark": 80}}
        (out / "levels" / f"level-{n:02d}.yaml").write_text(_dump(level), encoding="utf-8")
    (out / "vocab" / "v1.yaml").write_text(_dump(list(vocab.values())), encoding="utf-8")
    (out / "sentences" / "v1.yaml").write_text(_dump(list(sentences.values())), encoding="utf-8")
    (out / "i18n" / "en" / "v1.yaml").write_text(_dump(overlay), encoding="utf-8")
    course = {"format": 3, "id": cid, "target": cid, "version": 1, "flag": src.get("flag"), "explain_langs": ["en"],
              "stages": [{"ordinal": 1, "cefr": ["Pre-A1", "A1.1"]}]}
    (out / "course.yaml").write_text(
        "# Converted from the M1 course by tools/content/convert_v1.py. Draft: IPA and pronunciation guides to add.\n"
        + _dump(course), encoding="utf-8")
    (out / "v1-map.json").write_text(json.dumps(v1map, indent=1, ensure_ascii=False), encoding="utf-8")
    print(f"{cid}: {len(src['units'])} levels, {len(vocab)} words, {len(sentences)} sentences")


def map_only(cid: str) -> None:
    """For courses whose curriculum was rewritten (French): map old items to new ids by identical text."""
    src = json.loads((REPO / f"app/src/main/assets/courses/{cid}.json").read_text(encoding="utf-8"))
    by_text = {}
    for kind in ("vocab", "sentences"):
        for f in (REPO / "content" / cid / kind).glob("*.yaml"):
            for item in yaml.safe_load(f.read_text(encoding="utf-8")) or []:
                by_text.setdefault(_norm(item["text"]), item["id"])
    v1map = {"lessons": {}, "items": {}}
    for unit in src["units"]:
        for lesson in unit["lessons"]:
            for kind, items in (("w", lesson["words"]), ("s", lesson["sentences"])):
                for i, it in enumerate(items):
                    if (new := by_text.get(_norm(it["t"]))) is not None:
                        v1map["items"][f"{lesson['id']}|{kind}|{i}"] = new
    (REPO / "content" / cid / "v1-map.json").write_text(json.dumps(v1map, indent=1, ensure_ascii=False), encoding="utf-8")
    print(f"{cid}: mapped {len(v1map['items'])} old items by text (lessons not mapped: new curriculum)")


def _norm(t: str) -> str:
    return re.sub(r"[^\w' ]+", "", t.lower()).strip()


def _dump(obj) -> str:
    return yaml.safe_dump(obj, allow_unicode=True, sort_keys=False, width=110)


if __name__ == "__main__":
    args = sys.argv[1:]
    if args[:1] == ["--map-only"]:
        for c in args[1:]:
            map_only(c)
    else:
        for c in args or ["es", "de"]:
            convert(c)
