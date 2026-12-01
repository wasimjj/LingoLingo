"""M4.3b on the read-only emulator with the QA app's own data: lesson parts, XP once, resume, repeat, old progress, voices.

    .tools/comfy_env/.venv/Scripts/python tools/qa/m43b_parts.py <apk> [parts|looks|voices|release ...]
"""
import os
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
from m43_fixes import check, keep, miss, play, press, records, texts  # noqa: E402

f.LABEL = "parts"
has = lambda s: any(s in t for t in texts())


def xp_today(rows):
    return [(k[1], d) for k, d in rows.items() if k[0] == "xp" and str(ma.TODAY) in d]


def parts_in(rows):
    return sorted(k[1] for k, d in rows.items() if k[0] == "pref" and k[1].startswith("part|") and d != "{}")


def parts(db):
    shots = []
    db.write(mq.course(listening=False)); ma.launch()
    r = mq.R()
    r.tap("Learn"); r.tap("Level 1 · Bonjour!", exact=False); shots.append(("level: parts per lesson", keep("level")))
    check(has("Learn · 2 parts") and has("Learn · 3 parts"), "level screen says how many parts")
    r.tap("Continue: ", exact=False); time.sleep(1.5)
    shots.append(("part 1", keep("intro1")))
    check(has("Part 1") and has("Part 2") and has("Now"), "start page lists the parts, current one marked")
    miss(1)
    check(has("Part 1 of 2 · "), "header says part 1 of 2")
    play(); shots.append(("part 1 done", keep("done1")))
    check(has("Part 1 of 2 complete") and not has("XP earned") and has("Continue to part 2"), "part 1: complete, no XP, offers part 2")
    rows = records()
    check(not xp_today(rows) and ("lesson", "fr|fr.l01.u1.k1") not in rows and len(parts_in(rows)) == 1, "stored: one part, no XP, lesson not complete")
    # optional practice between parts
    press(r"Practise \d+ mistakes?"); time.sleep(1)
    for _ in range(12):
        if has("Part 1 of 2 complete"):
            break
        f.autoplay_one()
    time.sleep(1.2)
    print("  line in view without scrolling:", has("Mistake practice: "), "| mistakes on the page:", sum("You answered" in t for t in f.texts()))
    check(f.to("Mistake practice: "), "optional practice done")
    after = records()
    check({k for k in after if after[k] != rows.get(k)} == {("pref", "mistake_practice")}, "mistake practice changes only its counter")
    # interrupted: Later, app closed
    press("Later"); time.sleep(1); shots.append(("level: 1 of 2 parts done", keep("level1")))
    check(has("1 of 2 parts done"), "level screen: 1 of 2 parts done")
    st.adb("shell", "am", "force-stop", st.PKG); ma.launch()
    shots.append(("home after restart", keep("home")))
    check(has("Part 2 of 2"), "after a restart Home continues with part 2")
    r.tap("Start lesson", scroll=2); time.sleep(1.5); shots.append(("part 2", keep("intro2")))
    press("Start"); time.sleep(.8)
    check(has("Part 2 of 2 · "), "resumes at part 2")
    press("Quit lesson"); press("Quit"); time.sleep(1)
    check(records() == after or not xp_today(records()), "quitting in part 2 awards nothing and keeps part 1")
    r.tap("Start lesson", scroll=2); time.sleep(1.5); play(); shots.append(("lesson complete", keep("done2")))
    rows = records()
    check(has("Lesson complete!") and has("+10"), "last part: lesson complete, +10 XP")
    check([k for k, _ in xp_today(rows)] == ["lesson|fr|fr.l01.u1.k1"], f"exactly one XP event {xp_today(rows)}")
    best = int(re.search(r'"best":(\d+)', rows[("lesson", "fr|fr.l01.u1.k1")])[1])
    check(best < 100 and has(f"{best}%"), f"accuracy over both parts, part 1's mistake included: {best}%")
    check(not parts_in(rows), "parts cleared after completion")
    f.finish()
    # repeat the finished lesson
    r.tap("Learn"); r.tap("Level 1 · Bonjour!", exact=False); r.tap("Saying hello", exact=False); time.sleep(1.5)
    check(has("Now") and has("Part 1"), "repeating starts at part 1")
    play(); press("Continue to part 2"); time.sleep(1.5); play()
    shots.append(("repeated", keep("repeat")))
    rows2 = records()
    check(sum(int(re.search(r'"xp":(\d+)', d)[1]) for _, d in xp_today(rows2)) == 10, "repeat: no further XP")
    check(has("+0"), "result says +0")
    f.finish()
    mp.sheet("m43b-parts", shots, .36, 5)


def old(db):
    """A learner with finished lessons from before parts existed."""
    db.write(mq.course(extra=2, listening=False)); ma.launch()
    r = mq.R(); r.tap("Learn")
    check(has("2 of 15 lessons"), "finished lessons stay finished: 2 of 15")
    r.tap("Level 1 · Bonjour!", exact=False)
    check(has("best 90%"), "best score kept"); keep("old-level")
    r.tap("Continue: Excuse me", exact=False); time.sleep(1.5)
    check(has("Part 3"), "the next lesson opens in 3 parts")
    press("Quit lesson"); time.sleep(1)
    # a short lesson
    db.write(mq.course(extra=8, listening=False)); ma.launch()
    r.tap("Start lesson", scroll=2); time.sleep(1.5); keep("old-short")
    check(not has("Part 1"), "a short lesson has no parts")


