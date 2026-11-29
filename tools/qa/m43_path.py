"""M4.3: path and level screens on the read-only emulator, from the QA app's own database (same protections as stability.py).

States (light and dark), small screen and large text, and the completion animations recorded while really finishing a unit and a level.
    .tools/comfy_env/.venv/Scripts/python tools/qa/m43_path.py <apk> [states|sizes|motion ...]
"""
import os
import re
import subprocess
import sys
import threading
import time
from http.server import ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import autoplay  # noqa: E402
import m4_app as ma  # noqa: E402
import m4_previews as mp  # noqa: E402
import stability as st  # noqa: E402
from PIL import Image  # noqa: E402

LESSONS = {1: [5, 5, 5], 2: [5, 5, 5, 5], 3: [5, 5, 4, 4], 4: [4, 5, 4, 4], 5: [4, 5, 4, 5]}
TITLE = {1: "Bonjour!", 2: "Numbers and dates", 3: "Family and friends", 4: "Eating and shopping", 5: "Getting around"}


def course(done_levels=0, extra=0, start=1, tests=None, theme="light", **kw):
    """Levels 1..done_levels finished, then `extra` lessons of the next one."""
    def write(c):
        c.execute("delete from record where kind in ('lesson','level_test','xp','mistake','srs','achievement')")
        ids = [(lv, f"fr|fr.l{lv:02d}.u{u + 1}.k{k + 1}") for lv, us in LESSONS.items() for u, n in enumerate(us) for k in range(n)]
        here = [i for lv, i in ids if lv == done_levels + 1][:extra]
        for i in [i for lv, i in ids if lv <= done_levels] + here:
            ma.put(c, "lesson", i, {"n": 1, "best": 90, "last": str(ma.TODAY - ma.datetime.timedelta(days=2))})
        for lv in range(1, done_levels + 1):
            ma.put(c, "level_test", f"fr|{lv}", {"passed": True, "best": 92})
        ma.put(c, "xp", "y1", {"xp": 20, "day": str(ma.TODAY - ma.datetime.timedelta(days=1)), "source": "Lesson", "course": "fr"})
        for a in ("first_lesson", "level_1", "perfect_1", "streak_3"):
            ma.put(c, "achievement", a, {"at": str(ma.TODAY)})
        ma.put(c, "enrollment", "fr", {"explain": "en", "start": start, "active": True})
        ma.settings(c, theme, **kw)
    return write


MID = dict(done_levels=2, extra=12)  # level 3, unit 3


def wh():
    m = re.findall(r"(\d+)x(\d+)", st.adb("shell", "wm", "size"))[-1]
    return int(m[0]), int(m[1])


