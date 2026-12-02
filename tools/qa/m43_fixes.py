"""M4.3 fixes, measured on the read-only emulator with the QA app's own data (same protections as stability.py).

    .tools/comfy_env/.venv/Scripts/python tools/qa/m43_fixes.py <apk> <label> [bar|chain|eighty|talks|looks|release ...]

bar      width and value of the lesson's progress bar at every step (the old build is measurable too)
chain    consecutive lessons: every percentage every screen shows, in order, also after a restart
eighty   two wrong of ten: 80 %, mistake practice all right, still 80 %, and no record other than its counter changed
talks    conversations of a locked and an open level
looks    the changed screens: light, dark, reduced motion, small screen, large text
release  a whole lesson in a minified build (no database access, so it starts with onboarding)
"""
import os
import re
import sqlite3
import subprocess
import sys
import tempfile
import threading
import time
from http.server import ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import autoplay  # noqa: E402
import m43_path as mq  # noqa: E402
import m4_app as ma  # noqa: E402
import m4_previews as mp  # noqa: E402
import stability as st  # noqa: E402

FAILED = []
LABEL = "x"


def check(ok, what):
    print(("  ok    " if ok else "  FAIL  ") + what, flush=True)
    if not ok:
        FAILED.append(what)


def texts():
    return [n["t"] for n in st.nodes() if n["t"]]


