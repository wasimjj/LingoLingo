"""Divides the recordings for the Play Store app, so the first download is small. Run by the release build (app/build.gradle.kts).

    python tools/voice/split.py <release packs> <app assets out> <asset pack assets out>

In the app: the recordings of the first level. In the asset pack, which Google Play fetches by itself after the install: the rest of what the
release packs can say. Recordings of levels that are not released stay out. Until the pack is there, the phone's voice says those lines.
"""
import json
import shutil
import sys
from pathlib import Path

ASSETS = Path(__file__).resolve().parents[2] / "app" / "src" / "main" / "assets"
FIRST_LEVELS = 1  # each further level adds about 0.5 MB to the first download


def texts(node, entries, seen, out):
    """Every string under [node], following ids to their entries. Examples and related words belong to other lessons."""
    if isinstance(node, str):
        out.add(node)
        if node in entries and node not in seen:
            seen.add(node)
            texts({k: v for k, v in entries[node].items() if k not in ("examples", "related")}, entries, seen, out)
    elif isinstance(node, dict):
        for v in node.values():
            texts(v, entries, seen, out)
    elif isinstance(node, list):
        for v in node:
            texts(v, entries, seen, out)
    return out


def sayable(strings):
    """The texts themselves and their tiles (AnswerChecker.tokenize), in lower case. Too many is harmless, too few is not."""
    return {s.lower() for s in strings} | {w.strip(".,!?¿¡;:\"“”«»()…").lower() for s in strings for w in s.split()}


def split(voices, packs, first_levels=FIRST_LEVELS):
    """(files for the app, files for the asset pack, the manifest without unreleased recordings)"""
    entries = {}
    for p in packs:
        for k in ("vocab", "sentences", "scenarios", "episodes", "words"):
            entries.update(p.get(k, {}))
    levels = sorted((lv for p in packs for lv in p["levels"]), key=lambda lv: lv["ordinal"])
    first = sayable(texts(levels[:first_levels], entries, set(), set()))
    every = sayable(texts(packs, {}, set(), set()) | {voices["demo"]})
    clips = {c: {t: f for t, f in m.items() if t.lower() in every} for c, m in voices["clips"].items()}
    app = {f for m in clips.values() for t, f in m.items() if t.lower() in first}
    rest = {f for m in clips.values() for f in m.values()} - app
    narrators = {c: [t for t in ts if t.lower() in every] for c, ts in voices["narrators"].items()}
    return app, rest, {**voices, "clips": clips, "narrators": narrators}


def main(packs_dir, app_out, pack_out):
    for out in (app_out, pack_out):
        shutil.rmtree(out, ignore_errors=True)
    shutil.copytree(ASSETS, app_out, ignore=lambda d, names: names if Path(d).parent == ASSETS / "voices" else [])
    for manifest in (ASSETS / "voices").glob("??.json"):
        lang = manifest.stem
        packs = [json.loads(f.read_text(encoding="utf-8")) for f in sorted(packs_dir.glob(f"{lang}-en-s*.json"))]
        if not packs:
            sys.exit(f"No {lang} release packs in {packs_dir}")
        app, rest, small = split(json.loads(manifest.read_text(encoding="utf-8")), packs)
        (app_out / "voices" / manifest.name).write_text(json.dumps(small, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
        for files, out in ((app, app_out), (rest, pack_out)):
            to = out / "voices" / lang
            to.mkdir(parents=True, exist_ok=True)
            for f in files:
                shutil.copyfile(ASSETS / "voices" / lang / f"{f}.ogg", to / f"{f}.ogg")
        size = lambda files: sum((ASSETS / "voices" / lang / f"{f}.ogg").stat().st_size for f in files) / 1e6
        print(f"voices {lang}: {len(app)} in the app ({size(app):.1f} MB), {len(rest)} in the asset pack ({size(rest):.1f} MB)")


if __name__ == "__main__":
    main(*map(Path, sys.argv[1:4]))
