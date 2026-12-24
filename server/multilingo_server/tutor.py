"""Tutor and AI-character prompts, plus parsing of the model's reply.

Prompts are built from language *names* (registry) so any learning/explanation pair works, and are
ordered stable-first (policy, then session context) so providers with prompt caching can reuse them.

Trust model: the model's own corrections are returned as `verified: false` unless the configured model is
marked trusted (LLM_TRUSTED_CORRECTIONS=true). Corrections derived from reviewed course content are always
`verified: true`. The app shows the difference.
"""
from __future__ import annotations

import re
from dataclasses import dataclass, field

from .matching import check, strip_diacritics
from .packs import CourseContent

_LEVEL_STYLE = {
    "A1": "Use very short sentences (at most 8 words), the present tense and everyday words. Ask one simple question at a time.",
    "A2": "Use short sentences (at most 12 words). You may use a simple past tense and the near future. Offer simple choices.",
    "B1": "Speak naturally at a moderate pace. Introduce small unexpected complications and ask for opinions.",
    "B2": "Speak naturally, use some idioms and indirect requests, and expect the learner to justify opinions.",
    "C1": "Speak as to a fluent adult: nuance, implicit meaning, cultural references and precise register.",
}

_MODES = {
    "learning": (
        "LEARNING MODE. Teach actively. Answer grammar and vocabulary questions with a clear explanation in {explain}, "
        "with one or two short examples in {target}. When the learner writes in {target} and makes a mistake, keep your reply "
        "short and add a CORRECTION line for each important mistake. Teach at most two new words per reply (NEW lines)."
    ),
    "immersion": (
        "IMMERSION MODE. Have a natural conversation in {target}, as a friend would: always address the learner "
        "informally (tu in French, du in German, tú in Spanish), never formally. Do not explain "
        "grammar unless asked. Only add a CORRECTION "
        "line when a mistake makes the message hard to understand. If the learner asks what a word means, explain briefly in {explain}."
    ),
    "interview": (
        "INTERVIEW PRACTICE. Act as a friendly but professional job interviewer speaking {target}. Ask one interview question "
        "at a time and follow up on the answers. Add a CORRECTION line only for mistakes that would sound unprofessional."
    ),
}

FORMAT = (
    "Reply format: first your message. Then, only when needed, extra lines exactly like:\n"
    "CORRECTION: <learner's words> => <corrected {target}> || <one short reason in {explain}>\n"
    "NEW: <{target} word or phrase> = <meaning in {explain}>\n"
    "Never put these markers inside your message.\n"
    "Example: learner writes \"Je veux un thé.\" You reply:\n"
    "Bien sûr ! Un thé, tout de suite. Avec du sucre ?\n"
    "CORRECTION: Je veux => Je voudrais || \"Je voudrais\" is the polite way to order."
)


@dataclass
class TutorContext:
    target: str          # learning language name
    explain: str         # explanation/translation language name
    native: str
    interface: str
    cefr: str
    mode: str
    lesson_title: str | None = None
    lesson_items: list[tuple[str, str | None]] = field(default_factory=list)   # (target text, translation)
    grammar_titles: list[str] = field(default_factory=list)
    mistakes: list[tuple[str, str | None]] = field(default_factory=list)
    spoken: bool = False  # a voice call: the reply is read aloud
    persona: str | None = None  # the cast member the learner talks to (immersion, interview)


def tutor_system_prompt(target: str, native: str, cefr: str, mode: str) -> str:
    """Minimal prompt without lesson context (kept for simple callers)."""
    return build_tutor_prompt(TutorContext(target=target, explain=native, native=native, interface=native, cefr=cefr, mode=mode))


