"""MultiLingo content compiler (format 3: language-pair aware).

A course describes ONE learning language. Everything written in the learner's language lives in
per-language overlays, so the same course serves any native/explanation language:

    content/languages.yaml                     language registry (BCP 47)
    content/<course>/course.yaml               learning language, stages, shipping explanation languages
    content/<course>/vocab/*.yaml              source vocabulary (target language only)
    content/<course>/sentences/*.yaml          source sentences
    content/<course>/grammar/*.yaml            grammar topics (structure + example sentences)
    content/<course>/levels/level-NN.yaml      level -> units -> lessons (+ level test)
    content/<course>/scenarios/*.yaml          interactive scenarios (see docs/CONTENT_FORMAT.md)
    content/<course>/i18n/<lang>/*.yaml        translations/explanations keyed by id
    content/<course>/pron/<lang>.yaml          pronunciation guides written for speakers of <lang>

Output: content-packs/build/<course>-<lang>-s<NN>.json per (course, explanation language, stage),
plus index.json (languages, courses with per-pair coverage, packs).

    server/.venv/Scripts/python tools/content/compile.py           # validate + build
    server/.venv/Scripts/python tools/content/compile.py --check   # validate only
    server/.venv/Scripts/python tools/content/compile.py --report  # coverage, CEFR coverage, outcomes awaiting review
    server/.venv/Scripts/python tools/content/compile.py --release # leave unreviewed learning outcomes out of the packs
    server/.venv/Scripts/python tools/content/compile.py --verify-release DIR  # fail if DIR's packs could leak a draft

Errors fail the build. Shipping languages (course.yaml `explain_langs`) must be fully translated;
other languages build as `complete: false` packs and only warn.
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
FORMAT = 3  # source and pack format. New pack fields are additive, so installed apps keep reading the packs.
CEFR = ["Pre-A1", "A1.1", "A1.2", "A2.1", "A2.2", "B1.1", "B1.2", "B2.1", "B2.2", "C1.1", "C1.2", "C2"]
REVIEW = ["draft_ai", "draft_human", "reviewed", "published"]
# Whether a native speaker has listened to a word's recording. Separate from `review`: a word may be reviewed (meaning, IPA,
# example, gender) long before its audio is checked, and its audio status never changes with it.
AUDIO_REVIEW = ["pending", "native_checked"]
STATE_NAMES = {"draft_ai": "Draft (AI)", "draft_human": "Draft", "reviewed": "Reviewed", "published": "Published"}
APPROVED = ("reviewed", "published")  # learning outcomes in these states may appear in release builds
LESSON_KINDS = ["learn", "practice", "listening", "speaking", "review", "checkpoint"]
POS = ["noun", "verb", "adjective", "adverb", "pronoun", "determiner", "preposition", "conjunction",
       "interjection", "number", "phrase", "expression"]
REGISTERS = ["neutral", "formal", "informal"]
# "Say it another way": a sentence can carry the same idea in another form (`from`), which the learner turns into the sentence.
REWRITES = ["passive", "reported", "formal"]
ID = re.compile(r"^[a-z0-9]+(?:[._-][a-z0-9]+)*$")

# Which overlay fields each entity type accepts, and which are required in a shipping language.
I18N_FIELDS = {
    "course": ({"title", "description"}, set()),
    "stage": ({"title", "description"}, {"title"}),
    "level": ({"title", "description", "goals"}, {"title"}),
    "unit": ({"title", "description", "tip", "goals"}, {"title"}),
    "lesson": ({"title"}, set()),
    "vocab": ({"gloss", "note", "usage"}, {"gloss"}),
    "word": ({"gloss", "note"}, {"gloss"}),  # small-words glossary: meanings shown when a word is tapped
    "sentence": ({"tr", "alt", "note"}, {"tr"}),
    "grammar": ({"title", "body", "summary"}, {"title", "body"}),
    "scenario": ({"title", "description", "context", "objectives", "hints", "turns", "characters", "review_note"},  # see scenarios.py
                 {"title", "description"}),
    "episode": ({"title", "headline", "lines", "outro", "statements", "challenge", "roles"}, {"title", "headline"}),  # see newsroom.py
}


def cefr_band(code: str) -> str:
    """A1.1 and A1.2 -> A1; Pre-A1 stays Pre-A1. Used for 'Covers parts of …', never for 'this level is A1'."""
    return code if code == "Pre-A1" else code.split(".")[0]


def text_hash(text: str) -> str:
    return hashlib.sha256(text.strip().encode("utf-8")).hexdigest()[:12]


def normalise_goals(raw, where: str, rep: "Report") -> list[dict]:
    """Learning outcomes as [{id, text, review, ...}]. A plain string is an unreviewed draft, never published by default.
    An approved outcome stores the hash of the wording that was approved, so a later edit cannot keep the approval."""
    if raw is None:
        return []
    if not isinstance(raw, list):
        rep.err(where, "goals must be a list")
        return []
    out = []
    for i, g in enumerate(raw, start=1):
        if isinstance(g, str):
            g = {"text": g, "review": "draft_ai"}
        if not isinstance(g, dict) or set(g) - {"id", "text", "review", "approved", "suggest", "why"} or not isinstance(g.get("text"), str) or not g["text"].strip():
            rep.err(where, f"goal {i} must be text or {{text, review}}")
            continue
        review = g.get("review", "draft_ai")
        if review not in REVIEW:
            rep.err(where, f"goal {i}: review must be one of {REVIEW}")
            continue
        gid = str(g.get("id", f"g{i}"))
        if not re.fullmatch(r"[a-z0-9]+", gid) or any(x["id"] == gid for x in out):
            rep.err(where, f"goal {i}: id '{gid}' must be unique, in lowercase letters and digits")
            continue
        if review in APPROVED and g.get("approved") != text_hash(g["text"]):
            rep.err(where, f"goal {i}: its wording is not the approved one; approve it with tools/content/outcomes.py")
            continue
        out.append({**g, "id": gid, "text": g["text"].strip(), "review": review})
    return out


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


def load_registry(content_dir: Path, rep: Report) -> dict[str, dict]:
    path = content_dir / "languages.yaml"
    if not path.is_file():
        rep.err("languages.yaml", "language registry not found")
        return {}
    reg = {}
    for i, lang in enumerate(_load(path) or []):
        code = lang.get("code")
        if not code or code in reg:
            rep.err("languages.yaml", f"entry {i}: missing or duplicate code {code!r}")
            continue
        for k in ("name", "native_name", "script", "direction", "tts", "pronunciation"):
            if not lang.get(k):
                rep.err("languages.yaml", f"{code}: missing '{k}'")
        if lang.get("direction") not in ("ltr", "rtl"):
            rep.err("languages.yaml", f"{code}: direction must be ltr or rtl")
        reg[code] = lang
    return reg


def _load_list_dir(d: Path, kind: str, rep: Report, into: dict[str, dict], course_dir: Path):
    for f in sorted(d.glob("*.yaml")) if d.is_dir() else []:
        for i, item in enumerate(_load(f) or []):
            where = f"{f.relative_to(course_dir)}[{i}]"
            iid = item.get("id") if isinstance(item, dict) else None
            if not iid or not ID.match(str(iid)):
                rep.err(where, f"invalid {kind} id {iid!r}")
                continue
            if iid in into:
                rep.err(where, f"duplicate {kind} id '{iid}'")
            into[iid] = item


class Course:
    """Loaded, validated course. Holds source entities and per-language overlays."""

    def __init__(self, course_dir: Path, registry: dict, rep: Report, release: bool = False, all_levels: bool = False):
        self.dir = course_dir
        self.release = release  # release packs carry only reviewed/published learning outcomes
        self.all_levels = all_levels  # QA release builds: ignore release_levels
        self.rep = rep
        self.registry = registry
        self.meta = _load(course_dir / "course.yaml")
        self.vocab: dict[str, dict] = {}
        self.sentences: dict[str, dict] = {}
        self.grammar: dict[str, dict] = {}
        self.scenarios: dict[str, dict] = {}
        self.episodes: dict[str, dict] = {}  # Kami Newsroom (newsroom.py)
        self.words: dict[str, dict] = {}
        self.levels: list[dict] = []
        self.kinds: dict[str, str] = {}  # id -> entity type (for overlay validation)
        self.overlays: dict[str, dict[str, dict]] = {}  # lang -> id -> fields
        self.pron: dict[str, dict] = {}  # lang -> {"entries": {...}, "general": {...}}

    @property
    def id(self) -> str:
        return self.meta["id"]

    def where(self, rel: str) -> str:
        return f"{self.dir.name}/{rel}"

    # --- loading ---------------------------------------------------------------------------------
    def load(self) -> None:
        m, rep = self.meta, self.rep
        if m.get("format") != FORMAT:
            rep.err(self.where("course.yaml"), f"format must be {FORMAT}")
            return
        for k in ("id", "target", "version", "stages", "explain_langs"):
            if k not in m:
                rep.err(self.where("course.yaml"), f"missing '{k}'")
        if rep.errors:
            return
        if m["target"] not in self.registry:
            rep.err(self.where("course.yaml"), f"target '{m['target']}' is not in languages.yaml")
        for lang in m["explain_langs"]:
            if lang not in self.registry:
                rep.err(self.where("course.yaml"), f"explain language '{lang}' is not in languages.yaml")
            if lang == m["target"]:
                rep.err(self.where("course.yaml"), "a course cannot be explained in its own learning language")
        self.kinds[m["id"]] = "course"
        stages = m["stages"]
        if [s.get("ordinal") for s in stages] != list(range(1, len(stages) + 1)):
            rep.err(self.where("course.yaml"), "stage ordinals must be 1..n")
        for s in stages:
            sid = f"{m['id']}.s{s.get('ordinal', 0):02d}"
            s["id"] = sid
            self.kinds[sid] = "stage"
            for c in s.get("cefr", []):
                if c not in CEFR:
                    rep.err(self.where("course.yaml"), f"stage {s.get('ordinal')}: unknown CEFR '{c}'")

        _load_list_dir(self.dir / "vocab", "vocab", rep, self.vocab, self.dir)
        _load_list_dir(self.dir / "sentences", "sentence", rep, self.sentences, self.dir)
        _load_list_dir(self.dir / "grammar", "grammar", rep, self.grammar, self.dir)
        _load_list_dir(self.dir / "scenarios", "scenario", rep, self.scenarios, self.dir)
        _load_list_dir(self.dir / "words", "word", rep, self.words, self.dir)
        if (self.dir / "newsroom").is_dir():
            _load_list_dir(self.dir / "newsroom", "episode", rep, self.episodes, self.dir)
        for kind, table in (("vocab", self.vocab), ("sentence", self.sentences), ("grammar", self.grammar),
                            ("scenario", self.scenarios), ("word", self.words), ("episode", self.episodes)):
            for iid in table:
                if iid in self.kinds:
                    rep.err(self.where(kind), f"id '{iid}' is used by another entity")
                self.kinds[iid] = kind

        for f in sorted((self.dir / "levels").glob("*.yaml")):
            lvl = _load(f)
            lvl["_file"] = f.name
            self.levels.append(lvl)
        self.levels.sort(key=lambda lv: lv.get("ordinal", 0))

        i18n = self.dir / "i18n"
        for lang_dir in sorted(p for p in i18n.iterdir() if p.is_dir()) if i18n.is_dir() else []:
            lang = lang_dir.name
            if lang not in self.registry:
                rep.err(self.where(f"i18n/{lang}"), "language is not in languages.yaml")
                continue
            merged: dict[str, dict] = {}
            for f in sorted(lang_dir.glob("*.yaml")):
                for iid, fields in (_load(f) or {}).items():
                    if iid in merged:
                        rep.err(self.where(f"i18n/{lang}/{f.name}"), f"'{iid}' is translated twice")
                    merged[iid] = fields or {}
            self.overlays[lang] = merged
        for f in sorted((self.dir / "pron").glob("*.yaml")) if (self.dir / "pron").is_dir() else []:
            lang = f.stem
            if lang not in self.registry:
                rep.err(self.where(f"pron/{f.name}"), "language is not in languages.yaml")
                continue
            data = _load(f) or {}
            self.pron[lang] = {"general": data.get("general") or {}, "entries": data.get("entries") or {}, "sounds": data.get("sounds") or []}
            for snd in self.pron[lang]["sounds"]:
                if snd.get("review", "draft_ai") not in REVIEW:
                    rep.err(self.where(f"pron/{f.name}"), f"sound '{snd.get('id')}': unknown review state")
                for g in snd.get("groups") or []:
                    for vid in g.get("words") or []:
                        if vid not in self.vocab:
                            rep.err(self.where(f"pron/{f.name}"), f"sound '{snd.get('id')}': unknown vocab '{vid}'")

    # --- validation ------------------------------------------------------------------------------
    def validate(self) -> None:
        rep = self.rep
        for vid, v in self.vocab.items():
            self._validate_vocab(vid, v)
        for sid, s in self.sentences.items():
            if not s.get("text"):
                rep.err(f"sentence '{sid}'", "missing 'text'")
            if s.get("review", "draft_ai") not in REVIEW:
                rep.err(f"sentence '{sid}'", f"review must be one of {REVIEW}")
            if ("from" in s) != ("how" in s) or s.get("how", REWRITES[0]) not in REWRITES or "from" in s and not str(s["from"]).strip():
                rep.err(f"sentence '{sid}'", f"'from' and 'how' go together; how is one of {REWRITES}")
        for gid, g in self.grammar.items():
            if g.get("cefr") not in CEFR:
                rep.err(f"grammar '{gid}'", f"unknown CEFR {g.get('cefr')!r}")
            for ex in g.get("examples", []):
                if ex not in self.sentences:
                    rep.err(f"grammar '{gid}'", f"unknown example sentence '{ex}'")
        forms: dict[str, str] = {}
        for wid, w in self.words.items():
            if not w.get("text") or not w.get("ipa"):
                rep.err(f"word '{wid}'", "missing 'text' or 'ipa'")
            elif w["text"].lower() in forms:
                rep.err(f"word '{wid}'", f"same text as '{forms[w['text'].lower()]}'")
            else:
                forms[w["text"].lower()] = wid
            if w.get("review", "draft_ai") not in REVIEW:
                rep.err(f"word '{wid}'", f"review must be one of {REVIEW}")
        self._validate_levels()
        self._validate_scenarios()
        from newsroom import validate_episode
        for eid, ep in self.episodes.items():
            validate_episode(self, eid, ep)
        self._validate_overlays()

    def _units_by(self, level: int, units: int | None):
        """Units of levels 1..[level]; of [level] itself only the first [units], if given."""
        for lv in self.levels:
            n = lv.get("ordinal", 0)
            if n < level or (n == level and units is None):
                yield from lv.get("units", [])
            elif n == level:
                yield from lv.get("units", [])[:units]

    def tokens_by(self, level: int, units: int | None = None) -> set[str]:
        """Words (newsroom.tokens) of the vocab and sentences that the lessons of levels 1..[level] teach (see _units_by)."""
        from newsroom import tokens
        out: set[str] = set()
        for u in self._units_by(level, units):
            for k in u.get("lessons", []):
                for v in k.get("vocab", []):
                    if v in self.vocab:
                        out |= tokens(self.vocab[v]["text"]) | tokens(self.vocab[v].get("feminine") or "") | tokens(self.vocab[v].get("plural") or "")
                for x in k.get("sentences", []):
                    if x in self.sentences:
                        out |= {t for s in [self.sentences[x]["text"]] + self.sentences[x].get("alt", []) for t in tokens(s)}
        return out

    def shipped_episodes(self) -> dict:
        """Release packs carry reviewed newsroom episodes only: nothing unreviewed is published."""
        return {eid: ep for eid, ep in self.episodes.items() if not self.release or ep.get("review", "draft_ai") in APPROVED}

    def taught_by(self, level: int, units: int | None = None) -> set[str]:
        """Vocab ids that the lessons of levels 1..[level] teach (see _units_by)."""
        return {v for u in self._units_by(level, units) for k in u.get("lessons", []) for v in k.get("vocab", [])}

    def _validate_vocab(self, vid: str, v: dict) -> None:
        rep, where = self.rep, f"vocab '{vid}'"
        review = v.get("review", "draft_ai")
        if review not in REVIEW:
            rep.err(where, f"review must be one of {REVIEW}")
        if v.get("audio_review", "pending") not in AUDIO_REVIEW:
            rep.err(where, f"audio_review must be one of {AUDIO_REVIEW}")
        if not v.get("text"):
            rep.err(where, "missing 'text'")
        if v.get("pos") not in POS:
            rep.err(where, f"pos must be one of {POS}")
        if v.get("gender") not in (None, "m", "f", "mf"):
            rep.err(where, "gender must be m, f or mf")
        if v.get("register", "neutral") not in REGISTERS:
            rep.err(where, f"register must be one of {REGISTERS}")
        strict = review in ("reviewed", "published")
        for key in ("ipa", "syllables"):
            if not v.get(key):
                (rep.err if strict else rep.warn)(where, f"no '{key}' yet" + ("" if strict else " (shown as unavailable)"))
        syl = v.get("syllables")
        if syl is not None and (not isinstance(syl, list) or not syl):
            rep.err(where, "syllables must be a non-empty list")
        elif syl and "stress" in v and not (0 <= int(v["stress"]) < len(syl)):
            rep.err(where, "stress must index into syllables")
        if v.get("ipa") and re.search(r"[A-Z/\[\]]", v["ipa"]):
            rep.err(where, "ipa must be bare lowercase IPA without slashes or brackets")
        for r in v.get("related", []):
            if r not in self.vocab:
                rep.err(where, f"unknown related vocab '{r}'")
        for key in ("examples", "expressions"):
            for s in v.get(key, []):
                if s not in self.sentences:
                    rep.err(where, f"unknown {key[:-1]} sentence '{s}'")

    def _validate_levels(self) -> None:
        rep, cid = self.rep, self.id
        stage_ords = {s["ordinal"] for s in self.meta["stages"]}
        expected = 1
        for lvl in self.levels:
            where = self.where(f"levels/{lvl['_file']}")
            o = lvl.get("ordinal")
            if o != expected:
                rep.err(where, f"ordinal should be {expected} (levels must be consecutive)")
            expected = (o or expected) + 1
            lid = f"{cid}.l{(o or 0):02d}"
            if lvl.get("id") != lid:
                rep.err(where, f"id must be '{lid}'")
            self.kinds[lvl.get("id", lid)] = "level"
            if lvl.get("stage") not in stage_ords:
                rep.err(where, f"stage {lvl.get('stage')} is not defined in course.yaml")
            if lvl.get("cefr") not in CEFR:
                rep.err(where, f"unknown CEFR {lvl.get('cefr')!r}")
            units = lvl.get("units") or []
            if not units:
                rep.err(where, "a level needs at least one unit")
            for j, u in enumerate(units, start=1):
                uw = f"{where} unit {j}"
                uid = u.get("id", "")
                if uid != f"{lid}.u{j}":
                    rep.err(uw, f"unit id must be '{lid}.u{j}'")
                self.kinds[uid] = "unit"
                for g in u.get("grammar", []):
                    if g not in self.grammar:
                        rep.err(uw, f"unknown grammar '{g}'")
                lessons = u.get("lessons") or []
                if not lessons:
                    rep.err(uw, "a unit needs at least one lesson")
                for k, les in enumerate(lessons, start=1):
                    kw = f"{uw} lesson {k}"
                    kid = les.get("id", "")
                    if kid != f"{uid}.k{k}":
                        rep.err(kw, f"lesson id must be '{uid}.k{k}'")
                    self.kinds[kid] = "lesson"
                    kind = les.get("kind", "learn")
                    if kind not in LESSON_KINDS:
                        rep.err(kw, f"kind must be one of {LESSON_KINDS}")
                    for w in les.get("vocab", []):
                        if w not in self.vocab:
                            rep.err(kw, f"unknown vocab '{w}'")
                    for s in les.get("sentences", []):
                        if s not in self.sentences:
                            rep.err(kw, f"unknown sentence '{s}'")
                    if kind in ("learn", "practice") and len(les.get("vocab", [])) < 2:
                        rep.err(kw, f"a {kind} lesson needs at least 2 vocab items")
                    if kind in ("review", "checkpoint") and k == 1 or (kind == "listening" and k == 1 and not les.get("vocab")):
                        rep.err(kw, f"a {kind} lesson cannot be the first lesson of a unit")
                    if kind == "speaking" and not les.get("sentences") and not les.get("vocab"):
                        rep.err(kw, "a speaking lesson needs items to say")
            for s in lvl.get("scenarios", []):
                if s not in self.scenarios:
                    rep.err(where, f"unknown scenario '{s}'")
            test = lvl.get("test")
            if test is not None and not (50 <= int(test.get("pass_mark", 80)) <= 100):
                rep.err(where, "test.pass_mark must be between 50 and 100")

    def _validate_scenarios(self) -> None:
        # Detailed scenario validation lives in scenarios.py (added with WP4) when present.
        try:
            from scenarios import validate_scenario  # type: ignore
        except ImportError:
            return
        for sid, sc in self.scenarios.items():
            validate_scenario(self, sid, sc)

    def _validate_overlays(self) -> None:
        rep = self.rep
        shipping = set(self.meta["explain_langs"])
        for lang, overlay in self.overlays.items():
            for iid, fields in overlay.items():
                kind = self.kinds.get(iid)
                if kind is None:
                    rep.err(self.where(f"i18n/{lang}"), f"translation for unknown id '{iid}'")
                    continue
                allowed, _ = I18N_FIELDS[kind]
                for f in fields:
                    if f not in allowed:
                        rep.err(self.where(f"i18n/{lang}"), f"'{iid}': field '{f}' not allowed for {kind}")
                if kind in ("level", "unit") and "goals" in fields:
                    normalise_goals(fields["goals"], self.where(f"i18n/{lang}") + f" '{iid}'", rep)
                if kind in ("vocab", "word") and "gloss" in fields and not (
                        isinstance(fields["gloss"], list) and fields["gloss"] and all(isinstance(g, str) and g.strip() for g in fields["gloss"])):
                    rep.err(self.where(f"i18n/{lang}"), f"'{iid}': gloss must be a non-empty list of strings")
        for lang in sorted(shipping | set(self.overlays)):
            missing = self.missing_for(lang)
            if lang in shipping:
                for iid, f in missing:
                    rep.err(f"{self.id}/{lang}", f"'{iid}' has no '{f}'")
            elif missing:  # a language still being translated: one line, not one per text
                rep.warn(f"{self.id}/{lang}", f"{len(missing)} texts not translated yet, shown in {self.meta['explain_langs'][0]} "
                                              f"(coverage {self.coverage(lang) * 100:.1f}%)")
            entries = self.pron.get(lang, {}).get("entries", {})
            for vid in entries:
                if vid not in self.vocab:
                    rep.err(self.where(f"pron/{lang}.yaml"), f"guide for unknown vocab '{vid}'")
            if lang in shipping:
                for vid in self.vocab:
                    if not entries.get(vid, {}).get("respelling"):
                        rep.warn(f"{self.id}/{lang}", f"'{vid}' has no pronunciation guide (shown as unavailable)")

    def missing_for(self, lang: str) -> list[tuple[str, str]]:
        overlay = self.overlays.get(lang, {})
        out = []
        for iid, kind in self.kinds.items():
            for f in sorted(I18N_FIELDS[kind][1]):
                if not overlay.get(iid, {}).get(f):
                    out.append((iid, f))
        return out

    def coverage(self, lang: str) -> float:
        required = sum(len(I18N_FIELDS[k][1]) for k in self.kinds.values())
        return 1.0 if required == 0 else round(1 - len(self.missing_for(lang)) / required, 4)

    # --- derived facts (computed from content, never typed by hand) ------------------------------
    def level_coverage(self, lvl: dict) -> list[str]:
        """CEFR bands of the grammar topics the level teaches, in CEFR order."""
        bands = {cefr_band(self.grammar[g]["cefr"]) for u in lvl.get("units", []) for g in u.get("grammar", []) if g in self.grammar}
        return [b for b in dict.fromkeys(cefr_band(c) for c in CEFR) if b in bands]

    def check_coverage(self) -> None:
        for lvl in self.levels:
            cov = self.level_coverage(lvl)
            where = self.where(f"levels/{lvl['_file']}")
            if not cov:
                self.rep.warn(where, "CEFR coverage unavailable: the level teaches no grammar topics, so no CEFR line is shown "
                                     "(the hand-written cefr label is not used as a classification)")
            elif lvl.get("cefr") in CEFR and cefr_band(lvl["cefr"]) not in cov:
                self.rep.warn(where, f"cefr '{lvl['cefr']}' does not match the grammar it teaches (covers parts of {', '.join(cov)})")

    def first_units(self) -> tuple[dict[str, str], dict[str, str]]:
        """The unit where each vocab item and sentence first appears, in course order (lesson lists as authored)."""
        first_v: dict[str, str] = {}
        first_s: dict[str, str] = {}
        for lvl in self.levels:
            for u in lvl.get("units", []):
                for les in u.get("lessons", []):
                    for v in les.get("vocab", []):
                        first_v.setdefault(v, u["id"])
                    for s in les.get("sentences", []):
                        first_s.setdefault(s, u["id"])
        return first_v, first_s

    def outcomes(self, iid: str, ov: dict) -> list[dict]:
        goals = normalise_goals(ov.get(iid, {}).get("goals"), iid, Report())
        return [{"text": g["text"], "review": g["review"]} for g in goals if not self.release or g["review"] in APPROVED]

    # --- packing ---------------------------------------------------------------------------------
    def build_packs(self, lang: str) -> list[tuple[str, dict]]:
        ov = self.overlays.get(lang, {})
        pron = self.pron.get(lang, {"general": {}, "entries": {}})
        base = self.meta["explain_langs"][0]
        if lang not in self.meta["explain_langs"]:
            # A language still being translated: untranslated items show the shipping language's text (the pack stays
            # incomplete, so only test builds offer it). An item with any translation uses only its own fields.
            ov = {**self.overlays.get(base, {}), **ov}
            bp = self.pron.get(base, {})
            pron = {k: pron.get(k) or bp.get(k) for k in ("general", "sounds")} | {"entries": {**bp.get("entries", {}), **pron.get("entries", {})}}
        t = lambda iid, f, default=None: ov.get(iid, {}).get(f, default)  # noqa: E731
        reg = self.registry[self.meta["target"]]
        complete = not self.missing_for(lang)
        packs = []
        first_v, first_s = self.first_units()
        for stage in self.meta["stages"]:
            levels = [lv for lv in self.shipped_levels() if lv["stage"] == stage["ordinal"]]
            if not levels:
                continue
            vocab_ids, sent_ids, gram_ids, scen_ids = set(), set(), set(), set()
            out_levels = []
            for lv in levels:
                units = []
                level_vocab, level_sent = [], []
                for u in lv["units"]:
                    gram_ids.update(u.get("grammar", []))
                    lessons, seen_v, seen_s = [], [], []
                    for les in u["lessons"]:
                        kind = les.get("kind", "learn")
                        v, s = list(les.get("vocab", [])), list(les.get("sentences", []))
                        if kind in ("review", "checkpoint", "listening") and not v and not s:
                            v, s = list(dict.fromkeys(seen_v)), list(dict.fromkeys(seen_s))
                        seen_v += les.get("vocab", [])
                        seen_s += les.get("sentences", [])
                        vocab_ids.update(v)
                        sent_ids.update(s)
                        lessons.append({"id": les["id"], "kind": kind, "title": t(les["id"], "title"), "vocab": v, "sentences": s})
                    level_vocab += seen_v
                    level_sent += seen_s
                    units.append({"id": u["id"], "title": t(u["id"], "title"), "description": t(u["id"], "description"),
                                  "tip": t(u["id"], "tip"), "grammar": u.get("grammar", []), "lessons": lessons,
                                  "outcomes": self.outcomes(u["id"], ov),
                                  "new_vocab": [v for v in dict.fromkeys(seen_v) if first_v.get(v) == u["id"]],
                                  "new_sentences": [x for x in dict.fromkeys(seen_s) if first_s.get(x) == u["id"]]})
                level_scen = sorted(sid for sid, sc in self.scenarios.items() if self.scenario_ships(sc)
                                    and (sid in lv.get("scenarios", []) or sc.get("unlock_level") == lv["ordinal"]))
                for unit in units:  # practice situations: this level's scenarios that use the unit's words
                    words = {v for les in unit["lessons"] for v in les["vocab"]}
                    unit["situations"] = [sid for sid in level_scen if words & set(self.scenarios[sid].get("vocab", []))]
                scen_ids.update(level_scen)
                test = lv.get("test") or {}
                out_levels.append({
                    "id": lv["id"], "ordinal": lv["ordinal"], "stage": lv["stage"], "cefr": lv["cefr"],
                    "title": t(lv["id"], "title"), "description": t(lv["id"], "description"),
                    # `goals` (plain strings, read by older apps) holds approved outcomes only; `outcomes` adds the review
                    # state, so debug builds can show drafts marked as unapproved.
                    "goals": [g["text"] for g in self.outcomes(lv["id"], ov) if g["review"] in APPROVED],
                    "outcomes": self.outcomes(lv["id"], ov), "coverage": self.level_coverage(lv),
                    "units": units, "scenarios": level_scen,
                    "episode": next((eid for eid, ep in self.shipped_episodes().items() if ep.get("level") == lv["ordinal"]), None),
                    "test": {"pass_mark": int(test.get("pass_mark", 80)),
                             "vocab": list(dict.fromkeys(level_vocab)), "sentences": list(dict.fromkeys(level_sent))},
                })
            # Closure: example sentences, related words and grammar examples used by included items.
            for vid in list(vocab_ids):
                sent_ids.update(self.vocab[vid].get("examples", []) + self.vocab[vid].get("expressions", []))
            vocab_ids.update(r for vid in list(vocab_ids) for r in self.vocab[vid].get("related", []))
            for gid in gram_ids:
                sent_ids.update(self.grammar[gid].get("examples", []))
            for sc in scen_ids:
                vocab_ids.update(self.scenarios[sc].get("vocab", []))
            ordinals = {lv["ordinal"] for lv in levels}
            ep_ids = sorted(eid for eid, ep in self.shipped_episodes().items() if ep.get("level") in ordinals)
            for eid in ep_ids:
                vocab_ids.update(self.episodes[eid].get("vocab", []) + self.episodes[eid].get("new", []))
            pack = {
                "format": FORMAT,
                "pack": {"course": self.id, "explain": lang, "stage": stage["ordinal"], "version": self.meta["version"],
                         "complete": complete, "coverage": self.coverage(lang), "release": self.release},
                "course": {"id": self.id, "target": self.meta["target"], "native_name": reg["native_name"],
                           "tts": reg["tts"], "direction": reg["direction"], "flag": self.meta.get("flag"),
                           "title": t(self.id, "title"), "description": t(self.id, "description")},
                "stage": {"ordinal": stage["ordinal"], "cefr": stage.get("cefr", []), "title": t(stage["id"], "title")},
                "levels": out_levels,
                "vocab": {vid: self._vocab_out(vid, t, pron) for vid in sorted(vocab_ids)},
                "sentences": {sid: {"text": self.sentences[sid]["text"], "alt": self.sentences[sid].get("alt", []),
                                    "tr": t(sid, "tr"), "tr_alt": t(sid, "alt", []), "note": t(sid, "note")}
                                   | {k: self.sentences[sid][k] for k in ("from", "how") if k in self.sentences[sid]}
                              for sid in sorted(sent_ids)},
                "grammar": {gid: {"cefr": self.grammar[gid]["cefr"], "title": t(gid, "title"), "summary": t(gid, "summary"),
                                  "body": t(gid, "body"), "examples": self.grammar[gid].get("examples", [])}
                            for gid in sorted(gram_ids)},
                "scenarios": {sid: self._scenario_out(sid, t) for sid in sorted(scen_ids)},
                "episodes": {eid: __import__("newsroom").episode_out(self, eid, self.episodes[eid], t) for eid in ep_ids},
                "words": {wid: {k: w[k] for k in ("text", "ipa", "of", "review") if k in w} | {"gloss": t(wid, "gloss", []), "note": t(wid, "note")}
                          for wid, w in sorted(self.words.items())},
                "pronunciation": {"general": pron["general"], "sounds": [
                    {"id": snd["id"], "review": snd.get("review", "draft_ai"), "title": snd["title"], "body": snd["body"],
                     # Only the examples this stage teaches: they are the ones with a meaning, IPA and voice in this pack.
                     "groups": [{"label": g["label"], "words": [w for w in g["words"] if w in vocab_ids]} for g in snd.get("groups") or []]}
                    # Release packs carry only checked sounds guidance, as with learning outcomes.
                    for snd in pron.get("sounds", []) if not self.release or snd.get("review", "draft_ai") in APPROVED]},
            }
            packs.append((f"{self.id}-{lang}-s{stage['ordinal']:02d}", pack))
        return packs

    def shipped_levels(self) -> list[dict]:
        """Every level, except in release packs when the course sets `release_levels`: levels above it wait for an update."""
        cap = self.meta.get("release_levels") if self.release and not self.all_levels else None
        return [lv for lv in self.levels if cap is None or lv["ordinal"] <= cap]

    def scenario_ships(self, sc: dict) -> bool:
        """Story scenes stay out of the store app until they are approved; test builds have them."""
        return not sc.get("story") or not self.release or self.all_levels or sc.get("review", "draft_ai") in APPROVED

    def _vocab_out(self, vid: str, t, pron: dict) -> dict:
        v = self.vocab[vid]
        guide = pron["entries"].get(vid, {})
        keys = ("text", "pos", "gender", "plural", "feminine", "feminine_ipa", "ipa", "syllables", "stress", "register", "emoji",
                "related", "examples", "expressions", "review")
        out = {k: v[k] for k in keys if k in v}
        out.update(gloss=t(vid, "gloss", []), note=t(vid, "note"), usage=t(vid, "usage"),
                   respelling=guide.get("respelling"), stress_note=guide.get("stress"), audio=v.get("audio", "tts"))
        return out

    def _scenario_out(self, sid: str, t) -> dict:
        sc = self.scenarios[sid]
        try:
            from scenarios import scenario_out  # type: ignore
            return scenario_out(self, sid, sc, t)
        except ImportError:
            return {"source": sc, "i18n": {f: t(sid, f) for f in I18N_FIELDS["scenario"][0]}}


def compile_all(content_dir: Path, out_dir: Path | None, rep: Report, release: bool = False,
                loaded: list | None = None, all_levels: bool = False) -> dict:
    registry = load_registry(content_dir, rep)
    courses, packs = [], []
    for course_dir in sorted(p for p in content_dir.iterdir() if p.is_dir() and (p / "course.yaml").exists()):
        c = Course(course_dir, registry, rep, release, all_levels)
        before = len(rep.errors)
        c.load()
        if len(rep.errors) > before:
            continue
        c.validate()
        if len(rep.errors) > before:
            continue
        c.check_coverage()
        if loaded is not None:
            loaded.append(c)
        langs = sorted(set(c.meta["explain_langs"]) | set(c.overlays))
        courses.append({"id": c.id, "target": c.meta["target"], "version": c.meta["version"],
                        "levels": [lv["ordinal"] for lv in c.shipped_levels()],
                        "explain": [{"lang": lg, "shipping": lg in c.meta["explain_langs"],
                                     "complete": not c.missing_for(lg), "coverage": c.coverage(lg)} for lg in langs]})
        for lang in langs:
            for pack_id, pack in c.build_packs(lang):
                data = json.dumps(pack, ensure_ascii=False, sort_keys=True, separators=(",", ":")).encode("utf-8")
                entry = {"id": pack_id, "course": c.id, "explain": lang, "stage": pack["pack"]["stage"],
                         "version": c.meta["version"], "complete": pack["pack"]["complete"], "file": f"{pack_id}.json",
                         "sha256": hashlib.sha256(data).hexdigest(), "size": len(data),
                         "levels": [lv["ordinal"] for lv in pack["levels"]]}
                packs.append(entry)
                if out_dir is not None and not rep.errors:
                    out_dir.mkdir(parents=True, exist_ok=True)
                    (out_dir / entry["file"]).write_bytes(data)
    index = {"format": FORMAT, "languages": list(registry.values()), "courses": courses, "packs": packs}
    if out_dir is not None and not rep.errors:
        out_dir.mkdir(parents=True, exist_ok=True)
        for stale in out_dir.glob("*.json"):
            if stale.name != "index.json" and stale.name not in {p["file"] for p in packs}:
                stale.unlink()
        (out_dir / "index.json").write_text(json.dumps(index, indent=2, ensure_ascii=False), encoding="utf-8")
    return index


def verify_release(pack_dir: Path) -> list[str]:
    """Problems that make `pack_dir` unfit for a release build: a pack not built with --release, a learning outcome that is
    not reviewed/published, or a level `goals` text (read by older apps) that is not an approved outcome."""
    problems: list[str] = []
    files = sorted(f for f in pack_dir.glob("*.json") if f.name != "index.json" and not f.name.startswith("v1-map-"))
    if not files:
        return [f"{pack_dir}: no content packs"]
    for f in files:
        pack = json.loads(f.read_text(encoding="utf-8"))
        if pack.get("pack", {}).get("release") is not True:
            problems.append(f"{f.name}: not built with --release")
        for lv in pack.get("levels", []):
            approved = set()
            for item in [lv] + lv.get("units", []):
                for o in item.get("outcomes", []):
                    if o.get("review") in APPROVED:
                        approved.add(o.get("text"))
                    else:
                        problems.append(f"{f.name}: {item['id']}: outcome in state '{o.get('review')}': {o.get('text')}")
            for g in lv.get("goals", []):
                if g not in approved:
                    problems.append(f"{f.name}: {lv['id']}: goal without an approved outcome: {g}")
    return problems


def review_sheet(c: Course) -> str:
    """Learning outcomes per level and unit that still need the owner's review."""
    lines = [f"Learning outcomes awaiting review, course {c.id}:"]
    for lang in sorted(c.overlays):
        ov, pending = c.overlays[lang], 0
        for lvl in c.levels:
            for iid in [lvl["id"]] + [u["id"] for u in lvl.get("units", [])]:
                for g in normalise_goals(ov.get(iid, {}).get("goals"), iid, Report()):
                    if g["review"] not in APPROVED:
                        pending += 1
                        lines.append(f"  [{lang}] {iid} ({g['review']}): {g['text']}")
        lines.append(f"  [{lang}] {pending} outcome(s) not yet reviewed")
    return "\n".join(lines)


