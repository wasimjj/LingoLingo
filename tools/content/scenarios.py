"""Scenario validation and packing (imported by compile.py).

A scenario is a branching conversation in the learning language. Source files hold only the learning
language (character lines, accepted learner replies, keywords); everything the learner reads in their
own language (title, context, objectives, line translations, hints) lives in i18n/<lang>/ overlays.

Source shape (content/<course>/scenarios/*.yaml):

    - id: fr.sc.cafe-order-coffee
      category: cafe                 # greetings cafe shopping transport hotel everyday work problems
      cefr: A1.1
      unlock_level: 1                # course level that unlocks it
      setting: cafe                  # environment key (art)
      characters: [{id: waiter, voice: m}]
      vocab: [fr.v.le-cafe]          # review vocabulary (vocab ids)
      grammar: [fr.g.je-voudrais]    # optional grammar ids
      objectives: [greet, order]     # ids; text in the overlay
      story: true                    # optional: a scene of a story mission; nothing may give its twist away beforehand
      review: draft_ai               # story scenes only: not in the store app until reviewed or published
      retry: ["Pardon ?"]            # optional: what characters say when they don't understand
      start: t1
      turns:
        - id: t1
          by: waiter
          say: "Bonjour ! Qu'est-ce que je vous sers ?"
          replies:
            - id: coffee
              objective: order        # optional: completing this reply meets an objective
              next: t2                # next turn id
              accept: ["Un café, s'il vous plaît.", "Je voudrais un café."]   # * = any word(s)
              keywords: [[café]]      # optional: every group needs one word, for free-text answers
              unless: [serveur]       # optional: words a * may not start with ("Je suis serveur" is no name)
        - {id: t2, by: waiter, say: "Voilà !", end: true}

Overlay (i18n/<lang>/scenarios*.yaml), keyed by scenario id:

    fr.sc.cafe-order-coffee:
      title: Ordering a coffee
      description: …              # one line for the scenario list
      context: …                  # the situation, shown before starting
      characters: {waiter: Marc, the waiter}
      objectives: {greet: Say hello, order: Order a drink}
      turns: {t1: "Hello! What can I get you?", t2: "Here you go!"}   # translation of each character line
      hints: {t1: "Ask for a coffee politely."}                       # one per turn that has replies
      review_note: …              # optional, shown on the result screen
"""
from __future__ import annotations

import re

CATEGORIES = ["greetings", "cafe", "shopping", "transport", "hotel", "everyday", "work", "problems"]
TURN_ID = re.compile(r"^[a-z0-9_]+$")