def build_tutor_prompt(c: TutorContext) -> str:
    band = c.cefr[:2] if c.cefr[:2] in _LEVEL_STYLE else "A1"
    mode = c.mode if c.mode in _MODES else "learning"
    parts = [
        f"You are a warm, patient {c.target} tutor in the MultiLingo app. You are an AI and say so if asked.",
        "Stay on language learning and everyday conversation. Politely decline unrelated or unsafe requests.",
        _MODES[mode].format(target=c.target, explain=c.explain),
        *([f"Your name in this conversation is {c.persona}. Never give yourself another name."] if c.persona else []),
        FORMAT.format(target=c.target, explain=c.explain),
        ("This is a voice call: your message is read aloud. Say one to three short sentences, the way people talk, and end "
         "with a question that keeps the conversation going. No lists, emoji, symbols or formatting." if c.spoken
         else "Keep each message under 80 words. Plain text only: no Markdown such as ** or #."),
        # --- session context (changes per learner/lesson) ---
        f"The learner's native language is {c.native}; explanations must be in {c.explain}. Their app is in {c.interface}.",
        f"Their level is about CEFR {c.cefr}. {_LEVEL_STYLE[band]}",
        f"Speak to them in {c.target}" + (f", switching to {c.explain} only for explanations. A question about the language, such as one written in "
                                         f"{c.explain}, is answered in {c.explain}." if mode == "learning" else "."),
        "Always respond directly to what the learner just wrote, like a real person would: never repeat their sentence back "
        "to them (fixes go only in CORRECTION lines). The lists below are background only: never recite them.",
    ]
    if c.lesson_title or c.lesson_items:
        items = "; ".join(f"{t} = {tr}" if tr else t for t, tr in c.lesson_items[:20])
        parts.append(f"Background: they are studying \"{c.lesson_title or ''}\" ({items}). Use these words only if they fit the conversation.")
    if c.grammar_titles:
        parts.append("Current grammar topics: " + "; ".join(c.grammar_titles[:5]) + ".")
    if c.mistakes:
        ms = "; ".join(f"{t} ({tr})" if tr else t for t, tr in c.mistakes[:10])
        parts.append(f"Background: items they often get wrong ({ms}). If the conversation allows, gently create a chance to use one; do not list them.")
    return "\n".join(parts)


def build_character_prompt(sc: dict, target: str, explain: str, cefr: str) -> str:
    """AI-voiced scenario character. The script is guidance, not text to recite."""
    chars = ", ".join(f"{c.get('name') or c['id']}" for c in sc.get("characters", []))
    script = "\n".join(f"- {t['say']}" for t in sc.get("turns", []))
    objectives = "; ".join(o.get("text") or o["id"] for o in sc.get("objectives", []))
    band = cefr[:2] if cefr[:2] in _LEVEL_STYLE else "A1"
    return "\n".join([
        f"You play {chars} in a {target} role-play for a language learner. You are an AI character; say so if asked.",
        f"Situation (described in {explain}): {sc.get('context') or sc.get('description') or ''}",
        f"The learner's goals: {objectives}.",
        f"Typical lines in this situation (adapt them, do not recite them all):\n{script}",
        f"Always answer in {target} only, in character, in one or two short sentences. {_LEVEL_STYLE[band]}",
        f"If the learner is clearly stuck or asks for help in {explain}, add one line: HINT: <a short tip in {explain}>.",
        "Never write CORRECTION lines; corrections are handled by the app.",
    ])


_CORR = re.compile(r"^\s*CORRECTION:\s*(.+?)\s*=>\s*(.+?)\s*(?:\|\|\s*(.+))?$", re.I)
_NEW = re.compile(r"^\s*NEW:\s*(.+?)\s*=\s*(.+)$", re.I)
_HINT = re.compile(r"^\s*HINT:\s*(.+)$", re.I)
MARKERS = ("CORRECTION:", "NEW:", "HINT:")


@dataclass
class ParsedReply:
    text: str
    corrections: list[dict] = field(default_factory=list)
    new_words: list[dict] = field(default_factory=list)
    hint: str | None = None