def swipe(f=.45):
    w, h = wh()
    st.send("swipe", str(w // 2), str(int(h * .62)), str(w // 2), str(int(h * (.62 - f))), "350")
    time.sleep(.9)


class R(st.Run):
    def swipe(self, up=True):
        swipe(.22 if up else -.2)


def open_(db, setup, *steps):
    db.write(setup)
    ma.launch()
    r = R()
    for s in steps:
        if not r.tap(s, exact=False, scroll=14):
            print("  NOT FOUND", s, r.problems[-1])
    time.sleep(1.8)
    return r


def end_of_list(limit=25):
    """Scrolls to the end; returns every text seen, so nothing can be cut off unnoticed."""
    seen, last = [], None
    for _ in range(limit):
        now = [n["t"] or n["d"] for n in st.nodes() if n["t"] or n["d"]]
        seen += [t for t in now if t not in seen]
        if now == last:
            break
        last = now
        swipe(.3)
    return seen


def record(path, act, seconds):
    p = subprocess.Popen(["adb", "-s", st.DEV, "shell", "screenrecord", "--time-limit", str(seconds), "--size", "540x1200", "/sdcard/a.mp4"])
    time.sleep(1.2)
    act()
    p.wait()
    path.write_bytes(subprocess.run(["adb", "-s", st.DEV, "exec-out", "cat", "/sdcard/a.mp4"], capture_output=True).stdout)


def burst(act, n=9, gap=.12):
    """Raw frames right after an action, taken with screencap on the device in one shell, so they are close together."""
    act()
    st.adb("shell", "cd /sdcard; " + "; ".join(f"screencap b{i}.raw" for i in range(n)))
    out = []
    for i in range(n):
        raw = subprocess.run(["adb", "-s", st.DEV, "exec-out", "cat", f"/sdcard/b{i}.raw"], capture_output=True).stdout
        w, h = int.from_bytes(raw[:4], "little"), int.from_bytes(raw[4:8], "little")
        out.append(Image.frombytes("RGBA", (w, h), raw[-w * h * 4:]).convert("RGB"))
    return out


def guarded_adb(*a):
    if a[:2] == ("shell", "input"):
        st.send(*a[2:])
        return None
    return subprocess.run(["adb", "-s", st.DEV, *a], capture_output=True)


def button(*names):
    return next((n for n in st.nodes() if n["t"] in names), None)


def states(db):
    for name, setup, steps in (
        ("path-new", dict(), ["Learn"]), ("path-middle", MID, ["Learn"]), ("path-test-left", dict(extra=15), ["Learn"]),
        ("path-placed", dict(start=4), ["Learn"]), ("path-complete", dict(done_levels=5), ["Learn"])):
        if os.environ.get("CASES") and name not in os.environ["CASES"]:
            continue
        items = []
        for t in ("light", "dark"):
            open_(db, course(theme=t, **setup), *steps)
            p = mp.shot(); p.save(mp.RAW / f"m43-{name}-{t}.png"); items.append((f"{name} · {t}", p))
        mp.sheet(f"m43-{name}", items)
        print("captured", name, flush=True)
    for name, setup, lv, n in (("level-current", MID, 3, 4), ("level-done", MID, 1, 1), ("level-locked", MID, 4, 2), ("level-test", dict(extra=15), 1, 2)):
        if os.environ.get("CASES") and name not in os.environ["CASES"]:
            continue
        items = []
        for t in ("light", "dark"):
            open_(db, course(theme=t, **setup), "Learn", f"Level {lv} · {TITLE[lv]}")
            for i in range(n):
                p = mp.shot(); p.save(mp.RAW / f"m43-{name}-{t}-{i + 1}.png"); items.append((f"{name} · {t} {i + 1}", p))
                if i < n - 1:
                    swipe()
        mp.sheet(f"m43-{name}", items, .36, n if n > 1 else 2)
        print("captured", name, flush=True)


def sizes(db):
    """Small phone (360x640 dp), very small (320x533 dp) and large text, up to 2.0 x 1.5. Everything must be reachable."""
    cases = (("small", "720x1280", "320", "1.0", 1.0), ("small-large", "720x1280", "320", "1.3", 1.0), ("small-largest", "720x1280", "320", "2.0", 1.0),
             ("tiny", "640x1066", "320", "1.0", 1.0), ("normal-largest", None, None, "2.0", 1.0), ("app-and-system", "720x1280", "320", "1.3", 1.5))
    must = {"goal": ["Your course", "Lesson", "Unit 3 of", "Level 3 of", "levels complete", "Change goal"],
            "path": ["of 5 levels complete", "Level 1", "You are here", "% done", "Unit 4", "left", "The level test opens level 4", "Level 5"],
            "level": ["Family and friends", "units complete", "lessons", "Unit 4", "Level test", "What opens next", "conversation", "Vocabulary"]}
    only = os.environ.get("CASES", "").split(",")
    for name, size, dens, font, app in [c for c in cases if only == [""] or c[0] in only]:
        if size:
            st.adb("shell", "wm", "size", size); st.adb("shell", "wm", "density", dens)
        st.adb("shell", "settings", "put", "system", "font_scale", font)
        time.sleep(2)
        items = []
        for scr, steps in (("goal", ["See how it counts"]), ("path", ["Learn"]), ("level", ["Learn", TITLE[3]])):
            def setup(c):
                course(theme="light", textScale=app, **MID)(c)
                ma.put(c, "srs", "fr|fr.v.bonjour", {"interval": 3, "ease": 2.5, "reps": 3, "lapses": 0, "due": str(ma.TODAY), "last": str(ma.TODAY - ma.datetime.timedelta(days=3))})
            open_(db, setup, *steps)
            items.append((f"{scr} · {name}", mp.shot()))
            main = [n for n in st.nodes() if n["t"].startswith(("Continue:", "Keep going:"))]
            seen = end_of_list()
            items.append((f"{scr} · end", mp.shot()))
            after = [n for n in st.nodes() if n["t"].startswith(("Continue:", "Keep going:"))]
            missing = [m for m in must[scr] if not any(m in s for s in seen)]
            print(f"{name:16} {scr:6} main button in view: {bool(main)}/{bool(after)} | missing: {missing}", flush=True)
        mp.sheet(f"m43-size-{name}", items, .42 if size else .3, 6)
        st.adb("shell", "wm", "size", "reset"); st.adb("shell", "wm", "density", "reset"); st.adb("shell", "settings", "put", "system", "font_scale", "1.0")
        time.sleep(2)


def play_right():
    """Answers from the pack (autoplay.py), so a level test can really be passed. Input goes through the focus guard."""
    autoplay.adb = guarded_adb
    autoplay.dump = lambda: [{"text": n["t"], "desc": n["d"], "b": tuple(n["b"]), "edit": n["k"].endswith("EditText")} for n in st.nodes()]
    sys.argv = ["autoplay", str(st.ROOT / "content-packs/build/fr-en-s01.json"), "260"]
    for _ in range(6):
        try:
            return autoplay.main(check_devices=False)
        except StopIteration:  # an option is hidden by a transition: look again
            time.sleep(1)


def motion(db):
    for name, setup, start in (("unit", dict(extra=4), "Continue: "), ("level", dict(extra=15), "Take the level test")):
        for theme, reduce in (("light", False), ("dark", False), ("light", True)):
            label = f"{name}-{'reduced' if reduce else theme}"
            if os.environ.get("CASES") and label not in os.environ["CASES"].split(","):
                continue
            # Level screen first, so it remembers what it showed; then the lesson; then back on it.
            open_(db, course(theme=theme, reduceMotion=reduce, listening=False, **setup), "Learn", TITLE[1], start)
            if button("Start"):
                st.Run().tap("Start")  # what the lesson teaches, before its first question
            play_right()
            for _ in range(12):
                if any("complete" in n["t"].lower() or "passed" in n["t"].lower() for n in st.nodes()) and button("Continue"):
                    break
                time.sleep(.5)
            mp.shot().save(mp.RAW / f"m43-{label}-result.png")
            b = button("Continue")
            if not b:
                print(label, "NO RESULT", [n["t"] for n in st.nodes()][:14]); continue
            tap = lambda n: st.send("tap", str((n["b"][0] + n["b"][2]) // 2), str((n["b"][1] + n["b"][3]) // 2))
            frames = burst(lambda: tap(b))
            mp.sheet(f"m43-motion-{label}-reward", [(str(i + 1), f) for i, f in enumerate(frames)], .2, 9)
            for _ in range(3):
                time.sleep(1)
                b2 = button("Continue")
                if not b2:
                    break
                frames = burst(lambda: tap(b2), 14)
            mp.sheet(f"m43-motion-{label}-screen", [(str(i + 1), f) for i, f in enumerate(frames)], .2, 7)
            time.sleep(2)
            p = mp.shot(); p.save(mp.RAW / f"m43-{label}-after.png")
            print(label, "| after:", [n["t"] for n in st.nodes() if n["t"]][:12], flush=True)


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    st.require_isolated()
    apk, want = sys.argv[1], sys.argv[2:] or ["states", "sizes", "motion"]
    threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", 8799), st.Stub).serve_forever, daemon=True).start()
    mp.RAW.mkdir(parents=True, exist_ok=True)
    st.adb("uninstall", st.PKG); time.sleep(5); st.adb("install", apk, check=True)
    st.adb("logcat", "-c")
    ma.launch()
    time.sleep(8)  # the QA app fills its database on first start
    db = ma.Db()
    for w in want:
        {"states": states, "sizes": sizes, "motion": motion}[w](db)
    log = st.adb("logcat", "-d")
    stalls = [int(x) for x in re.findall(r"QaStall\s*\(\s*\d+\): (\d+) ms", log)]
    print("crash", log.count("FATAL EXCEPTION"), "| ANR", log.count(f"ANR in {st.PKG}"), "| stalls over 1 s", sum(s > 1000 for s in stalls))
    ma.stop()


if __name__ == "__main__":
    main()
