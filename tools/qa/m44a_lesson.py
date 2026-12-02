"""M4.4a: lesson and exercise screens, and who narrates them. Read-only emulator, QA app's own data.

    .tools/comfy_env/.venv/Scripts/python tools/qa/m44a_lesson.py <apk> [gallery|narration|vocab|offline|release ...]
"""
import json
import os
import re
import sys
import threading
import time
from http.server import ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import autoplay  # noqa: E402
import m43_fixes as f  # noqa: E402
import m43_path as mq  # noqa: E402
import m43d_voices as v  # noqa: E402
import m4_app as ma  # noqa: E402
import m4_previews as mp  # noqa: E402
import stability as st  # noqa: E402
from m43_fixes import check, keep, miss, press, texts  # noqa: E402

f.LABEL = "m44a"
has = v.has
FR = json.loads((v.ASSETS / "voices" / "fr.json").read_text(encoding="utf-8"))
NARRATOR = {t: c for c, ts in FR.get("narrators", {}).items() for t in ts}
KINDS = ("Which one is", "What does", "How do you", "Tap the matching", "Translate this", "Write the translation", "Fill in the blank", "Tap what you hear", "Say this")
SHOTS, BOXES, COUNT = {}, {}, {}


def watch(tag):
    """Plays the open lesson; keeps a picture of every kind of exercise before and after the answer, and where its parts are."""
    more, scrolled, same = [None], [None], [None, 0]

    def send(*a):
        if a[:3] == ("shell", "input", "tap") and more[0]:
            (q, b), x, y = more[0], int(a[3]), int(a[4])
            if b[0] <= x <= b[2] and b[1] <= y <= b[3]:
                scrolled[0] = q  # the arrow over the answer was tapped: this question is scrolled, and not "moved"
                print("  (the tap met the arrow)", q)
        return mq.guarded_adb(*a)

    def dump():
        out = f.dump()
        ts = [n["text"] for n in out]
        at = next((i for i, t in enumerate(ts) if t.startswith(KINDS)), None)
        q = ts[at:at + 2] if at is not None else None
        arrow = next((n["b"] for n in out if n["desc"] == "Show more"), None)
        more[0] = (q, arrow) if arrow else None
        step = next((i for i, n in enumerate(out) if "left" in n["text"]), None)
        if q is None and scrolled[0] and step is not None and "Continue" not in ts:  # scrolled away: the player still needs the question
            q = scrolled[0]
            gone = [{"text": x, "desc": "", "b": (0, 0, 0, 0), "edit": False} for x in q]
            out = out[:step + 1] + gone + [n for n in out[step + 1:] if n["text"] != q[1]]
            return out
        if q:
            same[:] = [q, same[1] + 1 if same[0] == q else 1]
            if same[1] > 6 and arrow and "Continue" not in ts:  # the answer is below what is seen
                scrolled[0] = q; same[1] = 0
                st.send("tap", str((arrow[0] + arrow[2]) // 2), str((arrow[1] + arrow[3]) // 2)); time.sleep(1)
                return dump()
        kind = next((k for k in KINDS if any(t.startswith(k) for t in ts)), None)
        if kind:
            graded = "Continue" in ts
            key = (tag, kind, "after" if graded else "before")
            if key not in SHOTS:
                time.sleep(.4)
                SHOTS[key] = keep(f"{tag}-{kind.split()[0]}-{kind.split()[-1]}-{key[2]}")
            head = next((n["b"] for n in out if n["text"].startswith(kind)), None)
            if head and q != scrolled[0]:
                BOXES.setdefault((tag, kind), set()).add(head[:2])
            w, h = mq.wh()
            below = [n for n in out if head and n["b"][1] >= head[3] and n["b"][3] < h * .86]
            if kind == "Tap the matching":  # a word broken inside itself would need a second line
                one = {n["b"][3] - n["b"][1] for n in below if n["text"] and " " not in n["text"]}
                if one and max(one) > min(one) * 1.3:
                    check(False, f"{tag}: a word is broken {[(n['text'], n['b']) for n in below if n['text']]}")
            cards = [n["b"] for n in below if n["c"] and n["desc"] != "Show more"] if kind == "Which one is" and not graded and "Show more" not in [n["desc"] for n in out] else []
            if len(cards) == 4:
                COUNT[tag] = COUNT.get(tag, 0) + 1
                if len({b[3] - b[1] for b in cards}) > 1 or len({b[2] - b[0] for b in cards}) > 1 or len({b[0] for b in cards}) != 2 or len({b[1] for b in cards}) != 2:
                    check(False, f"{tag}: picture tiles differ {cards}")
            for n in out:
                if n["b"][0] < 0 or n["b"][2] > w:
                    check(False, f"{tag} {kind}: outside the screen {n}")
        return out
    autoplay.adb, autoplay.dump = send, dump
    sys.argv = ["autoplay", str(st.ROOT / "content-packs/build/fr-en-s01.json"), "200"]
    for _ in range(10):
        try:
            autoplay.main(check_devices=False)
            break
        except (StopIteration, KeyError):
            time.sleep(1)
    time.sleep(1.2)


def begin(db, setup):
    db.write(setup); ma.launch()
    mq.R().tap("Start lesson", scroll=5); time.sleep(1.5)


CASES = (("light", "light", None, "1.0", {}), ("dark", "dark", None, "1.0", {}), ("small-large", "light", "720x1280", "1.3", {}), ("largest", "dark", None, "2.0", {}), ("contrast", "light", None, "1.0", {"contrast": True, "reduceMotion": True}))


def gallery(db):
    only = os.environ.get("CASES")
    for tag, theme, size, font, extra in [c for c in CASES if not only or c[0] in only.split(",")]:
        if size:
            st.adb("shell", "wm", "size", size); st.adb("shell", "wm", "density", "320")
        st.adb("shell", "settings", "put", "system", "font_scale", font); time.sleep(2)
        begin(db, mq.course(extra=2, theme=theme, autoplay=False, **extra))
        SHOTS[(tag, "intro", "1")] = keep(f"{tag}-intro")
        check(any(t == "Start" for t in texts()), f"{tag}: Start in view")
        press("Start"); time.sleep(.6)
        try:
            miss(1)
        except StopIteration:
            print("  (first answer not a visible choice at this size)")
        watch(tag); check(any("Part 1 of 3 complete" in t for t in texts()), f"{tag}: part 1 played to its end")
        if press("Continue to part 2"):
            time.sleep(1.2); press("Start"); time.sleep(.6); watch(tag); check(any("Part 2 of 3 complete" in t for t in texts()), f"{tag}: part 2 played to its end")
        # the same heading never moves between questions of a kind, or after an answer
        moved = {k[1]: b for k, b in BOXES.items() if k[0] == tag and len(b) > 1}
        check(not moved, f"{tag}: nothing shifts between questions or after an answer {moved}")
        check(COUNT.get(tag, 0) > 0 or tag == "small-large", f"{tag}: picture tiles measured {COUNT.get(tag, 0)} times, all equal unless said above")
        items = [(f"{k[1]} {k[2]} · {tag}"[:34], im) for k, im in SHOTS.items() if k[0] == tag]
        mp.sheet(f"m44a-{tag}", items, .32 if not size else .44, 6)
        st.adb("shell", "wm", "size", "reset"); st.adb("shell", "wm", "density", "reset"); st.adb("shell", "settings", "put", "system", "font_scale", "1.0"); time.sleep(2)


def narration(db):
    """A whole lesson with automatic sound: every French word by its narrator, nothing by the phone, nothing at once."""
    db.write(mq.course(autoplay=True)); ma.launch(); v.clear()
    mq.R().tap("Start lesson", scroll=3); time.sleep(1.5)
    n = [x for x in st.nodes() if x["d"].startswith("Hear: ") and x["c"]]
    for x in n[:2]:
        word = x["d"][6:]; v.clear(); f.tap(x); e = v.wait(lambda e: any(q[0] == "started" for q in e), 4)
        s = next((q for q in e if q[0] == "started"), None)
        check(s and s[2] == word and s[1] == NARRATOR.get(word), f"start page, {word}: {s}")
    press("Start"); time.sleep(.5); f.play()
    press("Continue to part 2"); time.sleep(1.2); f.play()
    e = v.log()
    said = [x for x in e if x[0] == "started"]
    print("  spoken:", [(x[1], x[2]) for x in said])
    check(len(said) > 8 and all(x[1] == NARRATOR.get(x[2]) for x in said), f"{len(said)} recordings, each by its narrator")
    check(not any(x[0] == "phone" for x in e), "nothing by the phone")
    check(v.overlaps(e) == 0, "never two at once")
    check(has("Lesson complete!") and (has("+10") or has("+15")), "lesson complete, XP once at the end")
    f.finish()


def vocab(db):
    items = []
    for theme in ("light", "dark"):
        db.write(mq.course(theme=theme, autoplay=False)); ma.launch(); r = mq.R()
        r.tap("Learn"); r.tap("Level 1 · Bonjour!", exact=False)
        for _ in range(14):
            n = next((x for x in st.nodes() if x["t"].endswith(" bonjour") and 300 < x["b"][1] < mq.wh()[1] * .8), None)
            if n:
                break
            mq.swipe(.3)
        f.tap(n); time.sleep(1); items.append((f"word · {theme}", keep(f"vocab-{theme}")))
        v.clear(); press("Play slowly"); e = v.wait(lambda e: any(x[0] == "started" for x in e), 4)
        check(any(x[0] == "started" and x[2] == "bonjour" and x[1] == NARRATOR["bonjour"] for x in e), f"word page, slow: {e[:2]}")
    mp.sheet("m44a-vocab", items, .36)


def tutor(db):
    v.tutor(db)


def release(_):
    st.adb("shell", "pm", "clear", st.PKG); ma.launch()
    check("DEBUGGABLE" not in st.adb("shell", "dumpsys", "package", st.PKG), "release build")
    for _ in range(9):
        if "Start lesson" in texts():
            break
        if has("What do you want to learn"):
            press("French")
        press("Get started", "Continue", "Next", "Start learning", "Let.s go!?", wait=2)
    press("Start lesson"); time.sleep(2); keep("rel-intro")
    n = next(x for x in st.nodes() if x["d"].startswith("Hear: ") and x["c"] and x["b"][3] - x["b"][1] >= 125)
    # A word is over in half a second: tap and look in one shell command, several times.
    x, y = (n["b"][0] + n["b"][2]) // 2, (n["b"][1] + n["b"][3]) // 2
    uid = re.search(r"appId=(\d+)", st.adb("shell", "dumpsys", "package", st.PKG))[1]
    seen = st.adb("shell", f"input tap {x} {y}; for i in 1 2 3 4 5 6; do dumpsys audio | grep 'u/pid:{uid}/' | grep 'state:started'; echo ===; done").split("===")
    count = [sum("AudioPlaybackConfiguration" in l for l in part.splitlines()) for part in seen]
    check(max(count) == 1 and all("MediaPlayer" in p for p in seen if p.strip()), f"start page: exactly one recording sounds {count}")
    press("Start"); time.sleep(.5); miss(1); watch("rel")
    check(has("Part 1 of 2 complete") and not has("XP earned"), "part 1, no XP")
    press("Continue to part 2"); time.sleep(1.5); press("Start"); time.sleep(.5); watch("rel"); keep("rel-done")
    check(has("Lesson complete!") and has("+10"), "lesson complete, +10 once")
    acc = next(t for t in texts() if re.fullmatch(r"\d+%", t)); check(acc != "100%", f"accuracy counts the first answers: {acc}")
    f.finish(); st.adb("shell", "am", "force-stop", st.PKG); ma.launch()
    check(has("10 of 20 XP") and has("lesson 2 of 5"), "kept after a restart")
    print("  memory", v.mem(), "MB")


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    st.require_isolated()
    apk, want = sys.argv[1], sys.argv[2:]
    threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", 8799), st.Stub).serve_forever, daemon=True).start()
    mp.RAW.mkdir(parents=True, exist_ok=True)
    st.adb("uninstall", st.PKG); time.sleep(5); st.adb("install", apk, check=True); st.adb("logcat", "-G", "8M"); v.clear()
    ma.launch(); time.sleep(8)
    db = ma.Db() if "release" not in want else None
    stalls, broken = [], False
    for w in want:
        print("==", w, flush=True)
        try:
            {"gallery": gallery, "narration": narration, "vocab": vocab, "tutor": tutor, "release": release}[w](db)
        except (st.Blocked, StopIteration, KeyError, TypeError, ValueError, AttributeError) as e:
            check(False, f"{w} stopped: {e!r} {texts()[:14]}")
        full = st.adb("logcat", "-d")
        stalls += [int(x) for x in re.findall(r"QaStall\s*\(\s*\d+\): (\d+) ms", full)]
        broken |= "FATAL EXCEPTION" in full or f"ANR in {st.PKG}" in full
    check(not broken, "no crash, no ANR")
    print("stalls over 1 s:", sum(x > 1000 for x in stalls), "| worst", max(stalls, default=0), "ms")
    print("FAILED:", f.FAILED or "none")
    ma.stop()


if __name__ == "__main__":
    main()
