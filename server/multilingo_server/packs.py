"""Read access to compiled content packs, so AI features are grounded in reviewed course content."""
from __future__ import annotations

import json
import threading
from dataclasses import dataclass, field
from pathlib import Path


@dataclass
class CourseContent:
    course: dict = field(default_factory=dict)
    levels: list[dict] = field(default_factory=list)
    vocab: dict[str, dict] = field(default_factory=dict)
    sentences: dict[str, dict] = field(default_factory=dict)
    grammar: dict[str, dict] = field(default_factory=dict)
    scenarios: dict[str, dict] = field(default_factory=dict)

    def lesson(self, lesson_id: str) -> tuple[dict, dict, dict] | None:
        """Returns (level, unit, lesson) for a lesson id."""
        for lv in self.levels:
            for u in lv["units"]:
                for k in u["lessons"]:
                    if k["id"] == lesson_id:
                        return lv, u, k
        return None

    def item_text(self, item_id: str) -> tuple[str, str | None] | None:
        """(learning-language text, translation) for a vocab or sentence id."""
        if item_id in self.vocab:
            v = self.vocab[item_id]
            return v["text"], (v.get("gloss") or [None])[0]
        if item_id in self.sentences:
            s = self.sentences[item_id]
            return s["text"], s.get("tr")
        return None


class PackStore:
    def __init__(self, packs_dir: Path):
        self.dir = packs_dir
        self._lock = threading.Lock()
        self._cache: dict[tuple[str, str], tuple[float, CourseContent]] = {}

    def get(self, course_id: str, explain: str) -> CourseContent | None:
        index_path = self.dir / "index.json"
        if not index_path.is_file():
            return None
        mtime = index_path.stat().st_mtime
        key = (course_id, explain)
        with self._lock:
            hit = self._cache.get(key)
            if hit and hit[0] == mtime:
                return hit[1]
            index = json.loads(index_path.read_text(encoding="utf-8"))
            files = sorted((p for p in index.get("packs", []) if p.get("course") == course_id and p.get("explain") == explain),
                           key=lambda p: p.get("stage", 0))
            if not files:
                return None
            cc = CourseContent()
            for entry in files:
                path = (self.dir / entry["file"]).resolve()
                if self.dir.resolve() not in path.parents:
                    continue
                pack = json.loads(path.read_text(encoding="utf-8"))
                cc.course = pack["course"]
                cc.levels += pack.get("levels", [])
                cc.vocab.update(pack.get("vocab", {}))
                cc.sentences.update(pack.get("sentences", {}))
                cc.grammar.update(pack.get("grammar", {}))
                cc.scenarios.update(pack.get("scenarios", {}))
            self._cache[key] = (mtime, cc)
            return cc