def coverage_markdown(courses: list[Course]) -> str:
    out = ["# CEFR coverage by level", "",
           "Generated by `tools/content/compile.py --report` from the CEFR label of the grammar topics each level teaches.",
           'App levels are not CEFR levels: the app only says "Covers parts of …". Practice scenarios are not counted.',
           "A level that teaches no grammar topics has no CEFR coverage: it is reported as unavailable, never guessed from",
           "the hand-written label.", ""]
    for c in courses:
        out += [f"## Course `{c.id}`", "", "| Level | Written band | Grammar topics | Shown in the app |", "|---|---|---|---|"]
        for lvl in c.levels:
            grams = [c.grammar[g]["cefr"] for u in lvl.get("units", []) for g in u.get("grammar", []) if g in c.grammar]
            counts = ", ".join(f"{grams.count(x)} × {x}" for x in sorted(set(grams), key=CEFR.index))
            cov = c.level_coverage(lvl)
            out.append(f"| {lvl['ordinal']} | {lvl.get('cefr')} | {counts or '—'} | "
                       f"{'Covers parts of ' + ' and '.join(cov) if cov else 'Unavailable (no grammar topics; no CEFR line)'} |")
        out.append("")
    return "\n".join(out)


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--content", type=Path, default=REPO / "content")
    ap.add_argument("--out", type=Path, default=REPO / "content-packs" / "build")
    ap.add_argument("--check", action="store_true", help="validate only")
    ap.add_argument("--report", action="store_true", help="print per-pair coverage")
    ap.add_argument("--quiet", action="store_true", help="do not list warnings")
    ap.add_argument("--release", action="store_true", help="leave unreviewed learning outcomes out of the packs")
    ap.add_argument("--all-levels", action="store_true", help="with --release: keep levels above release_levels (QA app)")
    ap.add_argument("--verify-release", type=Path, metavar="DIR", help="check built packs in DIR are fit for a release build")
    args = ap.parse_args(argv)
    if args.verify_release:
        problems = verify_release(args.verify_release)
        for msg in problems:
            print(f"error: {msg}", file=sys.stderr)
        print(f"release check: {'FAILED, ' + str(len(problems)) + ' problem(s)' if problems else 'ok'} ({args.verify_release})")
        return 1 if problems else 0
    rep = Report()
    loaded: list[Course] = []
    try:
        index = compile_all(args.content, None if args.check else args.out, rep, args.release, loaded, args.all_levels)
    except yaml.YAMLError as e:
        print("error: invalid YAML: " + " ".join(str(e).split()), file=sys.stderr)
        return 1
    if not args.quiet:
        for w in rep.warnings:
            print(f"warning: {w}")
    for e in rep.errors:
        print(f"error: {e}", file=sys.stderr)
    if args.report:
        for c in index["courses"]:
            for e in c["explain"]:
                print(f"{c['id']} explained in {e['lang']}: {e['coverage'] * 100:.1f}% "
                      f"{'complete' if e['complete'] else 'incomplete'}{' (shipping)' if e['shipping'] else ''}")
        for c in loaded:
            print(review_sheet(c))
        if loaded and args.content.resolve() == (REPO / "content").resolve():
            (REPO / "docs" / "CEFR_COVERAGE.md").write_text(coverage_markdown(loaded), encoding="utf-8")
            print("wrote docs/CEFR_COVERAGE.md")
    print(f"{len(index['packs'])} pack(s), {len(rep.errors)} error(s), {len(rep.warnings)} warning(s)")
    return 1 if rep.errors else 0


if __name__ == "__main__":
    sys.path.insert(0, str(Path(__file__).resolve().parent))
    sys.exit(main())
