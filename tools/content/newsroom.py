"""Kami Newsroom episodes: validation and packing (imported by compile.py). See docs/NEWSROOM_PROPOSAL.md.

An episode is a short funny news story told by two presenters, then a Word Challenge about it. Source files hold only the
learning language; everything the learner reads in their own language lives in i18n/<lang>/ overlays.

Source (content/<course>/newsroom/*.yaml):

    - id: fr.nw.l09
      level: 9                        # shown in this level, between its units 2 and 3
      emoji: "🛗"                     # the backdrop picture
      cast: [{id: anchor, voice: f}, {id: reporter, voice: m}, {id: driver, voice: m, guest: true}]   # the anchor, the reporter, then any
                                      # guests the reporter meets on location; faces and voices: app/src/main/assets/character-roles.json
      vocab: [fr.v.l-ascenseur]       # taught words the story uses (taught at this level or before)
      new: [fr.v.le-bouton]           # at most 10 words introduced by the story (vocab entries no lesson teaches)
      headline: "Vingt minutes dans l'ascenseur !"
      lines:
        - {id: l1, by: anchor, say: "Bonsoir !", face: happy, gesture: wave, show: "🧳", gag: false, beat: 0.6}
      outro: {high: {by: anchor, say: "…"}, mid: {…}, low: {…}}
      challenge:                      # 5-10 questions, all about the story
        - {type: meaning, word: fr.v.l-ascenseur}              # choose the meaning
        - {type: write, word: fr.v.la-cle}                     # type the meaning
        - {type: blank, line: l8, answer: appuie, options: [monte, reste], word: fr.v.appuyer-sur}
        - {type: listen, line: l8, word: fr.v.le-bouton}       # hear a presenter's line, rebuild it from tiles
        - {type: order, line: l12, word: fr.v.l-escalier, accept: ["Ce soir, je prends l'escalier !"]}
        - {type: build, word: fr.v.appuyer-sur, tiles: [J'appuie, sur, le, bouton, monte], accept: ["J'appuie sur le bouton."]}
        - {type: truefalse, id: q4, say: "Le monsieur reste deux minutes dans l'ascenseur.", answer: false}

Overlay (i18n/<lang>/newsroom*.yaml), keyed by episode id:

    fr.nw.l09:
      title: Twenty minutes in the lift   # the card on Home and Learn
      headline: "Twenty minutes in the lift!"
      lines: {l1: "Good evening!"}
      outro: {high: "…", mid: "…", low: "…"}
      statements: {q4: "The man stays two minutes in the lift."}
      challenge: {build: "Say that you press the button."}   # optional prompts, by question type or id
"""
from __future__ import annotations

import re

FACES = {"neutral", "happy", "sad", "confused", "thinking", "surprised", "encouraging"}
GESTURES = {"idle", "wave", "talk", "explain", "think", "celebrate"}
TYPES = {"meaning", "write", "blank", "listen", "order", "build", "truefalse"}
OUTRO = ("high", "mid", "low")
MAX_NEW = 10  # raised from 3 by the owner (2026-12-16), for longer stories with guests
AFTER_UNIT = 2  # the app opens an episode once Unit 2 of its level is done (ui/learn/Level.kt), so later units' words are not known yet
PUNCT = ".,!?¿¡;:\"“”«»()…"  # what the app strips from a tile (AnswerChecker.tokenize)
LINE_ID = re.compile(r"^[a-z0-9_]+$")


def tokens(text: str) -> set[str]:
    """Lower-case words, with elided forms split off (l'escalier -> l', escalier) and digits ignored."""
    out = set()
    for x in re.findall(r"[^\W\d_]+(?:-[^\W\d_]+)*'?", text.lower().replace("’", "'")):
        out.add(x)
    return out