def looks(db):
    items = []
    for name, theme, size, font, extra in (("light", "light", None, "1.0", {}), ("dark", "dark", None, "1.0", {}), ("small, large text", "light", "720x1280", "1.3", {}),
                                           ("largest", "light", None, "2.0", {}), ("reduced motion", "dark", None, "1.0", {"reduceMotion": True})):
        if size:
            st.adb("shell", "wm", "size", size); st.adb("shell", "wm", "density", "320")
        st.adb("shell", "settings", "put", "system", "font_scale", font); time.sleep(2)

        def setup(c):
            mq.course(theme=theme, extra=2, listening=False, **extra)(c)
            ma.put(c, "pref", "part|fr|fr.l01.u1.k3|3|0", {"correct": 8, "total": 10, "ms": 60000})
        db.write(setup); ma.launch()
        mq.R().tap("Start lesson", scroll=5); time.sleep(1.5)
        items.append((name, keep("look-" + name.replace(" ", "-").replace(",", ""))))
        check(has("Part 2") and any(t == "Start" for t in texts()), f"{name}: parts shown, Start in view")
        st.adb("shell", "wm", "size", "reset"); st.adb("shell", "wm", "density", "reset"); st.adb("shell", "settings", "put", "system", "font_scale", "1.0"); time.sleep(2)
    mp.sheet("m43b-looks", items, .36, 5)


def voices(db):
    st.adb("logcat", "-c")
    st.adb("shell", "am", "start", "-W", "-n", f"{st.PKG}/com.multilingo.app.debug.VoiceDemoActivity"); time.sleep(4)
    keep("voices")
    for v in ("tina", "sarah", "james", "david", "lucas", "kami", "james"):
        press(re.escape(f"{v}.v1"), f"(?i){v}\\.v1", wait=3); time.sleep(13)
    press("(?i)fallback"); time.sleep(3)
    log = [m for m in re.findall(r"VoiceDemo\s*(?:\(\s*\d+\))?:? (.*)", st.adb("logcat", "-d", "-s", "VoiceDemo")) if m]
    print("\n".join("  " + x.strip() for x in log))
    ids = [x.split()[0] for x in log if "started" in x]
    check(ids == [f"{v}.v1" for v in ("tina", "sarah", "james", "david", "lucas", "kami", "james")], "each character plays its own voice, James the same one twice")
    ms = [int(re.search(r"after (\d+) ms", x)[1]) for x in log if "started" in x]
    check(max(ms, default=9999) < 500, f"start time {ms} ms")
    check(any("device voice" in x or "text only" in x for x in log), "no recording: device voice or text, never another character")
    print("  memory", re.search(r"TOTAL PSS:\s+(\d+)", st.adb("shell", "dumpsys", "meminfo", st.PKG))[0])


def release(_):
    st.adb("shell", "pm", "clear", st.PKG); ma.launch()
    check("DEBUGGABLE" not in st.adb("shell", "dumpsys", "package", st.PKG), "release build")
    for _ in range(9):
        if "Start lesson" in texts():
            break
        if has("What do you want to learn"):
            press("French")
        press("Get started", "Continue", "Next", "Start learning", "Let.s go!?", wait=2)
    press("Start lesson"); time.sleep(2)
    miss(1); play(); keep("rel-1")
    check(has("Part 1 of 2 complete") and not has("XP earned"), "part 1 without XP")
    st.adb("shell", "am", "force-stop", st.PKG); ma.launch()
    check(has("0 of 20 XP"), "0 XP after part 1 and a restart")
    press("Start lesson"); time.sleep(2); check(has("Part 2"), "resumed"); play(); keep("rel-2")
    check(has("Lesson complete!") and has("+10"), "lesson complete, +10"); print("  ", texts()[:12])
    f.finish()
    st.adb("shell", "am", "force-stop", st.PKG); ma.launch()
    check(has("10 of 20 XP") and has("lesson 2 of 5"), "10 XP and lesson 2 next, after a restart"); keep("rel-home")


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    st.require_isolated()
    apk, want = sys.argv[1], sys.argv[2:]
    threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", 8799), st.Stub).serve_forever, daemon=True).start()
    mp.RAW.mkdir(parents=True, exist_ok=True)
    st.adb("uninstall", st.PKG); time.sleep(5); st.adb("install", apk, check=True); st.adb("logcat", "-c")
    ma.launch(); time.sleep(8)
    db = ma.Db() if "release" not in want else None
    for w in want:
        print("==", w, flush=True)
        try:
            {"parts": parts, "old": old, "looks": looks, "voices": voices, "release": release}[w](db)
        except (st.Blocked, StopIteration, KeyError, TypeError) as e:
            check(False, f"{w} stopped: {e!r} {texts()[:14]}")
    log = st.adb("logcat", "-d")
    check("FATAL EXCEPTION" not in log and f"ANR in {st.PKG}" not in log, "no crash, no ANR")
    print("FAILED:", f.FAILED or "none")
    ma.stop()


if __name__ == "__main__":
    main()
