"""Writes a French level's content files from one compact draft spec (content/fr/drafts/levels/lNN.yaml).

    python tools/content/levelgen.py 21 [22 ...]

Spec (all French texts as the learner sees them):
    level, cefr, stage, title, description, goals: [3 texts]
    units: 4 x {title, description, tip, goals: [2], grammar: {id, title, summary, body},
                lessons: 2 x {title, vocab: [[text, pos, ipa, "syl-la-bles", emoji, [gloss], RESPELLING, {g, pl, fem, fem_ipa, note, stress}]],
                              sentences: [[fr, en, [en alts], [fr alts], {from, how}?]]},
                third: title of the unit's third lesson}
    glossary: [[text, ipa, of, [gloss], note?]]   small words and forms used in sentences, not taught as vocab

Each unit gets the course pattern of Levels 9–20: learn, learn, then listening / speaking / review / speaking, then a checkpoint.
Everything written is draft_ai. Generated blocks in pron/en.yaml are replaced on every run.
"""
import re, sys, unicodedata
from pathlib import Path

import yaml

FR = Path(__file__).resolve().parents[2] / "content" / "fr"
THIRD = ["listening", "speaking", "review", "speaking"]


def slug(text: str) -> str:
    s = unicodedata.normalize("NFKD", text.lower().replace("œ", "oe").replace("æ", "ae"))
    s = "".join(c for c in s if not unicodedata.combining(c))
    return re.sub(r"[^a-z0-9]+", "-", s).strip("-")[:90].rstrip("-")


def q(s: str) -> str:
    return '"' + str(s).replace("\\", "\\\\").replace('"', '\\"') + '"'


def flow(d: dict) -> str:
    def v(x):
        if isinstance(x, list):
            return "[" + ", ".join(v(i) for i in x) + "]"
        if isinstance(x, int):
            return str(x)
        return q(x)
    return "{" + ", ".join(f"{k}: {v(x)}" for k, x in d.items() if x is not None and x != []) + "}"


def tokens(text: str) -> list[str]:
    return [t.lower().replace("’", "'") for t in re.findall(r"[\w]+(?:['’\-][\w]+)*['’]?", text)]


def contains(sentence: str, form: str) -> bool:
    s, f = tokens(sentence), tokens(form)
    return bool(f) and any(s[i:i + len(f)] == f for i in range(len(s) - len(f) + 1))


def existing_ids(n: int) -> dict[str, str]:
    """Every vocab / sentence / word / grammar id outside level [n]'s own files, to catch clashes with other content."""
    out = {}
    for d in ("vocab", "sentences", "words", "grammar"):
        for f in (FR / d).glob("*.yaml"):
            if f.stem in (f"l{n}", f"b1-l{n}", f"b2-l{n}", f"c1-l{n}"):
                continue
            for e in yaml.safe_load(f.read_text(encoding="utf-8")) or []:
                out[e["id"]] = f.name
    return out