def validate_episode(course, eid: str, ep: dict) -> None:
    rep = course.rep
    w = f"episode '{eid}'"
    ordinals = {lv.get("ordinal") for lv in course.levels}
    level = ep.get("level")
    if level not in ordinals:
        rep.err(w, f"level {level!r} does not exist")
        return
    if sum(1 for o in course.episodes.values() if o.get("level") == level) > 1:
        rep.err(w, f"level {level} has more than one episode")
    if ep.get("review", "draft_ai") not in ("draft_ai", "draft_human", "reviewed", "published"):
        rep.err(w, f"unknown review state {ep.get('review')!r}")
    members = ep.get("cast", [])
    cast = {c.get("id") for c in members}
    presenters = [c.get("id") for c in members if not c.get("guest")]
    if len(presenters) != 2 or [c.get("id") for c in members[:2]] != presenters or len(cast) != len(members):
        rep.err(w, "'cast' needs exactly two presenters, first, then any guests (guest: true), each id once")
    taught = course.taught_by(level, AFTER_UNIT)
    for v in ep.get("vocab", []):
        if v not in course.vocab:
            rep.err(w, f"unknown vocab '{v}'")
        elif v not in taught:
            rep.err(w, f"'{v}' is not taught by level {level}: list it under 'new' or use another word")
    new = ep.get("new", [])
    if len(new) > MAX_NEW:
        rep.err(w, f"at most {MAX_NEW} new words, not {len(new)}")
    for v in new:
        if v not in course.vocab:
            rep.err(w, f"unknown new vocab '{v}'")
        elif v in taught:
            rep.err(w, f"'{v}' is already taught by level {level}: list it under 'vocab'")
    words = set(ep.get("vocab", [])) | set(new)
    lines = ep.get("lines") or []
    ids = [ln.get("id") for ln in lines]
    if len(lines) < 4 or len(set(ids)) != len(ids) or not all(isinstance(i, str) and LINE_ID.match(i) for i in ids):
        rep.err(w, "needs at least 4 lines with unique snake_case ids")
    by_id = {ln.get("id"): ln for ln in lines}
    for ln in lines:
        lw = f"{w} line '{ln.get('id')}'"
        if ln.get("by") not in cast:
            rep.err(lw, f"speaker {ln.get('by')!r} is not in the cast")
        if not ln.get("say"):
            rep.err(lw, "missing 'say'")
        if ln.get("face", "neutral") not in FACES:
            rep.err(lw, f"face must be one of {sorted(FACES)}")
        if ln.get("gesture", "talk") not in GESTURES:
            rep.err(lw, f"gesture must be one of {sorted(GESTURES)}")
    # Every word the presenters say should be met in the lessons up to this level (words or sentences), or be new here.
    known = course.tokens_by(level, AFTER_UNIT) | {x for v in new if v in course.vocab for x in tokens(course.vocab[v]["text"])}
    known |= {x for n in course.meta.get("names", []) for x in tokens(n)}
    # A form of a known word counts (prend of prendre, appuie of appuyer): the glossary says which word each form is of.
    # Every word of the base must be known ("de + envoyer" needs envoyer too); elided pieces (s' of s'appeler) do not count.
    known |= {x for wd in course.words.values() if wd.get("of") and {t for t in tokens(wd["of"]) if not t.endswith("'")} <= known
              for x in tokens(wd["text"])}
    # Everything the learner reads or hears: lines, closing lines, headline, true/false statements, blank choices and tiles.
    said = [ln.get("say", "") for ln in lines] + [(ep.get("outro") or {}).get(k, {}).get("say", "") for k in OUTRO] + [ep.get("headline", "")]
    said += [str(x) for q in ep.get("challenge") or [] for x in [q.get("say") or ""] + list(q.get("options") or []) + list(q.get("tiles") or [])]
    unknown = sorted({x for line in said for x in tokens(line)} - known)
    if unknown:  # an error, not a warning: the owner's rule is that no untaught word reaches the learner
        rep.err(w, f"not taught by Unit {AFTER_UNIT} of level {level} (teach it, list it under 'new', or reword): {', '.join(unknown)}")
    outro = ep.get("outro") or {}
    for k in OUTRO:
        o = outro.get(k) or {}
        if o.get("by") not in presenters or not o.get("say"):
            rep.err(w, f"outro.{k} needs a presenter ('by') and a line ('say')")
    qs = ep.get("challenge") or []
    if not 5 <= len(qs) <= 10:
        rep.err(w, "the challenge needs 5 to 10 questions")
    statements = []
    for n, q in enumerate(qs, 1):
        qw = f"{w} question {n}"
        t = q.get("type")
        if t not in TYPES:
            rep.err(qw, f"type must be one of {sorted(TYPES)}")
            continue
        # Every question is about the story: its word is one the story uses, its line is one of the story's lines.
        if t != "truefalse" and q.get("word") not in words:
            rep.err(qw, f"'word' must be one of the episode's vocab or new words, not {q.get('word')!r}")
        if t in ("blank", "listen", "order") and q.get("line") not in by_id:
            rep.err(qw, f"'line' must be one of the episode's lines, not {q.get('line')!r}")
        if t == "blank":
            say = by_id.get(q.get("line"), {}).get("say", "")
            if not q.get("answer") or not re.search(rf"(?<!\w){re.escape(q.get('answer', ''))}(?!\w)", say):
                rep.err(qw, f"answer {q.get('answer')!r} is not a whole word of its line")
            if len(q.get("options") or []) < 2:
                rep.err(qw, "needs at least 2 wrong options")
        if t in ("order", "build") and not q.get("accept"):
            rep.err(qw, "needs at least one accepted sentence")
        if t == "build" and not q.get("tiles"):
            rep.err(qw, "needs tiles")
        elif t == "build" and q.get("accept"):
            # The app joins tiles with spaces, so an elided word ("J'appuie") must be one tile.
            need = [x.strip(PUNCT) for x in q["accept"][0].split() if x.strip(PUNCT)]
            if any(need.count(x) > q["tiles"].count(x) for x in need):
                rep.err(qw, f"the tiles cannot build '{q['accept'][0]}' (an elided word is one tile)")
        if t == "truefalse":
            if not q.get("say") or not isinstance(q.get("answer"), bool) or not isinstance(q.get("id"), str):
                rep.err(qw, "a true/false question needs an id, a statement ('say') and answer: true or false")
            else:
                statements.append(q["id"])
    for lang in course.meta.get("explain_langs", []):
        ov = course.overlays.get(lang, {}).get(eid, {})
        lw = f"{course.id}/{lang} episode '{eid}'"
        for key in ("title", "headline"):
            if not ov.get(key):
                rep.err(lw, f"{key} is not translated")
        for key, wanted in (("lines", set(ids)), ("outro", set(OUTRO)), ("statements", set(statements))):
            have = set((ov.get(key) or {}).keys())
            for missing in sorted(wanted - have):
                rep.err(lw, f"{key}.{missing} is not translated")
            for extra in sorted(have - wanted):
                rep.err(lw, f"{key}.{extra} does not exist in the episode")