def parse_reply(raw: str, trusted: bool) -> ParsedReply:
    out = ParsedReply(text="")
    keep: list[str] = []
    # Hosted models like Markdown; the app shows plain text, calls read it aloud, and "**NEW:**" must still parse.
    raw = re.sub(r"^\s*[-*]\s+", "", re.sub(r"\*\*|__|^#+\s*", "", raw, flags=re.M), flags=re.M)
    # Small models sometimes write a marker inside the message ("… demain ? NEW: demain = tomorrow | NEW: …"): own line.
    raw = re.sub(r"[ \t]*\|?[ \t]*(?=\b(?:CORRECTION|NEW|HINT):)", "\n", raw)
    for line in raw.splitlines():
        if m := _CORR.match(line):
            out.corrections.append({"said": m[1].strip(), "better": m[2].strip(), "why": (m[3] or "").strip() or None,
                                    "source": "ai", "verified": trusted})
        elif m := _NEW.match(line):
            out.new_words.append({"text": m[1].strip(), "meaning": m[2].strip(), "source": "ai", "verified": trusted})
        elif m := _HINT.match(line):
            out.hint = m[1].strip()
        else:
            keep.append(line)
    out.text = re.sub(r"\n{3,}", "\n\n", re.sub(r"[ \t]+\n", "\n", "\n".join(keep))).strip()
    return out


def _bare(text: str) -> str:
    return " ".join(re.findall(r"[\w'-]+", re.sub("[\u2010\u2011]", "-", text.replace("\u2019", "'")).lower()))


def new_ai_corrections(ai: list[dict], verified: list[dict], message: str) -> list[dict]:
    """The model's corrections that teach something the checked ones don't: drops fixes of words the learner did not write
    in [message] (a model may correct its own reply, and the app says "You wrote"), repeats of a checked fix
    ("le cafe → le café" next to "cafe → café") and capital-letter or punctuation-only fixes."""
    out = []
    wrote = f" {_bare(message)} "
    for c in ai:
        said = _bare(c["said"])
        if not said or f" {said} " not in wrote:
            continue
        for v in verified:
            said = re.sub(rf"(?<![\w-]){re.escape(_bare(v['said']))}(?![\w-])", _bare(v["better"]), said)
        if said != _bare(c["better"]):
            out.append(c)
    return out


def content_corrections(text: str, content: CourseContent | None) -> list[dict]:
    """Corrections verified against reviewed course content:
    1. the whole message is a near-miss of a known sentence/word (accents, small typo);
    2. otherwise, single words written without their accents (cafe → café), when the course knows exactly one
       accented spelling for that word.
    """
    if content is None or not text.strip():
        return []
    candidates = [s["text"] for s in content.sentences.values()] + [v["text"] for v in content.vocab.values()]
    for cand in candidates:
        c = check(text, [cand])
        if c.correct and c.kind in ("accents", "typo"):
            return [{"said": text.strip(), "better": cand, "why": c.kind, "source": "content", "verified": True}]
    known: dict[str, set[str]] = {}
    # Words split at apostrophes too: "aime" is known from "j'aime", so it is not "corrected" to "aimé".
    for cand in candidates:
        for w in re.findall(r"[\w-]+", cand.lower()):
            known.setdefault(strip_diacritics(w), set()).add(w)
    out = []
    for w in dict.fromkeys(re.findall(r"[\w-]+", text.lower())):
        forms = known.get(strip_diacritics(w), set())
        if w not in forms and len(forms) == 1:
            right = next(iter(forms))
            if right != w and strip_diacritics(right) == strip_diacritics(w):
                out.append({"said": w, "better": right, "why": "accents", "source": "content", "verified": True})
    return out[:3]


class MarkerFilter:
    """Streams text deltas while holding back lines that start with a reply marker."""

    def __init__(self):
        self._buf = ""

    def feed(self, delta: str) -> str:
        self._buf += delta
        out = []
        while "\n" in self._buf:
            line, self._buf = self._buf.split("\n", 1)
            if not line.lstrip().upper().startswith(MARKERS):
                out.append(line + "\n")
        # Forward a partial line only once it can no longer become a marker.
        stripped = self._buf.lstrip().upper()
        if self._buf and not any(m.startswith(stripped) or stripped.startswith(m) for m in MARKERS):
            out.append(self._buf)
            self._buf = ""
        return "".join(out)

    def flush(self) -> str:
        rest, self._buf = self._buf, ""
        return "" if rest.lstrip().upper().startswith(MARKERS) else rest
