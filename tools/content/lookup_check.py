"""Fast copy of the app's WordLookupTest: every French word of every sentence, conversation, newsroom line and answer tile must
have a meaning (taught vocab or the small-words glossary). Reads the compiled packs, so run compile.py first.

    python tools/content/lookup_check.py            # prints missing words and tiles, exit 1 if any
"""
import json, re, sys
from pathlib import Path

BUILD = Path(__file__).resolve().parents[2] / "content-packs" / "build"
# Same list as WordLookupTest.names.
NAMES = {"Ali", "Claire", "David", "Diallo", "Durand", "France", "Hugo", "Inès", "Info", "James", "Kami", "Karim", "Léa", "Lyon", "Marseille",
         "Martin", "Paris", "Paul", "Sam", "Sarah", "Tina", "h"}
TOKEN = re.compile(r"[\w]+(?:['’\-][\w]+)*['’]?")
PIECE = re.compile(r"[\w]+['’]?")
WORD = re.compile(r"[\w]+['’]?")
ARTICLES = re.compile(r"^(?:le |la |les |un |une |des |l'|a |an |the )")


def key(s: str) -> str:
    return s.lower().replace("’", "'").rstrip(".")


def load():
    packs = [json.loads(p.read_text(encoding="utf-8")) for p in sorted(BUILD.glob("fr-en-s[0-9]*.json"))]
    forms: set[str] = set()

    def add(form, pos):
        forms.add(key(form))
        if pos == "noun" and (m := ARTICLES.match(key(form))):
            forms.add(key(form)[m.end():])

    for p in packs:
        for v in p["vocab"].values():
            add(v["text"], v.get("pos"))
            for f in ("plural", "feminine"):
                if v.get(f):
                    add(v[f], v.get("pos"))
        for w in p["words"].values():
            forms.add(key(w["text"]))
    return packs, forms


def spans(text, forms, longest):
    toks = list(TOKEN.finditer(text))
    out, i = [], 0
    while i < len(toks):
        n = next((n for n in range(min(longest, len(toks) - i), 0, -1) if " ".join(key(t.group()) for t in toks[i:i + n]) in forms), None)
        if n:
            out.append((toks[i].start(), toks[i + n - 1].end())); i += n
        else:
            out += [(toks[i].start() + p.start(), toks[i].start() + p.end()) for p in PIECE.finditer(toks[i].group()) if key(p.group()) in forms]
            i += 1
    return out


def main():
    packs, forms = load()
    longest = max(f.count(" ") + 1 for f in forms)
    texts = []
    for p in packs:
        texts += [t for s in p["sentences"].values() for t in [s["text"]] + s.get("alt", []) + ([s["from"]] if "from" in s else [])]
        for sc in p["scenarios"].values():
            texts += [t["say"] for t in (sc["turns"].values() if isinstance(sc["turns"], dict) else sc["turns"])] + sc.get("retry", [])
        for ep in p["episodes"].values():
            texts += [ep["headline"]] + [l["say"] for l in ep["lines"]] + [l["say"] for l in ep["outro"].values()] + \
                     [c["say"] for c in ep.get("challenge", []) if c.get("say")]
    missing = {}
    for t in texts:
        cov = spans(t, forms, longest)
        for m in WORD.finditer(t):
            if not any(a <= m.start() < b for a, b in cov) and m.group() not in NAMES and not m.group()[0].isdigit():
                missing.setdefault(m.group(), t)
    tiles = {w.strip(".,!?¿¡;:\"“”«»()…") for p in packs for s in p["sentences"].values() for w in s["text"].split()} - {""}
    bad_tiles = sorted(t for t in tiles if t not in NAMES and spans(t, forms, longest) != [(0, len(t))])
    for w, t in sorted(missing.items()):
        print(f"word  {w:20} in: {t}")
    for t in bad_tiles:
        print(f"tile  {t}")
    print(f"{len(missing)} words, {len(bad_tiles)} tiles without a meaning")
    return 1 if missing or bad_tiles else 0


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    sys.exit(main())
