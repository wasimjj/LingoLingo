"""Builds the web version from the released levels.

    python tools/web/build.py [--firebase | --api https://server | --youtube]

web/build/site: for any web host, with the privacy page. Accounts are on Firebase (web/firebase-config.json) or on our own server;
without either, progress stays in the browser.
web/build/youtube: with --youtube, for YouTube Playables: no account (YouTube allows no other server) and YouTube's own save.
"""
import argparse
import hashlib
import json
import shutil
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
WEB, ASSETS = ROOT / "web", ROOT / "app" / "src" / "main" / "assets" / "voices"
sys.path.insert(0, str(ROOT / "tools" / "voice"))
from split import sayable  # noqa: E402


def pick(d, *keys):
    return {k: d[k] for k in keys if d.get(k)}


def trim(p):
    """Only what the web lessons use."""
    return {
        "levels": [{**pick(l, "ordinal", "title", "cefr"), "test": l.get("test", {}), "units": [
            {**pick(u, "id", "title", "tip", "grammar"), "lessons": [{"vocab": [], "sentences": [], **pick(k, "id", "kind", "title", "vocab", "sentences")} for k in u["lessons"]]}
            for u in l["units"]]} for l in p["levels"]],
        "vocab": {i: pick(v, "text", "gloss", "emoji") for i, v in p["vocab"].items()},
        "sentences": {i: pick(s, "text", "tr", "tr_alt", "alt", "from", "how") for i, s in p["sentences"].items()},
        "grammar": {i: pick(g, "title", "body", "summary") for i, g in p["grammar"].items()},
    }


def main():
    ap = argparse.ArgumentParser()
    kind = ap.add_mutually_exclusive_group()
    kind.add_argument("--api", default="")
    kind.add_argument("--firebase", action="store_true")
    kind.add_argument("--youtube", action="store_true")
    a = ap.parse_args()
    api, servers, firebase = a.api.rstrip("/"), a.api.rstrip("/"), None
    gsi = ""
    if a.firebase:
        c = json.loads((WEB / "firebase-config.json").read_text(encoding="utf-8"))
        firebase = {"key": c["apiKey"], "project": c["projectId"], "google": c.get("googleClientId"), "stats": c.get("measurementId")}
        servers = "https://identitytoolkit.googleapis.com https://securetoken.googleapis.com https://firestore.googleapis.com https://accounts.google.com/gsi/ https://*.google-analytics.com https://*.analytics.google.com https://www.googletagmanager.com"
        gsi = "img-src 'self' data: https://*.google-analytics.com https://www.googletagmanager.com; script-src 'self' https://accounts.google.com/gsi/client https://www.googletagmanager.com; frame-src https://accounts.google.com/gsi/; "
    packs_dir, out = WEB / "build" / "packs", WEB / "build" / ("youtube" if a.youtube else "site")
    subprocess.run([sys.executable, "-X", "utf8", ROOT / "tools/content/compile.py", "--release", "--quiet", "--out", packs_dir], check=True)
    packs = [json.loads(f.read_text(encoding="utf-8")) for f in sorted(packs_dir.glob("fr-en-s*.json"))]
    packs = [trim(p) for p in packs if p["levels"]]
    if not packs:
        sys.exit("No released levels")

    shutil.rmtree(out, ignore_errors=True)
    shutil.copytree(WEB, out, ignore=lambda d, names: {"build", "test", "package.json", "firebase-config.json"} & set(names) if Path(d) == WEB else [])
    write = lambda name, data: ((out / name).parent.mkdir(parents=True, exist_ok=True), (out / name).write_text(data if isinstance(data, str) else json.dumps(data, ensure_ascii=False, separators=(",", ":")), encoding="utf-8", newline="\n"))
    for i, p in enumerate(packs, 1):
        write(f"content/s{i:02}.json", p)
    write("content/index.json", {"api": api, "firebase": firebase, "packs": [f"s{i:02}.json" for i in range(1, len(packs) + 1)]})

    v = json.loads((ASSETS / "fr.json").read_text(encoding="utf-8"))
    needed = sayable({x for p in packs for k in ("vocab", "sentences") for e in p[k].values() for x in [e["text"], e.get("from", ""), *e.get("alt", [])]})
    clips = {t: v["clips"][c][t] for c, ts in v["narrators"].items() for t in ts if t.lower() in needed and t in v["clips"].get(c, {})}
    write("content/voices.json", clips)
    (out / "voices").mkdir()
    for f in set(clips.values()):
        shutil.copyfile(ASSETS / "fr" / f"{f}.ogg", out / "voices" / f"{f}.ogg")

    html = (out / "index.html").read_text(encoding="utf-8")
    if a.youtube:
        head = '<script src="https://www.youtube.com/game_api/v1"></script>'
        (out / "sw.js").unlink()
        (out / "manifest.webmanifest").unlink()
    else:
        head = (f'<meta http-equiv="Content-Security-Policy" content="default-src \'self\'; connect-src \'self\' {servers}; {gsi}style-src \'self\' \'unsafe-inline\'{" https://accounts.google.com/gsi/style" if gsi else ""}; object-src \'none\'; base-uri \'none\'">\n'
                '<link rel="manifest" href="manifest.webmanifest">\n<link rel="apple-touch-icon" href="icons/icon-192.png">')
    write("index.html", html.replace("<!--HEAD-->", head))
    if not a.youtube:
        shell = sorted(f for f in out.rglob("*") if f.is_file() and "voices" not in f.relative_to(out).parts[:1] and f.name != "sw.js")
        version = hashlib.sha256(b"".join(f.read_bytes() for f in shell)).hexdigest()[:12]
        files = ["./"] + [f.relative_to(out).as_posix() for f in shell]
        shutil.copyfile(ROOT / "deploy/site/privacy.html", out / "privacy.html")  # after the list: always read fresh
        write("sw.js", (out / "sw.js").read_text(encoding="utf-8").replace("VERSION", version).replace("/*FILES*/", ", ".join(map(json.dumps, files))))

    all_files = [f for f in out.rglob("*") if f.is_file()]
    size = lambda fs: sum(f.stat().st_size for f in fs) / 1e6
    print(f"{out.relative_to(ROOT)}: {sum(len(p['levels']) for p in packs)} levels, {len(all_files)} files, {size(all_files):.1f} MB, first load {size([f for f in all_files if f.parent.name != 'voices']):.1f} MB before compression")


if __name__ == "__main__":
    main()
