"""Content quality report: repetition, variety, vocabulary recycling and difficulty of a compiled course pack.

    python tools/content/repetition.py content-packs/release/fr-en-s01.json [--md report.md]

It only reads and reports. Repetition is often intended (listening, speaking, review), so nothing here is an error by itself:
the numbers show where a learner meets the same sentence far more often than needed.
"""
import argparse
import json
import re
import sys
from collections import Counter, defaultdict
from itertools import combinations

# Questions the app builds per sentence of a lesson (ExerciseGenerator): two in lessons that teach (learn, practice, speaking),
# one in lessons that go over the unit again (listening, review, checkpoint).
PER_LESSON = 2
PER_REVISIT = 1
# More meetings than this with one exact sentence in one unit is flagged (first-try answers; mistakes add more).
UNIT_LIMIT = 6
REVIEW_KINDS = {"listening", "checkpoint", "review"}


ARTICLES = {"le", "la", "l", "les", "un", "une", "des", "du", "de", "d"}


def tokens(s):
    return re.findall(r"[\w'’-]+", s.lower().replace("’", "'"))


def words(s):
    """Plain words, elisions split off: "l'adresse" is "l", "adresse"."""
    return re.findall(r"\w+", s.lower())


def one_word_apart(a, b):
    """Same length and exactly one word different: 'Je voudrais un café' / 'Je voudrais un thé'."""
    return len(a) == len(b) and len(a) >= 3 and sum(x != y for x, y in zip(a, b)) == 1


