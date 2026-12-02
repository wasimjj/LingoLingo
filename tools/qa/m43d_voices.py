"""M4.3d on the read-only emulator with the QA app's own data: who speaks, in which voice, and that nothing overlaps or goes on talking.

    .tools/comfy_env/.venv/Scripts/python tools/qa/m43d_voices.py <apk> [voices|talks|tutor|lesson|memory|fallback|release ...]
"""
import json
import re
import sys
import threading
import time
from http.server import ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import m43_fixes as f  # noqa: E402
import m43_path as mq  # noqa: E402
import m4_app as ma  # noqa: E402
import m4_previews as mp  # noqa: E402
import stability as st  # noqa: E402
from m43_fixes import check, keep, play, press, tap, texts  # noqa: E402

f.LABEL = "voices"
ASSETS = st.ROOT / "app" / "src" / "main" / "assets"
FR = json.loads((ASSETS / "voices" / "fr.json").read_text(encoding="utf-8"))
ROLES = json.loads((ASSETS / "character-roles.json").read_text(encoding="utf-8"))["roles"]
PACK = json.loads((st.ROOT / "content-packs" / "build" / "fr-en-s01.json").read_text(encoding="utf-8"))
FILE = {f"voices/fr/{v}.ogg": (c, t) for c, x in FR["clips"].items() for t, v in x.items()}
has = lambda s: any(s in t for t in texts())


def log():
    """[('started', character, text, ms)], [('phone', text)], released, finished: in order."""
    out = []
    for line in st.adb("logcat", "-d", "-s", "Voice:I").splitlines():
        if m := re.search(r"clip (\S+) started after (\d+) ms", line):
            out.append(("started", *FILE.get(m[1], ("?", m[1])), int(m[2])))
        elif m := re.search(r"Voice\s*:? ?.*?phone( \(cannot speak\))?: (.*)", line):
            out.append(("phone", m[2].strip()))
        elif "clip released" in line:
            out.append(("released",))
        elif "finished" in line:
            out.append(("finished",))
    return out


def clear():
    st.adb("logcat", "-c")


def overlaps(events):
    on = bad = 0
    for e in events:
        if e[0] == "started":
            bad += on > 0
            on = 1
        elif e[0] == "released":
            on = 0
    return bad


def wait(pred, s=12):
    for _ in range(s * 2):
        e = log()
        if pred(e):
            return e
        time.sleep(.5)
    return log()


def start(**kw):
    def setup(c):
        mq.course(start=5, **{"autoplay": True, "listening": False, **kw})(c)
    return setup


def settings(r):
    r.tap("Me"); r.tap("Settings")
    for _ in range(14):
        if any(n["d"].startswith("Hear Kami") or n["d"].startswith("Hear Tina") for n in st.nodes()) and has("same:"):
            return
        mq.swipe(.2)


def hear(name):
    for step in (0, .15, .15, -.2, -.2, -.2, -.2, .15, .15, .15):
        if step:
            mq.swipe(step)
        n = next((n for n in st.nodes() if n["d"].endswith(name) and n["d"] != name and n["c"] and n["b"][3] - n["b"][1] >= 125), None)  # wholly visible, not under the title bar
        if n:
            tap(n)
            return
    check(False, f"no button for {name}")


