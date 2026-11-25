"""Language registry and course catalog, read from the compiled content index (tools/content/compile.py).

The index is re-read when its file changes, so publishing new packs needs no server restart.
"""
from __future__ import annotations

import json
import threading
from dataclasses import dataclass, field
from pathlib import Path


@dataclass
class Catalog:
    languages: dict[str, dict] = field(default_factory=dict)
    courses: dict[str, dict] = field(default_factory=dict)
    packs: list[dict] = field(default_factory=list)

    def explain_langs(self, course_id: str, complete_only: bool = True) -> list[str]:
        c = self.courses.get(course_id)
        if not c:
            return []
        return [e["lang"] for e in c["explain"] if e["complete"] or not complete_only]

    def language_name(self, code: str) -> str:
        return self.languages.get(code, {}).get("name", code)


class CatalogStore:
    def __init__(self, packs_dir: Path):
        self._path = packs_dir / "index.json"
        self._lock = threading.Lock()
        self._mtime: float | None = None
        self._catalog = Catalog()

    def get(self) -> Catalog:
        try:
            mtime = self._path.stat().st_mtime
        except FileNotFoundError:
            return Catalog()
        with self._lock:
            if mtime != self._mtime:
                data = json.loads(self._path.read_text(encoding="utf-8"))
                self._catalog = Catalog(
                    languages={lang["code"]: lang for lang in data.get("languages", [])},
                    courses={c["id"]: c for c in data.get("courses", [])},
                    packs=data.get("packs", []),
                )
                self._mtime = mtime
            return self._catalog