def episode_out(course, eid: str, ep: dict, t) -> dict:
    """Merges source and one overlay into the shape the app reads."""
    lines, outro, statements = t(eid, "lines", {}) or {}, t(eid, "outro", {}) or {}, t(eid, "statements", {}) or {}
    prompts = t(eid, "challenge", {}) or {}
    return {
        "id": eid, "level": ep["level"], "emoji": ep.get("emoji"), "title": t(eid, "title"),
        "review": ep.get("review", "draft_ai"),
        "headline": ep["headline"], "headline_tr": t(eid, "headline"),
        "cast": [{"id": c["id"], "voice": c.get("voice"), "guest": bool(c.get("guest")), "name": (t(eid, "roles", {}) or {}).get(c["id"]),
                  "emoji": c.get("emoji")}
                 for c in ep["cast"]],
        "vocab": ep.get("vocab", []), "new": ep.get("new", []),
        "lines": [{"id": ln["id"], "by": ln["by"], "say": ln["say"], "tr": lines.get(ln["id"]),
                   "face": ln.get("face", "neutral"), "gesture": ln.get("gesture", "talk"), "show": ln.get("show"),
                   "gag": bool(ln.get("gag")), "beat": float(ln.get("beat", 0.6))} for ln in ep["lines"]],
        "outro": {k: {"by": ep["outro"][k]["by"], "say": ep["outro"][k]["say"], "tr": outro.get(k)} for k in OUTRO},
        "challenge": [q | ({"tr": statements.get(q["id"])} if q["type"] == "truefalse" else {})
                      | ({"prompt": prompts.get(q.get("id") or q["type"])} if prompts.get(q.get("id") or q["type"]) else {})
                      for q in ep["challenge"]],
    }