def validate_scenario(course, sid: str, sc: dict) -> None:
    rep = course.rep
    w = f"scenario '{sid}'"
    if sc.get("category") not in CATEGORIES:
        rep.err(w, f"category must be one of {CATEGORIES}")
    from compile import CEFR  # local import to avoid a cycle at module load

    if sc.get("cefr") not in CEFR:
        rep.err(w, f"unknown CEFR {sc.get('cefr')!r}")
    if not isinstance(sc.get("unlock_level"), int) or sc["unlock_level"] < 1:
        rep.err(w, "unlock_level must be a positive level number")
    elif course.levels and sc["unlock_level"] > max(lv.get("ordinal", 0) for lv in course.levels):
        rep.err(w, f"unlock_level {sc['unlock_level']} is beyond the last level")
    for v in sc.get("vocab", []):
        if v not in course.vocab:
            rep.err(w, f"unknown vocab '{v}'")
    for g in sc.get("grammar", []):
        if g not in course.grammar:
            rep.err(w, f"unknown grammar '{g}'")
    chars = {c.get("id") for c in sc.get("characters", [])}
    if not chars:
        rep.err(w, "needs at least one character")
    objectives = sc.get("objectives") or []
    if not objectives or len(set(objectives)) != len(objectives):
        rep.err(w, "objectives must be a non-empty list of unique ids")
    turns = sc.get("turns") or []
    ids = [t.get("id") for t in turns]
    if len(set(ids)) != len(ids) or not all(isinstance(i, str) and TURN_ID.match(i) for i in ids):
        rep.err(w, "turn ids must be unique snake_case ids")
    by_id = {t.get("id"): t for t in turns}
    if sc.get("start") not in by_id:
        rep.err(w, f"start turn {sc.get('start')!r} does not exist")
        return
    met = set()
    for t in turns:
        tw = f"{w} turn '{t.get('id')}'"
        if t.get("by") not in chars:
            rep.err(tw, f"speaker {t.get('by')!r} is not a character")
        if not t.get("say"):
            rep.err(tw, "missing 'say'")
        replies = t.get("replies") or []
        if t.get("end"):
            if replies:
                rep.err(tw, "an end turn cannot have replies")
            continue
        if not replies:
            rep.err(tw, "a non-end turn needs replies (or end: true)")
        reply_ids = [r.get("id") for r in replies]
        if not all(isinstance(i, str) and TURN_ID.match(i) for i in reply_ids) or len(set(reply_ids)) != len(reply_ids):
            rep.err(tw, f"reply ids must be unique snake_case strings (YAML reads yes/no/on/off as booleans): {reply_ids}")
        for r in replies:
            rw = f"{tw} reply '{r.get('id')}'"
            if r.get("next") not in by_id:
                rep.err(rw, f"next turn {r.get('next')!r} does not exist")
            if not r.get("accept"):
                rep.err(rw, "needs at least one accepted answer")
            if r.get("objective") is not None:
                if r["objective"] not in objectives:
                    rep.err(rw, f"unknown objective {r['objective']!r}")
                met.add(r["objective"])
            for grp in r.get("keywords") or []:
                if not isinstance(grp, list) or not grp or not all(isinstance(k, str) and k for k in grp):
                    rep.err(rw, "keywords must be a list of non-empty word lists")
            unless = r.get("unless") or []
            if not isinstance(unless, list) or not all(isinstance(k, str) and k for k in unless):
                rep.err(rw, "unless must be a list of words")
            elif unless and not any("*" in a for a in r.get("accept") or []):
                rep.err(rw, "unless needs an accepted answer with a *")
    for o in objectives:
        if o not in met:
            rep.err(w, f"objective '{o}' can never be met (no reply sets it)")
    # Every turn reachable, and an end reachable from every turn (no dead ends or unreachable lines).
    reach, stack = set(), [sc["start"]]
    while stack:
        cur = stack.pop()
        if cur in reach or cur not in by_id:
            continue
        reach.add(cur)
        stack += [r.get("next") for r in by_id[cur].get("replies") or []]
    for tid in ids:
        if tid not in reach:
            rep.err(w, f"turn '{tid}' is unreachable")
    ends = {tid for tid, t in by_id.items() if t.get("end")}
    if not ends:
        rep.err(w, "needs at least one end turn")
    can_end = set(ends)
    changed = True
    while changed:
        changed = False
        for tid, t in by_id.items():
            if tid not in can_end and any(r.get("next") in can_end for r in t.get("replies") or []):
                can_end.add(tid)
                changed = True
    for tid in reach - can_end:
        rep.err(w, f"turn '{tid}' can never reach an end")
    # Overlay completeness for shipping languages (structure-specific checks).
    for lang in course.meta.get("explain_langs", []):
        ov = course.overlays.get(lang, {}).get(sid, {})
        lw = f"{course.id}/{lang} scenario '{sid}'"
        for key, wanted in (("characters", chars), ("objectives", set(objectives)), ("turns", set(ids)),
                            ("hints", {t["id"] for t in turns if not t.get("end")})):
            have = set((ov.get(key) or {}).keys())
            for missing in sorted(wanted - have):
                rep.err(lw, f"{key}.{missing} is not translated")
            for extra in sorted(have - wanted):
                rep.err(lw, f"{key}.{extra} does not exist in the scenario")


def scenario_out(course, sid: str, sc: dict, t) -> dict:
    """Merges source and one overlay into the shape the app reads."""
    ov_turns = t(sid, "turns", {}) or {}
    hints = t(sid, "hints", {}) or {}
    return {
        "id": sid, "category": sc["category"], "cefr": sc["cefr"], "unlock_level": sc["unlock_level"],
        "setting": sc.get("setting"), "vocab": sc.get("vocab", []), "grammar": sc.get("grammar", []),
        "title": t(sid, "title"), "description": t(sid, "description"), "context": t(sid, "context"),
        "review_note": t(sid, "review_note"),
        "characters": [{"id": c["id"], "voice": c.get("voice"), "name": (t(sid, "characters", {}) or {}).get(c["id"])}
                       for c in sc["characters"]],
        "objectives": [{"id": o, "text": (t(sid, "objectives", {}) or {}).get(o)} for o in sc["objectives"]],
        "retry": sc.get("retry") or course.meta.get("scenario_retry", []),
        "start": sc["start"], **({"story": True} if sc.get("story") else {}),
        "turns": [{
            "id": tu["id"], "by": tu["by"], "say": tu["say"], "tr": ov_turns.get(tu["id"]), "hint": hints.get(tu["id"]),
            "end": bool(tu.get("end")),
            "replies": [{"id": r["id"], "next": r["next"], "objective": r.get("objective"), "accept": r["accept"],
                         "keywords": r.get("keywords", []), **({"unless": r["unless"]} if r.get("unless") else {})} for r in tu.get("replies") or []],
        } for tu in sc["turns"]],
    }