def tap(n):
    st.send("tap", str((n["b"][0] + n["b"][2]) // 2), str((n["b"][1] + n["b"][3]) // 2))
    time.sleep(.9)


def press(*names, wait=8):
    for _ in range(wait):
        n = next((n for n in st.nodes() if any(re.fullmatch(x, n["t"]) or re.fullmatch(x, n["d"]) for x in names)), None)
        if n:
            tap(n)
            return True
        time.sleep(.6)
    return False


def keep(name):
    p = mp.shot()
    p.save(mp.RAW / f"m43fix-{LABEL}-{name}.png")
    return p


TRACE = []


def dump():
    ns = st.nodes()
    bar = next((n for n in ns if re.fullmatch(r"\d+ percent.*|\d+% .*|\d+%.*", n["d"])), None)
    if bar:
        left = next((int(re.match(r"\d+", n["t"])[0]) for n in ns if re.fullmatch(r"\d+ steps? left", n["t"])), None)
        TRACE.append((int(re.match(r"\d+", bar["d"])[0]), bar["b"][0], bar["b"][2], left, any("🔥" in n["t"] for n in ns)))
    return [{"text": n["t"], "desc": n["d"], "b": tuple(n["b"]), "edit": n["k"].endswith("EditText"), "c": n["c"]} for n in ns]


def play():
    autoplay.adb, autoplay.dump = mq.guarded_adb, dump
    sys.argv = ["autoplay", str(st.ROOT / "content-packs/build/fr-en-s01.json"), "260"]
    press("Start", wait=2)
    for _ in range(8):
        try:
            autoplay.main(check_devices=False)
            break
        except (StopIteration, KeyError):  # an option is hidden by a transition: look again
            time.sleep(1)
    time.sleep(1.5)


def miss(n):
    """Answers the first n questions (choices) wrong, by trying an option that the pack says is not the answer."""
    press("Start", wait=3)
    import json
    pack = json.load(open(st.ROOT / "content-packs/build/fr-en-s01.json", encoding="utf-8"))
    gl = {autoplay.norm(v["text"]): [autoplay.norm(g) for g in v["gloss"]] for v in pack["vocab"].values()}
    for _ in range(n):
        ns = st.nodes()
        ts = [x["t"] for x in ns]
        instr = next(t for t in ts if t.startswith(("Which one is", "What does")))
        i = ts.index(instr)
        if instr.startswith("What does"):
            good = gl[autoplay.norm(ts[i + 1])]
            options = [x for x in ns[i + 2:] if x["t"] and not x["t"].isdigit() and x["t"] not in ("Check", "Slower")]
            wrong = next(x for x in options if autoplay.norm(x["t"]) not in good)
        else:
            want = autoplay.norm(re.search("“(.+)”", instr)[1])
            wrong = next(x for x in ns[i + 1:] if autoplay.norm(x["t"]) in gl and want not in gl[autoplay.norm(x["t"])])
        tap(wrong)
        press("Check")
        check(any("Not quite" in t for t in texts()), "answered wrong on purpose")
        press("Continue")


def finish():
    """Through the reward pages. Returns every percentage or count they showed."""
    seen = []
    for _ in range(5):
        seen.append([t for t in texts() if re.search(r"\d", t)])
        if not press("Continue", wait=3):
            break
        time.sleep(1.2)
    return seen


def bar(db):
    db.write(mq.course(listening=False))
    ma.launch()
    st.Run().tap("Start lesson", scroll=2)
    time.sleep(1.5)
    TRACE.clear()
    play()
    print("  value  left..right  steps left  combo")
    last = None
    for t in TRACE:
        if t != last:
            print(f"  {t[0]:4}%  {t[1]}..{t[2]}  {t[3]}  {'combo' if t[4] else ''}")
        last = t
    rows = [t for t in TRACE if t[3] is not None or LABEL == "before"]
    filled = [(t[2] - t[1]) * t[0] for t in rows]
    print("  bar widths seen:", sorted({t[2] - t[1] for t in rows}), "| filled part moved back:", sum(b < a for a, b in zip(filled, filled[1:])), "times")
    if LABEL != "before":
        check(len({(t[1], t[2]) for t in rows}) == 1, "the bar keeps its place and width")
        check(all(b >= a for a, b in zip(filled, filled[1:])), "the filled part never moves back")
        check(all(b <= a for a, b in zip([t[3] for t in rows], [t[3] for t in rows][1:])), "steps left never grows")


def percents(where, log):
    """Every 'n of 15 lessons' on the screen, from three quick looks, so a number that comes and goes is seen."""
    for _ in range(3):
        for t in texts():
            m = re.search(r"(\d+) of 15 lessons", t)
            if m:
                log.append((where, int(m[1])))


def chain(db):
    """Two consecutive lessons; the path and level screens were open before, which is what made them replay old numbers."""
    first = 5
    db.write(mq.course(extra=first, listening=False))
    ma.launch()
    r = mq.R()
    log = []
    r.tap("Learn"); percents("path", log)
    r.tap("Level 1 · Bonjour!", exact=False, scroll=4); percents("level", log)
    for i in range(1 if LABEL == "before" else 2):
        if not r.tap("Continue: ", exact=False, scroll=1):
            break
        time.sleep(1.5)
        play()
        for _ in range(4):
            if not press("Continue", wait=3):
                break
            if True:
                percents("after the lesson", log)
        percents("level", log)
        r.back(); percents("path", log)
        r.tap("Level 1 · Bonjour!", exact=False, scroll=4); percents("level", log)
    st.adb("shell", "am", "force-stop", st.PKG); ma.launch()
    r.tap("Learn"); percents("path after restart", log)
    flat = [(w, v) for i, (w, v) in enumerate(log) if i == 0 or log[i - 1] != (w, v)]
    print("  seen:", flat)
    back = [(a, b) for a, b in zip(flat, flat[1:]) if b[1] < a[1]]
    print("  went back:", back)
    if LABEL != "before":
        check(not back, "no screen ever showed less than another had shown")
        check(flat[-1][1] == first + 2, "two lessons were added and survive a restart")


def records():
    f = Path(tempfile.mkdtemp()) / "r.db"
    f.write_bytes(subprocess.run(["adb", "-s", st.DEV, "exec-out", "run-as", st.PKG, "cat", "databases/multilingo.db"], capture_output=True).stdout)
    c = sqlite3.connect(f)
    rows = {(k, key): d for k, key, d in c.execute("select kind, key, data from record")}
    c.close()
    return rows


def eighty(db):
    db.write(mq.course(listening=False))
    ma.launch()
    st.Run().tap("Start lesson", scroll=2)
    time.sleep(1.5)
    check(press("Start", wait=4), "lesson started")
    miss(2)
    play()
    keep("eighty-result")
    ts = texts()
    print("  result:", ts)
    check("80%" in ts, "first result shows 80%")
    before = records()
    check('"best":80' in before[("lesson", "fr|fr.l01.u1.k1")], "stored best accuracy 80")
    mq.swipe(.35)
    keep("eighty-mistakes")
    check(sum("You answered" in t for t in texts()) == 2, "both mistakes are listed")
    check(press("Practise 2 mistakes"), "practice offered for exactly 2")
    time.sleep(1)
    keep("eighty-practice")
    check("2 steps left" in texts(), "practice has 2 questions")
    # leave and come back: nothing changes and it is still offered
    press("Quit lesson"); keep("eighty-stop"); press("Stop"); time.sleep(.8)
    check("80%" in texts() and records() == before, "stopping practice changes nothing")
    press("Practise 2 mistakes"); time.sleep(1)
    for _ in range(2):
        autoplay_one()
    time.sleep(1.5)
    keep("eighty-after")
    ts = texts()
    print("  after practice:", ts)
    check("80%" in ts and "100%" not in ts, "still 80% after practising everything right")
    mq.swipe(.35)
    check(any("Mistake practice: 2 of 2 right" in t for t in texts()), "practice is reported separately")
    keep("eighty-after-mistakes")
    after = records()
    changed = {k for k in set(before) | set(after) if before.get(k) != after.get(k)}
    print("  records changed by practice:", changed, after.get(("pref", "mistake_practice")))
    check(changed == {("pref", "mistake_practice")}, "only the practice counter changed (no XP, score, streak, notebook or schedule)")
    finish()
    ma.stop(); ma.launch()
    check('"best":80' in records()[("lesson", "fr|fr.l01.u1.k1")], "80 after a restart")


def autoplay_one():
    """One question of the practice: the pack knows the answer."""
    autoplay.adb, autoplay.dump = mq.guarded_adb, dump
    sys.argv = ["autoplay", str(st.ROOT / "content-packs/build/fr-en-s01.json"), "1"]
    try:
        autoplay.main(check_devices=False)
    except StopIteration:
        time.sleep(1); autoplay.main(check_devices=False)
    time.sleep(.6)
    press("Continue")


def to(text, limit=14):
    for _ in range(limit):
        if any(text in (n["t"] or n["d"]) for n in st.nodes()):
            return True
        mq.swipe(.3)
    return False


def talks(db):
    mq.open_(db, mq.course(theme="light"), "Learn", "Level 4 · Eating and shopping")
    to("Real-life conversations"); mq.swipe(.3)
    keep("talks-locked")
    n = next((n for n in st.nodes() if "Ordering at a café" in n["t"] + n["d"]), None)
    check(n is not None and any("Unlocks at level 4" in t for t in texts()), "locked level: conversation is listed as locked")
    if n:
        tap(n)
        check(not any("Situation" == t for t in texts()), "tapping it opens nothing")
    mq.open_(db, mq.course(theme="dark", start=4), "Learn", "Level 4 · Eating and shopping")
    to("Real-life conversations"); mq.swipe(.3)
    keep("talks-open")
    n = next((n for n in st.nodes() if "Ordering at a café" in n["t"] + n["d"]), None)
    if n:
        tap(n)
    check(any(t in ("Situation", "The situation") or "situation" in t.lower() for t in texts()), "open level: it opens as before")
    mq.open_(db, mq.course(theme="light"), "Practice")
    check(to("Unlocks at level"), "Practice shows the same rule")


def looks(db):
    cases = (("light", {}, None, None, "1.0"), ("dark", {}, None, None, "1.0"), ("reduced", {"reduceMotion": True}, None, None, "1.0"),
             ("small", {}, "720x1280", "320", "1.0"), ("small-large", {}, "720x1280", "320", "1.3"), ("largest", {}, None, None, "2.0"))
    only = os.environ.get("CASES", "").split(",")
    for name, extra, size, dens, f in [c for c in cases if only == [""] or c[0] in only]:
        if size:
            st.adb("shell", "wm", "size", size); st.adb("shell", "wm", "density", dens)
        st.adb("shell", "settings", "put", "system", "font_scale", f)
        time.sleep(2)
        items = []

        def add(label):
            items.append((f"{label} · {name}", keep(f"look-{name}-{label.replace(' ', '-')}")))
        db.write(mq.course(theme="dark" if name == "dark" else "light", listening=False, **extra))
        ma.launch()
        r = mq.R()
        add("home")
        r.tap("Start lesson", scroll=4); time.sleep(1.5); add("intro")
        check(press("Start", wait=4), f"{name}: Start in view")
        time.sleep(1); add("question")
        try:
            miss(1)
        except StopIteration:
            print("  (question not a visible choice at this size)")
        play(); add("result")
        check(any(t == "Continue" for t in texts()), f"{name}: Continue in view")
        for i in range(3):
            if not mq.button("Continue"):
                break
            mq.swipe(.4)
            add(f"result {i + 1} end")
            press("Continue", wait=2); time.sleep(1.5)
            add(f"next {i + 1}")
        r.tap("Learn", need=False); time.sleep(1); add("path")
        mp.sheet(f"m43fix-{name}", items, .34 if not size else .46, 5)
        st.adb("shell", "wm", "size", "reset"); st.adb("shell", "wm", "density", "reset"); st.adb("shell", "settings", "put", "system", "font_scale", "1.0")
        time.sleep(2)


class Found(Exception):
    pass


def match(db):
    """The owner's screenshot: the matching exercise of "Please and thank you". Both sides level, equal heights, text centred."""
    def until():
        out = dump()
        if any(n["text"] == "Tap the matching pairs" for n in out):
            raise Found
        return out
    items = []
    for name, theme, size, font in (("light", "light", None, "1.0"), ("dark", "dark", None, "1.0"), ("small large text", "light", "720x1280", "1.3")):
        if size:
            st.adb("shell", "wm", "size", size); st.adb("shell", "wm", "density", "320")
        st.adb("shell", "settings", "put", "system", "font_scale", font); time.sleep(2)
        db.write(mq.course(extra=1, theme=theme, listening=False)); ma.launch()
        mq.R().tap("Start lesson", scroll=4); time.sleep(1.5); press("Start", wait=4)
        autoplay.adb, autoplay.dump = mq.guarded_adb, until
        sys.argv = ["autoplay", str(st.ROOT / "content-packs/build/fr-en-s01.json"), "200"]
        for _ in range(8):
            try:
                autoplay.main(check_devices=False)
                break
            except Found:
                break
            except StopIteration:
                time.sleep(1)
        time.sleep(1)
        items.append((f"match · {name}", keep("match-" + name.replace(" ", "-"))))
        bar_bottom = max((n["b"][3] for n in st.nodes() if n["t"] == "Tap the matching pairs"), default=0)
        cards = [n["b"] for n in st.nodes() if n["c"] and n["b"][1] > bar_bottom]
        half = mq.wh()[0] / 2
        left, right = [sorted(b for b in cards if cond(b)) for cond in (lambda b: b[2] <= half, lambda b: b[0] >= half)]
        left.sort(key=lambda b: b[1]); right.sort(key=lambda b: b[1])
        print("  left ", [(b[1], b[3]) for b in left]); print("  right", [(b[1], b[3]) for b in right])
        check(len(left) >= 4 and [(b[1], b[3]) for b in left] == [(b[1], b[3]) for b in right], f"{name}: rows level, same height")
        check(len({b[2] - b[0] for b in left + right}) <= 1, f"{name}: all cards equally wide")
        st.adb("shell", "wm", "size", "reset"); st.adb("shell", "wm", "density", "reset"); st.adb("shell", "settings", "put", "system", "font_scale", "1.0"); time.sleep(2)
    mp.sheet("m43fix-match", items, .4)


def faces(db):
    items = []
    for lv, title in ((4, "Eating and shopping"), (5, "Getting around")):
        mq.open_(db, mq.course(start=5, theme="light" if lv == 4 else "dark"), "Learn", f"Level {lv} · {title}")
        to("Real-life conversations"); mq.swipe(.35)
        items.append((f"level {lv}", keep(f"faces-{lv}")))
    mq.open_(db, mq.course(start=5), "Practice", "Ordering a meal")
    items.append(("Ordering a meal", keep("faces-meal")))
    check("The situation" in texts(), "conversation opens")
    mp.sheet("m43fix-faces", items, .36)


def empty(im):
    """Share of the screen that is one flat colour: a blank page is nearly 1. (Status bar cut off.)"""
    small = im.crop((0, 150, im.width, im.height - 200)).resize((90, 160)).convert("RGB")
    colours = small.getcolors(90 * 160)
    return max(n for n, _ in colours) / (90 * 160)


def leave(db):
    """Frames after Continue on the last reward page (opened from the level screen) and after quitting: never blank, never an older number."""
    import av
    for what in ("reward", "quit"):
        for theme in ("light",) if LABEL == "before" else ("light", "dark"):
            db.write(mq.course(theme=theme, listening=False))
            ma.launch()
            r = mq.R()
            r.tap("Learn"); r.tap("Level 1 · Bonjour!", exact=False); r.tap("Continue: ", exact=False)
            time.sleep(1.5)
            press("Start", wait=3)
            if what == "reward":
                play()
                for _ in range(2):
                    press("Continue"); time.sleep(1.5)
                n = mq.button("Continue")
            else:
                press("Quit lesson")
                n = next(x for x in st.nodes() if x["t"] == "Quit")
            path = mp.RAW / f"m43fix-{LABEL}-{what}-{theme}.mp4"
            mq.record(path, lambda: tap(n), 6)
            frames = [(float(f.pts * f.time_base), f.to_image()) for f in av.open(str(path)).decode(video=0)]
            # The tap is the first big change.
            small = [f.resize((27, 60)).convert("L") for _, f in frames]
            diff = [0] + [sum(abs(a - b) for a, b in zip(x.tobytes(), y.tobytes())) / 1620 for x, y in zip(small, small[1:])]
            t0 = next((frames[i][0] for i, d in enumerate(diff) if d > 1.5), frames[0][0])
            shares = [(empty(f), t) for t, f in frames if t >= t0 - .1]
            print(f"  {what} {theme}: {len(frames)} frames, flattest {max(shares)[0]:.2f}, {max(shares)[1] - t0:+.2f} s after the tap", flush=True)
            check(max(shares)[0] < .97 or LABEL == "before", f"{what} {theme}: no blank frame")
            pick = [min(frames, key=lambda f: abs(f[0] - (t0 + d))) for d in (-.05, .05, .15, .25, .4, .6, .9, 1.2, 1.6, 2.2)]
            mp.sheet(f"m43fix-{LABEL}-{what}-{theme}", [(f"{t - t0:+.2f} s", f) for t, f in pick], .42, 5)


def release(_):
    st.adb("shell", "am", "force-stop", st.PKG)
    st.adb("shell", "pm", "clear", st.PKG)
    ma.launch()
    flags = st.adb("shell", "dumpsys", "package", st.PKG)
    check("DEBUGGABLE" not in flags, "this build is not debuggable (release)")
    for _ in range(14):
        ts = texts()
        if "Start lesson" in ts:
            break
        print("  onboarding:", ts[:9])
        if any("What do you want to learn" in t for t in ts):
            press("French")
        if not press("Start lesson", "Get started", "Continue", "Next", "Start learning", "Let.s go!?", "Start", "Skip", wait=2):
            break
    keep("release-home")
    log = []
    press("Learn"); percents("path", log); press("Home")
    press("Start lesson"); time.sleep(2)
    keep("release-intro")
    press("Start", wait=4)
    miss(2)
    TRACE.clear()
    play()
    keep("release-result")
    ts = texts()
    print("  result:", ts)
    acc = next((t for t in ts if re.fullmatch(r"\d+%", t)), None)
    check(acc in ("80%", "77%", "75%", "71%"), f"accuracy counts the first tries: {acc}")
    vals = [t[0] for t in TRACE if t[3] is not None]
    check(vals == sorted(vals), "bar never moved back")
    check(len({(t[1], t[2]) for t in TRACE if t[3] is not None}) == 1, "bar kept its width")
    check(press("Practise 2 mistakes"), "practice of exactly 2 offered")
    for _ in range(2):
        autoplay_one()
    time.sleep(1.5)
    keep("release-after-practice")
    check(acc in texts(), f"still {acc} after practice")
    finish()
    press("Learn"); percents("path", log)
    keep("release-path")
    st.adb("shell", "am", "force-stop", st.PKG); ma.launch()
    press("Learn"); percents("path after restart", log)
    print("  lessons shown:", log)
    check(log[0][1] == 0 and log[-1][1] == 1 and [v for _, v in log] == sorted(v for _, v in log), "0 → 1 of 15, kept after a restart")
    press("Level 1 · Bonjour!.*", ".*Bonjour!"); time.sleep(1.5)
    print("  level:", [t for t in texts() if "best" in t])
    check(any(f"best {acc}" in t for t in texts()), f"level screen: best {acc}")
    keep("release-level")


def main():
    global LABEL
    sys.stdout.reconfigure(encoding="utf-8")
    st.require_isolated()
    apk, LABEL, want = sys.argv[1], sys.argv[2], sys.argv[3:]
    threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", 8799), st.Stub).serve_forever, daemon=True).start()
    mp.RAW.mkdir(parents=True, exist_ok=True)
    st.adb("uninstall", st.PKG); time.sleep(5); st.adb("install", apk, check=True)
    st.adb("logcat", "-c")
    ma.launch()
    time.sleep(8)  # the QA app fills its database on first start
    db = ma.Db() if want != ["release"] else None
    for w in want:
        print(f"== {LABEL} {w}", flush=True)
        try:
            {"bar": bar, "chain": chain, "eighty": eighty, "talks": talks, "looks": looks, "leave": leave, "release": release, "match": match, "faces": faces}[w](db)
        except (st.Blocked, StopIteration, KeyError) as e:
            check(False, f"{w} stopped: {e!r} {texts()[:12]}")
    log = st.adb("logcat", "-d")
    check(log.count("FATAL EXCEPTION") == 0 and log.count(f"ANR in {st.PKG}") == 0, "no crash, no ANR")
    print("FAILED:", FAILED or "none")
    ma.stop()


if __name__ == "__main__":
    main()