def voices(db):
    items = []
    for theme in ("light", "dark"):
        db.write(start(theme=theme, done_levels=0)); ma.launch(); settings(mq.R())
        for _ in range(6):  # the whole list in view
            if all(any(x == n["t"] for n in st.nodes()) for x in ("Tina", "Kami")):
                break
            mq.swipe(-.12)
        items.append((f"Settings · {theme}", keep(f"settings-{theme}")))
        if theme == "dark":
            break
        got = []
        for name in ("Tina", "Sarah", "James", "David", "Lucas", "Kami", "James"):
            clear(); hear(name)
            e = wait(lambda e: any(x[0] == "started" for x in e))
            s = next((x for x in e if x[0] == "started"), ("", "nothing", "", 0))
            got.append((s[1], s[3])); check(s[1] == name.lower() and s[2] == FR["demo"], f"{name}: own recording of the dialogue ({s[3]} ms)")
        print("  start times", [g[1] for g in got])
        clear(); hear("David"); e = wait(lambda e: ("finished",) in e, 16)
        check(("finished",) in e and ("released",) in e, "plays to its end and is closed")
        # quick taps: every tap silences the one before
        clear()
        ns = [n for n in st.nodes() if n["c"] and any(n["d"].endswith(x) and n["d"] != x for x in ("James", "David", "Lucas"))]
        for n in ns[:3] * 2:
            st.send("tap", str((n["b"][0] + n["b"][2]) // 2), str((n["b"][1] + n["b"][3]) // 2))
        e = wait(lambda e: False, 2)
        check(overlaps(e) == 0 and any(x[0] == "started" for x in e), f"six quick taps: never two at once {[x[:2] for x in e]}")
        # leaving the screen, leaving the app
        clear(); hear("Sarah"); time.sleep(1); mq.R().back(); time.sleep(1)
        e = log(); check(("released",) in e and ("finished",) not in e, "leaving the screen stops it")
        settings(mq.R()) if has("Settings") else None
        clear(); hear("David"); time.sleep(1); st.adb("shell", "input", "keyevent", "3"); time.sleep(1.5)
        e = log(); check(("released",) in e and ("finished",) not in e, "leaving the app stops it")
        ma.launch()
    mp.sheet("m43d-settings", items, .4)


TALKS = [("fr.sc.cafe-coffee", "waiter"), ("fr.sc.restaurant-order", "waiter"), ("fr.sc.restaurant-bill", "waiter"), ("fr.sc.bakery", "baker"), ("fr.sc.clothes-size", "assistant")]


def open_talk(db, sid, **kw):
    db.write(start(**kw)); ma.launch(); clear()
    r = mq.R(); r.tap("Practice"); r.tap(PACK["scenarios"][sid]["title"], scroll=16)
    for _ in range(8):
        if press("Start conversation", "Start", wait=1):
            break
        mq.swipe(.3)


def answer():
    """The first suggested answer, as the learner would tap it."""
    ns = st.nodes()
    field = next((n for n in ns if n["k"].endswith("EditText")), None)
    if not field:
        return False
    chips = [n for n in ns if n["t"] and n["b"][3] <= field["b"][1] + 10 and n["b"][1] > mq.wh()[1] * .55 and any(n["t"] in SUGG for _ in [0])]
    if not chips:
        return False
    tap(chips[-1])  # the first ones may be the learner's own earlier words
    return press("Send", wait=3)


SUGG = set()


def talks(db):
    items, seen = [], {}
    for i, (sid, who) in enumerate(TALKS):
        sc, cast = PACK["scenarios"][sid], ROLES[sid][who]
        SUGG.clear(); SUGG.update(a for t in sc["turns"] for x in t.get("replies", []) for a in x["accept"])
        open_talk(db, sid, theme="dark" if i % 2 else "light")
        clear_at = [t["say"] for t in sc["turns"]]
        e = wait(lambda e: any(x[0] == "started" for x in e), 8)
        for _ in range(2):
            if not answer():
                break
            time.sleep(2.5)
        e = [x for x in log() if x[0] in ("started", "phone", "released", "finished")]
        said = [x for x in e if x[0] in ("started", "phone")]
        print(f"  {sid} ({cast}):", [(x[1] if x[0] == 'started' else 'PHONE', x[2][:34] if x[0] == 'started' else x[1][:34]) for x in said])
        check(len(said) >= 1 and all(x[0] == "started" and x[1] == cast and x[2] in clear_at + sc["retry"] for x in said), f"{sid}: every line by {cast}")
        check(overlaps(e) == 0, f"{sid}: never two at once")
        seen.setdefault(cast, []).append(sid)
        items.append((f"{sc['title']} · {cast}", keep(f"talk-{i}")))
        clear()
        mq.R().back(); time.sleep(1)
        check(not any(x[0] == "started" for x in log()), f"{sid}: silent after leaving")
        clear()
    print("  James in two conversations:", seen.get("james"))
    mp.sheet("m43d-talks", items, .34, 5)


def tutor(db):
    db.write(start(theme="light")); ma.launch()
    r = mq.R(); r.tap("Tutor"); time.sleep(1)
    n = next((n for n in st.nodes() if n["k"].endswith("EditText")), None)
    tap(n); st.send("text", "bonjour"); press("Send"); time.sleep(10)
    keep("tutor"); clear()
    n = next((n for n in st.nodes() if n["d"] == "Read aloud"), None)
    check(n is not None, "the tutor has answered")
    if n:
        tap(n); e = wait(lambda e: len(e) > 0, 5)
        print("  log:", e)
        check([x[0] for x in e] == ["phone"], "AI tutor: the phone's voice, no recording")
        # a character is still talking when the tutor speaks: it stops
        check(overlaps(e) == 0, "nothing overlaps")


def lesson(db):
    db.write(lambda c: mq.course(listening=False, autoplay=True)(c)); ma.launch(); clear()
    mq.R().tap("Start lesson", scroll=2); time.sleep(1.5); play(); keep("lesson-1")
    check(has("Part 1 of 2 complete"), "part 1 played"); press("Continue to part 2"); time.sleep(1.5); play()
    check(has("Lesson complete!") and (has("+10") or has("+15")), "a complete lesson: XP at the end")
    e = log()
    check(sum(x[0] == "phone" for x in e) > 3 and not any(x[0] == "started" for x in e), f"lesson: the phone's voice ({sum(x[0] == 'phone' for x in e)} lines), no character")
    keep("lesson-2"); f.finish()


def mem():
    m = st.adb("shell", "dumpsys", "meminfo", st.PKG)
    return int(re.search(r"TOTAL PSS:\s+(\d+)", m)[1]) // 1024


def memory(db):
    db.write(start(theme="light")); ma.launch(); settings(mq.R()); before = mem(); clear()
    for i in range(24):
        hear(("James", "David", "Lucas")[i % 3]); time.sleep(.3)
    e = log(); after = mem()
    n = [x[3] for x in e if x[0] == "started"]
    print(f"  {len(n)} plays, start ms min {min(n)} median {sorted(n)[len(n) // 2]} max {max(n)}; memory {before} -> {after} MB; overlaps {overlaps(e)}")
    check(after - before < 25 and overlaps(e) == 0, "24 plays: memory stays, nothing overlaps")
    print("  threads", st.adb("shell", f"ls /proc/$(pidof {st.PKG})/task | wc -l").strip())


def fallback(db):
    """The APK of this run has the café's first line damaged and the bakery's removed (see the caller)."""
    for sid, who in (("fr.sc.cafe-coffee", "waiter"), ("fr.sc.bakery", "baker")):
        sc = PACK["scenarios"][sid]
        first = next(t["say"] for t in sc["turns"] if t["id"] == sc["start"])
        clear(); open_talk(db, sid, theme="light"); e = wait(lambda e: any(x[0] == "phone" for x in e), 6)
        print("  ", e)
        check([x for x in e if x[0] in ("phone", "started")] == [("phone", first)], f"{sid}: recording unusable, the phone says it, once")
        check(has(first), "the line is readable"); mq.R().back()


def sounding():
    uid = re.search(r"(?:userId|appId)=(\d+)", st.adb("shell", "dumpsys", "package", st.PKG))[1]
    return [m for m in re.findall(r"AudioPlaybackConfiguration [^\n]*", st.adb("shell", "dumpsys", "audio")) if f"u/pid:{uid}/" in m and "state:started" in m]


def release(_):
    st.adb("shell", "pm", "clear", st.PKG); ma.launch()
    check("DEBUGGABLE" not in st.adb("shell", "dumpsys", "package", st.PKG), "release build")
    for _ in range(9):
        if "Start lesson" in texts():
            break
        if has("What do you want to learn"):
            press("French")
        press("Get started", "Continue", "Next", "Start learning", "Let.s go!?", wait=2)
    settings(mq.R()); keep("rel-settings")
    for name in ("Tina", "Sarah", "James", "David", "Lucas", "Kami"):
        hear(name); time.sleep(.6); s = sounding()
        check(len(s) == 1 and "MediaPlayer" in s[0], f"{name}: exactly one recording sounds")
    mq.R().back(); time.sleep(.8)
    check(not sounding(), "silent after leaving Settings")
    press("Home"); r = mq.R()
    for sid in ("fr.sc.first-class", "fr.sc.meet-neighbour"):
        sc = PACK["scenarios"][sid]
        r.tap("Practice"); r.tap(sc["title"], scroll=12)
        for _ in range(8):
            if press("Start conversation", "Start", wait=1):
                break
            mq.swipe(.3)
        time.sleep(.5); s = sounding(); keep("rel-" + sid.split(".")[-1])
        check(len(s) == 1 and "MediaPlayer" in s[0], f"{sid}: exactly one recording sounds")
        r.back(); time.sleep(.8); check(not sounding(), "silent after leaving")
        r.back() if not has("Home") else None
    press("Home"); press("Start lesson"); time.sleep(2); play()
    check(has("Part 1 of 2 complete"), "part 1"); press("Continue to part 2"); time.sleep(1.5); play(); keep("rel-done")
    check(has("Lesson complete!") and (has("+10") or has("+15")), "complete lesson, XP once")
    print("  memory", mem(), "MB")


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    st.require_isolated()
    apk, want = sys.argv[1], sys.argv[2:]
    threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", 8799), st.Stub).serve_forever, daemon=True).start()
    mp.RAW.mkdir(parents=True, exist_ok=True)
    st.adb("uninstall", st.PKG); time.sleep(5); st.adb("install", apk, check=True); st.adb("logcat", "-G", "8M"); clear()
    ma.launch(); time.sleep(8)
    db = ma.Db() if "release" not in want else None
    stalls, broken = [], False
    for w in want:
        print("==", w, flush=True)
        try:
            {"voices": voices, "talks": talks, "tutor": tutor, "lesson": lesson, "memory": memory, "fallback": fallback, "release": release}[w](db)
        except (st.Blocked, StopIteration, KeyError, TypeError, ValueError) as e:
            check(False, f"{w} stopped: {e!r} {texts()[:14]}")
        full = st.adb("logcat", "-d")
        stalls += [int(x) for x in re.findall(r"QaStall\s*\(\s*\d+\): (\d+) ms", full)]
        broken |= "FATAL EXCEPTION" in full or f"ANR in {st.PKG}" in full
    check(not broken, "no crash, no ANR")
    print("main-thread stalls over 1 s since the last log clear:", sum(x > 1000 for x in stalls), "| worst", max(stalls, default=0), "ms")
    print("FAILED:", f.FAILED or "none")
    ma.stop()


if __name__ == "__main__":
    main()
