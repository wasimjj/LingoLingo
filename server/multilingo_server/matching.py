"""Deterministic answer matching — a faithful port of the app's AnswerChecker/ScenarioMatcher.

Used to ground AI conversations in reviewed content: objectives are only marked as met, and
corrections only shown as "verified", when the learner's words match accepted content answers.
"""
from __future__ import annotations

import re
import unicodedata
from dataclasses import dataclass

_PUNCT = re.compile(r"[.,!?¿¡;:\"“”«»()\[\]…]")
_WS = re.compile(r"\s+")


def normalize(s: str) -> str:
    s = s.lower().replace("’", "'").replace("‘", "'")
    return _WS.sub(" ", _PUNCT.sub(" ", s)).strip()


def strip_diacritics(s: str) -> str:
    s = s.replace("ß", "ss").replace("œ", "oe").replace("æ", "ae")
    return "".join(c for c in unicodedata.normalize("NFD", s) if unicodedata.category(c) != "Mn")


def levenshtein(a: str, b: str) -> int:
    if a == b:
        return 0
    if not a or not b:
        return len(a) or len(b)
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i] + [0] * len(b)
        for j, cb in enumerate(b, 1):
            cur[j] = min(cur[j - 1] + 1, prev[j] + 1, prev[j - 1] + (ca != cb))
        prev = cur
    return prev[-1]


@dataclass(frozen=True)
class Check:
    correct: bool
    best: str
    kind: str  # exact | accents | typo | none


def check(given_raw: str, accepted: list[str]) -> Check:
    given = normalize(given_raw)
    if not given or not accepted:
        return Check(False, accepted[0] if accepted else "", "none")
    for a in accepted:
        if normalize(a) == given:
            return Check(True, a, "exact")
    plain = strip_diacritics(given)
    for a in accepted:
        if strip_diacritics(normalize(a)) == plain:
            return Check(True, a, "accents")
    best, dist = accepted[0], 10**9
    for a in accepted:
        d = levenshtein(strip_diacritics(normalize(a)), plain)
        if d < dist:
            best, dist = a, d
    allowed = 2 if len(best) >= 12 else 1 if len(best) >= 5 else 0
    return Check(True, best, "typo") if dist <= allowed else Check(False, accepted[0], "none")


def _wildcard(pattern: str) -> re.Pattern:
    parts = normalize(pattern.replace("*", " wildcardx ")).split("wildcardx")
    body = r"\s*(.+?)\s*".join(re.escape(p.strip()) for p in parts)
    return re.compile(rf"^\s*{body}\s*$")


def _free(pattern: str, unless: list[str], said: str) -> bool:
    """`said` fits the pattern, and no free part (*) starts with one of the `unless` words ("Je suis serveur." is no name)."""
    m = _wildcard(pattern).match(said)
    words = {strip_diacritics(w) for w in unless}
    return bool(m) and not any(re.split(r"[ ',]", strip_diacritics(g))[0] in words for g in m.groups())


def _tokens(s: str) -> set[str]:
    return {strip_diacritics(t.strip(".,!?¿¡;:\"“”«»()…")) for t in s.split() if t.strip()}


@dataclass(frozen=True)
class ReplyMatch:
    turn_id: str
    reply_id: str
    objective: str | None
    quality: str  # exact | close | loose
    suggestion: str | None


def match_reply(turn: dict, text: str) -> ReplyMatch | None:
    said = normalize(text)
    if not said:
        return None
    close: ReplyMatch | None = None
    for r in turn.get("replies", []):
        for p in r["accept"]:
            if "*" in p:
                if _free(p, r.get("unless") or [], said):
                    return ReplyMatch(turn["id"], r["id"], r.get("objective"), "exact", None)
                continue
            c = check(text, [p])
            if c.correct:
                m = ReplyMatch(turn["id"], r["id"], r.get("objective"), "exact" if c.kind == "exact" else "close",
                               None if c.kind == "exact" else p)
                if m.quality == "exact":
                    return m
                close = close or m
    if close:
        return close
    toks, plain = _tokens(said), strip_diacritics(said)
    for r in turn.get("replies", []):
        groups = r.get("keywords") or []
        if groups and all(any((strip_diacritics(normalize(k)) in plain) if " " in k else
                              (strip_diacritics(normalize(k)) in toks) for k in g) for g in groups):
            suggestion = next((a for a in r["accept"] if "*" not in a), r["accept"][0])
            return ReplyMatch(turn["id"], r["id"], r.get("objective"), "loose", suggestion)
    return None


def scenario_progress(scenario: dict, learner_texts: list[str]) -> tuple[set[str], list[ReplyMatch]]:
    """Objectives met anywhere in a free conversation, judged only by content-defined replies."""
    met: set[str] = set()
    matches: list[ReplyMatch] = []
    for text in learner_texts:
        for turn in scenario.get("turns", []):
            m = match_reply(turn, text)
            if m:
                matches.append(m)
                if m.objective:
                    met.add(m.objective)
                break
    return met, matches
