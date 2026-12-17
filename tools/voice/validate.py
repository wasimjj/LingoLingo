"""Checks the packaged lesson clips of some levels, after `record.py pack`. Changes nothing.

    .tools/voice/.venv/Scripts/python tools/voice/validate.py fr fr.l06 fr.l07

For every word, sentence and tile those levels introduce: a take passed the automatic checks, its clip is in the app's assets and
manifest, the file decodes, has voice in it, is not cut off and has a plausible length, recognition heard the right words, the
closest approved voice is the narrator's, and no two texts share the same audio. Prints counts per kind and every problem.
None of this is a native listener's check: the clips stay AI drafts.
"""
import hashlib
import json
import sys
from collections import Counter
from pathlib import Path

LANG, LEVELS = sys.argv[1], tuple(sys.argv[2:])
sys.argv = ["record.py", "validate", LANG]  # record.py reads the language from argv
sys.path.insert(0, str(Path(__file__).parent))
import numpy as np  # noqa: E402
import record  # noqa: E402
import soundfile as sf  # noqa: E402

full = record.content()


def refs(levels):
    return {i for lv in levels for u in lv["units"] for k in u["lessons"] for i in k["vocab"] + k["sentences"]}


# The course without these levels and the words and sentences only they use: what it says then is not new.
mine = [lv for lv in full["levels"] if lv["id"].startswith(LEVELS)]
others = [lv for lv in full["levels"] if not lv["id"].startswith(LEVELS)]
only = refs(mine) - refs(others)
record.content = lambda: {**full, "levels": others, "vocab": {k: v for k, v in full["vocab"].items() if k not in only},
                          "sentences": {k: v for k, v in full["sentences"].items() if k not in only}}
old = record.narration()
record.content = lambda: full
new = {t: ck for t, ck in record.narration().items() if t not in old}

log = json.loads(record.LOG.read_text(encoding="utf-8"))
manifest = json.loads((record.ASSETS / f"{LANG}.json").read_text(encoding="utf-8"))
digests = Counter(hashlib.md5(f.read_bytes()).hexdigest() for f in (record.ASSETS / LANG).glob("*.ogg"))
ok, bad, problems = Counter(), Counter(), []

for text, (c, kind) in sorted(new.items(), key=lambda x: (x[1][1], x[0])):
    why = []
    e = log.get(record.name(c, text))
    if e is None:
        why.append("never recorded")
    elif e["rejected"] and not (e["rejected"] == ["sounds"] and e.get("per") == 0):
        why.append("failed automatic checks: " + ",".join(e["rejected"]) + f" (heard {e.get('heard')!r})")
    f = record.ASSETS / LANG / f"{record.name(c, text)}.ogg"
    if not why:
        if manifest["clips"].get(c, {}).get(text) != record.name(c, text):
            why.append("not in the manifest")
        if not f.exists():
            why.append("clip file missing")
        else:
            y, sr = sf.read(f, dtype="float32")
            y = y if y.ndim == 1 else y.mean(axis=1)
            dur, peak = len(y) / sr, float(np.abs(y).max()) if len(y) else 0.0
            tail = float(np.abs(y[-int(.04 * sr):]).max()) if len(y) else 0.0
            if peak < .02:
                why.append("silent")
            if not .25 <= dur <= (4 if kind in ("word", "tile") else 9):
                why.append(f"odd length {dur:.2f}s")
            if peak and tail > .5 * peak:
                why.append("cut off at the end")
            if digests[hashlib.md5(f.read_bytes()).hexdigest()] > 1:
                why.append("same audio as another text")
        if e.get("closest") != c:
            why.append(f"sounds closest to {e.get('closest')}, not {c}")
    (bad if why else ok)[kind] += 1
    if why:
        problems.append(f"{kind:8} {c:6} {text!r}: " + "; ".join(why))

print(f"{LANG} {' '.join(LEVELS)}: {len(new)} new texts")
for k in ("sentence", "word", "tile"):
    print(f"  {k + 's':9} passed {ok[k]:4}   not packaged {bad[k]:4}")
print("Clips that are not packaged fall back to the phone's own voice in the app.")
for p in problems:
    print("  " + p)
