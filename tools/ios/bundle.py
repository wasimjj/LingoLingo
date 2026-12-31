"""Prepares what the iPhone app takes from the Android app: R.kt (the names of its texts and pictures) and ios/bundle (the files themselves).

    python tools/ios/bundle.py --code     only ios/build/generated/ios/R.kt, enough to compile
    python tools/ios/bundle.py            everything; the recordings need ffmpeg (Apple can't play .ogg: the voices become AAC, the short effects plain PCM)

Run tools/content/compile.py --release first: the lessons come from content-packs/release.
"""
from __future__ import annotations

import argparse
import json
import re
import shutil
import subprocess
import xml.etree.ElementTree as ET
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / "app/src/main/res"
OUT = ROOT / "ios/bundle"
CODE = ROOT / "ios/build/generated/ios/R.kt"
STRINGS, PLURALS, DRAWABLES, RAW = 0x10000, 0x20000, 0x30000, 0x40000


def text(e: ET.Element) -> str:
    """A resource text as Android shows it: outer spaces collapsed, backslash escapes resolved."""
    s = re.sub(r"\s+", " ", "".join(e.itertext())).strip()
    if len(s) > 1 and s[0] == s[-1] == '"':
        s = s[1:-1]
    return re.sub(r"\\(u[0-9a-fA-F]{4}|.)", lambda m: chr(int(m[1][1:], 16)) if len(m[1]) == 5 else {"n": "\n", "t": "\t"}.get(m[1], m[1]), s)


def table(folder: str) -> tuple[dict, dict]:
    root = ET.parse(RES / folder / "strings.xml").getroot()
    strings = {e.get("name"): text(e) for e in root.iter("string")}
    # Here iOS downloads the speech files, and Android's "about 60 MB" is not their size.
    strings["speak_model_body"] = re.sub(r"\([^();؛]*[;؛]\s*", "(", re.sub("Android|لأندرويد|اندروید", lambda m: "لنظام iOS" if m[0][0] == "ل" else "iOS", strings["speak_model_body"]))
    return (strings,
            {e.get("name"): {i.get("quantity"): text(i) for i in e.iter("item")} for e in root.iter("plurals")})


def drawables() -> dict[str, Path]:
    found = {}
    for folder in ("drawable", "drawable-xhdpi", "drawable-xxhdpi"):  # the sharpest last
        for f in sorted((RES / folder).iterdir()):
            if not f.name.startswith("ic_launcher"):
                found[f.stem] = f
    return dict(sorted(found.items()))


def main() -> None:
    args = argparse.ArgumentParser()
    args.add_argument("--code", action="store_true")
    args = args.parse_args()

    strings, plurals = table("values")
    pictures, sounds = drawables(), {f.stem: f for f in sorted((RES / "raw").iterdir())}
    groups = [("string", strings, STRINGS), ("plurals", plurals, PLURALS), ("drawable", pictures, DRAWABLES), ("raw", sounds, RAW)]
    code = ["// Made by tools/ios/bundle.py", "package com.multilingo.app", "", "object R {", f"    const val STRINGS = {STRINGS}", f"    const val PLURALS = {PLURALS}"]
    for kind, names, base in groups:
        code += [f"    object {kind} {{"] + [f"        const val {n} = {base + i}" for i, n in enumerate(names)] + ["    }"]
    files = [(DRAWABLES + i, f.name) for i, f in enumerate(pictures.values())] + [(RAW + i, f.stem + ".caf") for i, f in enumerate(sounds.values())]
    code += ["    /** Pictures and sounds by id: files in bundle/res. */", "    val files: Map<Int, String> = mapOf("] + [f'        {i} to "{n}",' for i, n in files] + ["    )", "}", ""]
    CODE.parent.mkdir(parents=True, exist_ok=True)
    CODE.write_text("\n".join(code), encoding="utf-8", newline="\n")
    if args.code:
        return

    if not shutil.which("ffmpeg"):
        raise SystemExit("ffmpeg is needed for the recordings")
    packs = ROOT / "content-packs/release"
    if not (packs / "index.json").exists():
        raise SystemExit("Lessons missing. Run: python tools/content/compile.py --release")
    shutil.rmtree(OUT, ignore_errors=True)
    for d in ("res", "strings", "packs"):
        (OUT / d).mkdir(parents=True)
    for folder in sorted(RES.glob("values*")):
        if (folder / "strings.xml").exists():
            s, p = table(folder.name)
            lang = folder.name.partition("-")[2] or "en"
            (OUT / "strings" / f"{lang}.json").write_text(json.dumps(
                {"strings": [s.get(n, t) for n, t in strings.items()], "plurals": [p.get(n, t) for n, t in plurals.items()]}, ensure_ascii=False), encoding="utf-8")
    for f in pictures.values():
        shutil.copy(f, OUT / "res")
    for f in packs.glob("*.json"):
        shutil.copy(f, OUT / "packs")
    for f in (ROOT / "content").glob("*/v1-map.json"):
        shutil.copy(f, OUT / "packs" / f"v1-map-{f.parent.name}.json")
    shutil.copy(ROOT / "app/src/main/assets/character-roles.json", OUT)
    settings = ROOT / "web/firebase-config.json"
    if settings.exists():
        c = json.loads(settings.read_text(encoding="utf-8"))
        (OUT / "firebase.json").write_text(json.dumps({k: c[k] for k in ("apiKey", "projectId")}), encoding="utf-8")

    voices = ROOT / "app/src/main/assets/voices"
    jobs = [(f, OUT / "res" / f"{f.stem}.caf") for f in sounds.values()]
    for f in voices.rglob("*"):
        to = OUT / "voices" / f.relative_to(voices)
        if f.is_file():
            to.parent.mkdir(parents=True, exist_ok=True)
            if f.suffix == ".ogg":
                jobs.append((f, to.with_suffix(".m4a")))
            else:
                shutil.copy(f, to)

    def convert(job: tuple[Path, Path]) -> None:
        codec = ["aac", "-b:a", "64k"] if job[1].suffix == ".m4a" else ["pcm_s16le"]
        subprocess.run(["ffmpeg", "-nostdin", "-v", "error", "-y", "-i", str(job[0]), "-c:a", *codec, str(job[1])], check=True)
    with ThreadPoolExecutor() as pool:
        list(pool.map(convert, jobs))
    print(f"{len(jobs)} sounds, {len(pictures)} pictures, {len(strings)} texts, {len(list((OUT / 'packs').iterdir()))} lesson files")


if __name__ == "__main__":
    main()
