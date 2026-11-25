"""Cross-checks authored IPA against espeak-ng (a free, offline speech engine used only as a dev tool).

    server/.venv/Scripts/python tools/content/check_ipa.py fr [--all]

Both transcriptions are normalized (stress marks, syllable dots, length marks and spaces removed)
before comparing. A mismatch is not automatically an error: espeak-ng has its own conventions and
mistakes. Every mismatch must be looked at by a person, who either fixes the content or adds the id to
`ipa_reviewed` in content/<course>/ipa-notes.yaml with a reason.
"""
from __future__ import annotations

import shutil
import subprocess
import sys
import unicodedata
from pathlib import Path

import yaml

REPO = Path(__file__).resolve().parents[2]
CANDIDATES = [shutil.which("espeak-ng"), r"C:\Program Files\eSpeak NG\espeak-ng.exe"]
# Known convention differences between espeak-ng's French output and broad IPA.
EQUIV = str.maketrans({"ɡ": "g", "ɜ": "ɛ", "ɐ": "a", "r": "ʁ", "ɑ": "a", "ɥ": "y"})  # espeak-ng writes the glide ɥ as y


def espeak() -> str | None:
    return next((c for c in CANDIDATES if c and Path(c).exists()), None)


def normalize(ipa: str) -> str:
    s = unicodedata.normalize("NFD", ipa)
    for ch in "ˈˌː.‿ -_'":
        s = s.replace(ch, "")
    return unicodedata.normalize("NFC", s).translate(EQUIV)


def espeak_ipa(exe: str, voice: str, text: str) -> str:
    out = subprocess.run([exe, "-q", "-v", voice, "--ipa", text], capture_output=True, timeout=20)
    return out.stdout.decode("utf-8", errors="replace").strip()


def main(argv=None) -> int:
    args = argv if argv is not None else sys.argv[1:]
    course = args[0] if args else "fr"
    show_all = "--all" in args
    exe = espeak()
    if exe is None:
        print("espeak-ng not found. Install it (free): winget install eSpeak-NG.eSpeak-NG")
        return 2
    cdir = REPO / "content" / course
    voice = yaml.safe_load((cdir / "course.yaml").read_text(encoding="utf-8"))["target"]
    notes_path = cdir / "ipa-notes.yaml"
    reviewed = (yaml.safe_load(notes_path.read_text(encoding="utf-8")) or {}).get("ipa_reviewed", {}) if notes_path.exists() else {}
    mismatches = checked = 0
    for f in sorted((cdir / "vocab").glob("*.yaml")):
        for v in yaml.safe_load(f.read_text(encoding="utf-8")) or []:
            forms = [(v["id"], v["text"], v.get("ipa"))]
            if v.get("feminine") and v.get("feminine_ipa"):
                forms.append((v["id"] + "#f", v["feminine"], v["feminine_ipa"]))
            for key, text, ipa in forms:
                if not ipa:
                    continue
                checked += 1
                ref = espeak_ipa(exe, voice, text)
                same = normalize(ref) == normalize(ipa)
                if not same and key not in reviewed:
                    mismatches += 1
                if show_all or (not same and key not in reviewed):
                    tag = "ok " if same else ("rev" if key in reviewed else "DIFF")
                    print(f"{tag} {key:<32} authored {ipa:<22} espeak {ref}")
    print(f"{checked} checked, {mismatches} unreviewed difference(s)")
    return 1 if mismatches else 0


if __name__ == "__main__":
    sys.exit(main())