def analyse(pack):
    S, V = pack["sentences"], pack["vocab"]
    toks = {sid: tokens(s["text"]) for sid, s in S.items()}
    units, lesson_rows, seen_vocab_words = [], [], set()
    sentence_units = defaultdict(set)
    vocab_units = defaultdict(set)
    for lv in pack["levels"]:
        for u in lv["units"]:
            meet = Counter()
            lessons = u["lessons"]
            for i, les in enumerate(lessons):
                for sid in les["sentences"]:
                    meet[sid] += PER_REVISIT if les["kind"] in REVIEW_KINDS else PER_LESSON
                    sentence_units[sid].add(u["id"])
                for vid in les["vocab"]:
                    vocab_units[vid].add(u["id"])
                prev = lessons[i - 1] if i else None
                shared = sorted(set(les["sentences"]) & set(prev["sentences"])) if prev and les["kind"] not in REVIEW_KINDS else []
                lesson_rows.append({"level": lv["ordinal"], "unit": u["id"], "lesson": les["id"], "kind": les["kind"],
                                    "sentences": len(les["sentences"]),
                                    "shared_with_previous": shared})
            new = set(u.get("new_sentences", []))
            openers = Counter(" ".join(toks[s][:2]) for s in new if len(toks[s]) >= 3)
            top = openers.most_common(1)[0] if openers else ("", 0)
            units.append({"level": lv["ordinal"], "unit": u["id"], "title": u.get("title"), "new_sentences": len(new),
                          "meetings": dict(meet), "max": max(meet.values(), default=0),
                          "over": {s: n for s, n in meet.items() if n > UNIT_LIMIT},
                          "per_sentence": round(sum(meet.values()) / len(meet), 1) if meet else 0,
                          "top_opener": top, "same_opener_share": round(top[1] / len(new), 2) if new else 0})
            for vid in u.get("new_vocab", []):
                seen_vocab_words.update(tokens(V[vid]["text"]))

    # Near duplicates: one word apart, anywhere in the course.
    near = [(a, b) for a, b in combinations(sorted(S), 2) if one_word_apart(toks[a], toks[b])]
    exact = defaultdict(list)
    for sid, s in S.items():
        exact[" ".join(toks[sid])].append(sid)
    exact = [ids for ids in exact.values() if len(ids) > 1]

    # Recycling: how many sentences use each word, and in how many units it comes back.
    text_of = {vid: core(v["text"]) for vid, v in V.items()}
    plain = {sid: words(s["text"]) for sid, s in S.items()}
    in_sentences = {vid: [sid for sid, t in plain.items() if t_in(text_of[vid], t)] for vid in V}
    used = {sid for les in (l for lv in pack["levels"] for u in lv["units"] for l in u["lessons"]) for sid in les["sentences"]}
    recycling = [{"vocab": vid, "text": V[vid]["text"], "sentences": len(in_sentences[vid]),
                  "units_with_sentence": len({u for sid in in_sentences[vid] if sid in used for u in sentence_units[sid]})}
                 for vid in V]

    # Difficulty: length per level, and the longest sentences of each level against that level's median.
    level_of = {}
    for lv in pack["levels"]:
        for u in lv["units"]:
            for sid in u.get("new_sentences", []):
                level_of.setdefault(sid, lv["ordinal"])
    by_level = defaultdict(list)
    for sid, n in level_of.items():
        by_level[n].append(len(toks[sid]))
    median = {n: sorted(v)[len(v) // 2] for n, v in by_level.items()}
    long_ = sorted(((sid, n, len(toks[sid])) for sid, n in level_of.items() if len(toks[sid]) > 2 * median[n] and len(toks[sid]) > 6),
                   key=lambda x: -x[2])
    return {"units": units, "lessons": lesson_rows, "near": near, "exact": exact, "recycling": recycling,
            "median_length": median, "long": long_, "texts": {sid: s["text"] for sid, s in S.items()}}


def core(text):
    """A vocabulary item without its leading article: "la viande" -> ["viande"]."""
    w = words(text)
    return w[1:] if len(w) > 1 and w[0] in ARTICLES else w


def same_word(a, b):
    """Equal, or b is a plain plural or feminine of a (bleu/bleus, petit/petite, fatigué/fatiguée)."""
    return a == b or b in (a + "s", a + "e", a + "es", a + "x")


def t_in(word, sentence):
    """The vocabulary item's words appear in order, together, in the sentence (any article, plural or feminine)."""
    n = len(word)
    return n > 0 and any(all(same_word(x, y) for x, y in zip(word, sentence[i:i + n])) for i in range(len(sentence) - n + 1))


def apply_drafts(pack, drafts):
    """A copy of [pack] with draft sentences placed, revisiting lessons rebuilt as compile.py does, and the words of each draft
    the learner has not met by then (names aside). The pack itself is not changed."""
    pack = json.loads(json.dumps(pack))
    S = pack["sentences"]
    unknown = {}
    for d in drafts:
        S[d["id"]] = {"text": d["text"], "tr": d["tr"], "tr_alt": d.get("tr_alt", []), "alt": [], "note": None}
    known = set()
    for lv in pack["levels"]:
        for u in lv["units"]:
            seen = []
            for les in u["lessons"]:
                if les["kind"] in REVIEW_KINDS:
                    les["sentences"] = list(dict.fromkeys(seen))
                    continue
                for d in (d for d in drafts if d["lesson"] == les["id"]):
                    if d.get("replaces") in les["sentences"]:
                        les["sentences"][les["sentences"].index(d["replaces"])] = d["id"]
                    else:
                        les["sentences"].append(d["id"])
                for vid in les["vocab"]:
                    known.update(words(pack["vocab"][vid]["text"]))
                for sid in les["sentences"]:
                    if any(d["id"] == sid for d in drafts):
                        raws = re.findall(r"\w+", S[sid]["text"])  # a capital inside the sentence is a name
                        new = [w for i, (w, raw) in enumerate(zip(words(S[sid]["text"]), raws))
                               if not (i and raw[0].isupper()) and not any(same_word(k, w) for k in known)]
                        if new:
                            unknown[sid] = new
                for sid in les["sentences"]:
                    known.update(words(S[sid]["text"]))
                seen += les["sentences"]
            u["new_sentences"] = list(dict.fromkeys(u.get("new_sentences", []) + [d["id"] for d in drafts if d["lesson"].startswith(u["id"] + ".")]))
    return pack, unknown


def markdown(r):
    T = r["texts"]
    out = ["# Content repetition report", "",
           f"A sentence becomes {PER_LESSON} questions in a lesson that teaches and {PER_REVISIT} in a listening, review or checkpoint lesson, "
           f"which go over every sentence the unit taught before them. First-try run: wrong answers come back up to 2 more times.", "",
           "## Units by most meetings with one sentence", "", "| Unit | Title | Different sentences | Sentence questions per sentence | Most meetings | Sentences over %d |" % UNIT_LIMIT,
           "|---|---|---|---|---|---|"]
    for u in sorted(r["units"], key=lambda u: (-u["max"], -len(u["over"])))[:15]:
        out.append(f"| {u['unit']} | {u['title']} | {len(u['meetings'])} | {u['per_sentence']} | {u['max']} | {len(u['over'])} |")
    worst = max(r["units"], key=lambda u: u["max"])
    out += ["", f"Example, {worst['unit']}: " + "; ".join(f"“{T[s]}” ×{n}" for s, n in sorted(worst["meetings"].items(), key=lambda x: -x[1])[:5]), ""]
    shared = [l for l in r["lessons"] if l["shared_with_previous"]]
    out += ["## Neighbouring lessons sharing sentences (not counting listening/checkpoint)", ""]
    out += [f"- {l['lesson']} ({l['kind']}): " + ", ".join(f"“{T[s]}”" for s in l["shared_with_previous"]) for l in shared] or ["- none"]
    out += ["", "## Exact duplicates (different ids, same words)", ""]
    out += [f"- " + " = ".join(f"{i} “{T[i]}”" for i in ids) for ids in r["exact"]] or ["- none"]
    out += ["", f"## Near duplicates: one word apart ({len(r['near'])})", "",
            "Often good (a pattern with a new word). Listed so a reviewer can check each pair is a deliberate variation.", ""]
    out += [f"- “{T[a]}” / “{T[b]}”" for a, b in r["near"]] or ["- none"]
    out += ["", "## Same sentence opening in a unit's new sentences (half or more)", ""]
    out += [f"- {u['unit']}: “{u['top_opener'][0]} …” in {u['top_opener'][1]} of {u['new_sentences']}"
            for u in r["units"] if u["same_opener_share"] >= .5 and u["new_sentences"] >= 4] or ["- none"]
    rec = r["recycling"]
    never = [x for x in rec if x["sentences"] == 0]
    once = [x for x in rec if x["units_with_sentence"] == 1]
    out += ["", "## Vocabulary recycling", "",
            f"- {len(rec)} words and phrases. {len(never)} never appear inside any sentence; {len(once)} appear in sentences of one unit only.",
            "", "Never in a sentence: " + (", ".join(x["text"] for x in never[:60]) or "none"), ""]
    out += ["## Difficulty", "", "Median sentence length (words) by level: " + ", ".join(f"L{n}: {m}" for n, m in sorted(r["median_length"].items())), ""]
    out += [f"- L{n} “{T[s]}” ({k} words)" for s, n, k in r["long"]] or ["- nothing over twice its level's median"]
    return "\n".join(out) + "\n"


if __name__ == "__main__":
    a = argparse.ArgumentParser()
    a.add_argument("pack")
    a.add_argument("--md")
    a.add_argument("--drafts", help="a drafts YAML file: report the course as it would be with them")
    args = a.parse_args()
    pack = json.load(open(args.pack, encoding="utf-8"))
    extra = ""
    if args.drafts:
        import yaml
        drafts = [d for d in yaml.safe_load(open(args.drafts, encoding="utf-8")) if d.get("review") != "rejected"]
        before = analyse(pack)
        pack, unknown = apply_drafts(pack, drafts)
        after = analyse(pack)
        rows = [f"| {a['unit']} | {b['max']} → {a['max']} | {b['per_sentence']} → {a['per_sentence']} | {len(b['meetings'])} → {len(a['meetings'])} |"
                for b, a in zip(before["units"], after["units"]) if b != a]
        news = "; ".join(f"{k}: {', '.join(v)}" for k, v in unknown.items()) or "none"
        extra = "\n".join(["## With the drafts", "", "| Unit | Most meetings | Questions per sentence | Different sentences |", "|---|---|---|---|",
                           *rows, "", f"Words a draft uses before the course teaches them: {news}", "", ""])
        rep = after
    else:
        rep = analyse(pack)
    md = extra + markdown(rep)
    if args.md:
        open(args.md, "w", encoding="utf-8").write(md)
    sys.stdout.reconfigure(encoding="utf-8")
    print(md)