def build(n: int) -> None:
    known = existing_ids(n)
    spec = yaml.safe_load((FR / "drafts" / "levels" / f"l{n}.yaml").read_text(encoding="utf-8"))
    lid = f"fr.l{n:02d}"
    band = spec["cefr"][:2].lower()
    errs = []
    vocab, sents, gram, ov, pron, words, wov = [], [], [], [], [], [], []
    all_sents: list[tuple[str, str]] = []  # (id, text), level order
    seen: dict[str, str] = {}

    def new_id(iid, where):
        if iid in known:
            errs.append(f"{where}: id {iid} already used in {known[iid]}")
        if iid in seen:
            errs.append(f"{where}: id {iid} used twice in this level")
        seen[iid] = where
        return iid

    for u in spec["units"]:
        for les in u["lessons"]:
            for s in les["sentences"]:
                sid = new_id("fr.s." + slug(s[0]), s[0])
                all_sents.append((sid, s[0]))
                fr_alt = s[3] if len(s) > 3 else []
                # optional "Say it another way": {from: the same idea in another form, how: passive | reported | formal}
                sents.append(f"- {flow({'id': sid, 'text': s[0], 'alt': fr_alt} | (s[4] if len(s) > 4 else {}))}")
                ov.append(f"{sid}: {flow({'tr': s[1], 'alt': s[2] if len(s) > 2 else []})}")

    lv = [f"id: {lid}", f"ordinal: {n}", f"stage: {spec['stage']}", f"cefr: {spec['cefr']}", "units:"]
    ov_head = [f"{lid}:", f"  title: {q(spec['title'])}", f"  description: {q(spec['description'])}", "  goals:"]
    ov_head += [f"    - {{id: g{i}, review: draft_ai, text: {q(g)}}}" for i, g in enumerate(spec["goals"], 1)]
    for j, u in enumerate(spec["units"], 1):
        uid = f"{lid}.u{j}"
        g = u["grammar"]
        unit_sents = [s[0] for les in u["lessons"] for s in les["sentences"]]
        ex = [sid for sid, t in all_sents if t in unit_sents][:3]
        gram.append(f"- {flow({'id': g['id'], 'cefr': spec['cefr'], 'examples': ex})}")
        new_id(g["id"], g["id"])
        ov.append(f"{g['id']}:\n  title: {q(g['title'])}\n  summary: {q(g['summary'])}\n  body: |\n" +
                  "".join(f"    {line}\n" if line.strip() else "\n" for line in g["body"].rstrip().split("\n")).rstrip("\n"))
        lv += [f"  - id: {uid}", f"    grammar: [{g['id']}]", "    lessons:"]
        ov_head += [f"{uid}:", f"  title: {q(u['title'])}", f"  description: {q(u['description'])}", f"  tip: {q(u['tip'])}", "  goals:"]
        ov_head += [f"    - {{id: g{i}, review: draft_ai, text: {q(t)}}}" for i, t in enumerate(u["goals"], 1)]
        for k, les in enumerate(u["lessons"], 1):
            vids = []
            for v in les["vocab"]:
                text, pos, ipa, syl, emoji, gloss, resp = v[:7]
                x = v[7] if len(v) > 7 else {}
                vid = new_id("fr.v." + slug(text), text)
                vids.append(vid)
                parts = syl.split("-")
                stress = x.get("stress", len(parts) - 1)
                forms = [text] + [f for f in (x.get("pl"), x.get("fem"), x.get("ex")) if f]  # ex: a form to find its example by
                if pos == "noun":
                    forms += [re.sub(r"^(le |la |les |l')", "", f) for f in forms]
                last = text.split()[-1].split("'")[-1]
                stem = last[:-2] if pos == "verb" and len(last) > 4 else None  # crier: a crié, criait; se disputer: disputés
                exs = [sid for sid, t in all_sents if any(contains(t, f) for f in forms) or stem and any(w.split("'")[-1].startswith(stem) for w in tokens(t))]
                if not exs:
                    errs.append(f"vocab '{text}': no sentence of the level uses it")
                entry = {"id": vid, "text": text, "pos": pos, "gender": x.get("g"), "plural": x.get("pl"), "ipa": ipa,
                         "syllables": parts, "stress": stress, "emoji": emoji or None, "feminine": x.get("fem"),
                         "feminine_ipa": x.get("fem_ipa"), "register": x.get("reg"), "examples": exs[:1]}
                vocab.append(f"- {flow(entry)}")
                ov.append(f"{vid}: {flow({'gloss': gloss, 'note': x.get('note')})}")
                pron.append(f"  {vid}: {{respelling: {resp}}}")
            sids = ["fr.s." + slug(s[0]) for s in les["sentences"]]
            lv.append(f"      - {{id: {uid}.k{k}, kind: learn, vocab: [{', '.join(vids)}],\n         sentences: [{', '.join(sids)}]}}")
            ov_head.append(f"{uid}.k{k}: {{title: {q(les['title'])}}}")
        kind = THIRD[j - 1]
        if kind == "speaking":
            pool = [s for s in (spec["units"][j - 2]["lessons"] + u["lessons"]) for s in s["sentences"]]
            pick = sorted(pool, key=lambda s: -len(s[0]))[:4]
            lv.append(f"      - {{id: {uid}.k3, kind: speaking, sentences: [{', '.join('fr.s.' + slug(s[0]) for s in pick)}]}}")
        else:
            lv.append(f"      - {{id: {uid}.k3, kind: {kind}}}")
        lv.append(f"      - {{id: {uid}.k4, kind: checkpoint}}")
        ov_head += [f"{uid}.k3: {{title: {q(u['third'])}}}", f"{uid}.k4: {{title: \"Checkpoint\"}}"]
    lv += ["scenarios: []", "test: {pass_mark: 80}"]

    for w in spec.get("glossary") or []:
        text, ipa, of, gloss = w[:4]
        wid = "fr.w." + slug(text)
        if wid in known or wid in seen:  # commencé vs commence
            wid = next(f"{wid}-{i}" for i in range(2, 9) if f"{wid}-{i}" not in known and f"{wid}-{i}" not in seen)
        new_id(wid, text)
        words.append(f"- {flow({'id': wid, 'text': text, 'ipa': ipa, 'of': of or None, 'review': 'draft_ai'})}")
        wov.append(f"{wid}: {flow({'gloss': gloss, 'note': w[4] if len(w) > 4 else None})}")

    for path in [v for u in spec["units"] for les in u["lessons"] for v in les["vocab"]] + (spec.get("glossary") or []):
        gl = path[5] if len(path) > 6 else path[3]
        if not all(isinstance(x, str) for x in gl) or not isinstance(path[1 if len(path) <= 6 else 2], str):
            errs.append(f"'{path[0]}': a gloss is not text (quote yes / no / on / off): {gl}")
    if errs:
        sys.exit(f"Level {n}:\n  " + "\n  ".join(errs))
    head = f"# Level {n}: {spec['title']}. French only. Drafted by AI: not yet reviewed.\n"
    (FR / "levels" / f"level-{n:02d}.yaml").write_text("\n".join(lv) + "\n", encoding="utf-8")
    (FR / "vocab" / f"l{n}.yaml").write_text(head + "\n".join(vocab) + "\n", encoding="utf-8")
    (FR / "sentences" / f"l{n}.yaml").write_text(head + "\n".join(sents) + "\n", encoding="utf-8")
    (FR / "grammar" / f"{band}-l{n}.yaml").write_text(head + "\n".join(gram) + "\n", encoding="utf-8")
    (FR / "words" / f"l{n}.yaml").write_text(head + "\n".join(words) + "\n", encoding="utf-8")
    en = FR / "i18n" / "en"
    (en / f"l{n}.yaml").write_text(f"# English overlay for level {n}. Drafted by AI: not yet reviewed.\n" + "\n".join(ov_head) + "\n\n" +
                                   "\n".join(ov) + "\n", encoding="utf-8")
    (en / f"words-l{n}.yaml").write_text(f"# English meanings for Level {n}'s small words. Drafted by AI: not yet reviewed.\n" +
                                         "\n".join(wov) + "\n", encoding="utf-8")
    p = FR / "pron" / "en.yaml"
    src = p.read_text(encoding="utf-8")
    src = re.sub(rf"  # gen l{n}\n.*?  # end l{n}\n", "", src, flags=re.S)
    i = src.index("\nsounds:")
    src = src[:i].rstrip("\n") + f"\n  # gen l{n}\n" + "\n".join(pron) + f"\n  # end l{n}\n" + src[i:]
    p.write_text(src, encoding="utf-8")
    print(f"Level {n}: {len(vocab)} words, {len(sents)} sentences, {len(words)} glossary forms")


if __name__ == "__main__":
    for a in sys.argv[1:]:
        build(int(a))
