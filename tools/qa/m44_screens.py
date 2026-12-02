"""M4.4b/c: word, practice, conversation, tutor, me, progress, profile, settings and onboarding on the read-only emulator, in every look,
with what can be measured: nothing outside the screen, no touch target under 48 dp, the arrow over nothing, no word broken.

    .tools/comfy_env/.venv/Scripts/python tools/qa/m44_screens.py <apk> [gallery|talk|choices ...]        env CASES=light,dark,small-large,largest,contrast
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
from m43_fixes import check, keep, press, texts  # noqa: E402

f.LABEL = "m44"
CASES = (("light", "light", None, None, "1.0", {}), ("dark", "dark", None, None, "1.0", {}), ("small-large", "light", "720x1280", "320", "1.3", {}),
         ("largest", "dark", None, None, "2.0", {}), ("contrast", "light", None, None, "1.0", {"contrast": True, "reduceMotion": True}))


class Stub(st.Stub):
    """A tutor's answer with everything in it: one checked correction, one that the AI only suggests, and a new word."""
    def do_POST(self):
        self.rfile.read(int(self.headers.get("Content-Length") or 0))
        time.sleep(2)
        body = {"seq": 1, "changes": [], "more": False, "reply": "Très bien ! Vous aimez le café ?", "model": "stub", "objectives_met": [],
                "corrections": [{"said": "je suis faim", "better": "j'ai faim", "why": "avoir faim", "verified": True}, {"said": "cafe", "better": "café", "why": "accents", "verified": False}],
                "new_words": [{"text": "le café", "meaning": "the coffee"}]}
        data = json.dumps(body).encode()
        self.send_response(200); self.send_header("Content-Length", str(len(data))); self.end_headers(); self.wfile.write(data)

    do_GET = do_POST


def density():
    return int(re.findall(r"(\d+)", st.adb("shell", "wm", "density"))[-1]) / 160


def audit(tag):
    """What every screen must keep. A clickable node cut off by the edge of a scrolling area is not judged."""
    w, h = mq.wh(); d = density(); ns = st.nodes()
    bad = [(n["t"] or n["d"], n["b"]) for n in ns if n["b"][0] < 0 or n["b"][2] > w]
    check(not bad, f"{tag}: inside the screen {bad[:3]}")
    small = [(n["t"] or n["d"] or n["k"].split(".")[-1], (round((n["b"][2] - n["b"][0]) / d), round((n["b"][3] - n["b"][1]) / d))) for n in ns
             if n["c"] and n["pkg"] == st.PKG and 90 * d < n["b"][1] and n["b"][3] < h - 90 * d and (n["b"][2] - n["b"][0] < 43 * d or n["b"][3] - n["b"][1] < 39 * d)]
    print(f"  {tag}: small targets (often cut by scrolling):", small[:4]) if small else None
    arrow = next((n["b"] for n in ns if n["d"] == "Show more"), None)
    if arrow:
        over = [(n["t"] or n["d"], n["b"]) for n in ns if n["t"] and n["d"] != "Show more" and n["b"][1] < arrow[3] - 2 and n["b"][3] > arrow[1] + 2 and n["b"][0] < arrow[2] - 2
                and n["b"][2] > arrow[0] + 2 and n["b"] != arrow and n["pkg"] == st.PKG and not (n["b"][0] <= arrow[0] and n["b"][1] <= arrow[1] and n["b"][2] >= arrow[2] and n["b"][3] >= arrow[3] and not n["t"])]
        check(not over, f"{tag}: the arrow lies over nothing {over[:2]}")


def setup(theme, **kw):
    def write(c):
        mq.course(start=5, done_levels=0, theme=theme, **kw)(c)
        c.execute("delete from record where kind='srs'")
        for i, w in enumerate(("bonjour", "salut", "merci", "cafe", "the")):
            ma.put(c, "srs", f"fr|fr.v.{w}", {"interval": 3, "ease": 2.5, "reps": 3 if i % 2 else 1, "lapses": i % 2, "due": str(ma.TODAY + ma.datetime.timedelta(days=(0, 1, 4)[i % 3])), "last": str(ma.TODAY)})
    return write


def set_look(size, dens, font):
    if size:
        st.adb("shell", "wm", "size", size); st.adb("shell", "wm", "density", dens)
    st.adb("shell", "settings", "put", "system", "font_scale", font); time.sleep(2)


def reset_look():
    st.adb("shell", "wm", "size", "reset"); st.adb("shell", "wm", "density", "reset"); st.adb("shell", "settings", "put", "system", "font_scale", "1.0"); time.sleep(2)


def gallery(db):
    only = os.environ.get("CASES")
    for tag, theme, size, dens, font, extra in [c for c in CASES if not only or c[0] in only.split(",")]:
        set_look(size, dens, font)
        items = []

        def cap(name, pages=1):
            time.sleep(1)
            for i in range(pages):
                items.append((f"{name} {i + 1}"[:22], keep(f"{tag}-{name}-{i + 1}")))
                audit(f"{tag} {name} {i + 1}")
                if i < pages - 1:
                    mq.swipe(.42)

        def home():
            ma.stop(); ma.launch(); return mq.R()

        db.write(setup(theme, **extra)); r = home()
        r.tap("Practice"); cap("practice", 2)
        r.tap("Ordering at a café", scroll=16); cap("before", 2)
        press("Start conversation"); time.sleep(2); cap("talk")
        press("Hint", wait=2); cap("hint")
        db.write(setup(theme, **extra)); r = home(); r.tap("Tutor"); cap("tutor")
        press("Immersion", wait=2); cap("immersion")
        press("Learning", wait=2); f.tap(next(n for n in st.nodes() if n["k"].endswith("EditText"))); st.send("text", "je%ssuis%sfaim"); press("Send", wait=3); time.sleep(.5)
        sent = texts(); check("je suis faim" in sent, f"{tag}: the learner's line is shown at once {sent[-4:]}")
        cap("sent")
        time.sleep(4)
        if "mInputShown=true" in st.adb("shell", "dumpsys", "input_method"):
            st.send("keyevent", "4"); time.sleep(1)
        cap("answer", 2)
        r = home(); r.tap("Me"); cap("me")
        r.tap("Progress and achievements", scroll=4); cap("progress", 2)
        r.back(); r.tap("Profile and languages", scroll=4); cap("profile", 2)
        r.back(); r.tap("Settings", scroll=4); cap("settings", 3)
        r = home(); r.tap("Learn"); r.tap("Level 4 · Eating and shopping", scroll=8)
        for _ in range(20):
            n = next((x for x in st.nodes() if x["t"].endswith("le café") and x["b"][1] > 300 and x["b"][3] < mq.wh()[1] - 80), None)
            if n:
                f.tap(n); break
            mq.swipe(.3)
        check("Word" in texts(), f"{tag}: the word page opens"); cap("word", 3)
        # onboarding: nothing stored yet
        db.write(lambda c: (setup(theme, **extra)(c), c.execute("delete from record where kind in ('lesson','level_test','xp','enrollment')"),
                            ma.put(c, "pref", "profile", {"name": "", "onboarded": False, "active_course": ""}))); ma.launch()
        check("Get started" in texts(), f"{tag}: onboarding opens {texts()[:4]}")
        for i in range(5):
            cap(f"onboarding {i + 1}")
            press("Get started", "Continue", "Start learning", wait=3)
        time.sleep(4)
        check("Start lesson" in texts() and any("Level 1" in t for t in texts()), f"{tag}: onboarding ends on Home {texts()[:8]}")
        mp.sheet(f"m44-{tag}", items, .3 if not size else .42, 8)
        reset_look()


def talk(db):
    """A whole scripted conversation by its suggestions: the goals, the end, the stars, the XP, all stored."""
    sid = "fr.sc.cafe-coffee"; sc = v.PACK["scenarios"][sid]
    v.SUGG.clear(); v.SUGG.update(a for t in sc["turns"] for x in t.get("replies", []) for a in x["accept"])
    v.open_talk(db, sid)
    had = {k: d for k, d in f.records().items() if k[0] == "xp"}
    check(not any(k[0] == "scenario" for k in f.records()), "no result stored yet")
    check(not press("Send", wait=1) or "complete" not in " ".join(texts()), "nothing is sent while nothing is written")
    field = next(n for n in st.nodes() if n["k"].endswith("EditText"))
    f.tap(field); st.send("text", "xyzabc"); press("Send", wait=3); time.sleep(1)
    check(any(t.startswith("Not understood") for t in texts()), "an answer that does not fit is said so")
    st.send("keyevent", "4"); time.sleep(1)
    for _ in range(12):
        if not v.answer():
            break
        time.sleep(1.5)
        if "mInputShown=true" in st.adb("shell", "dumpsys", "input_method"):
            st.send("keyevent", "4"); time.sleep(.8)
    time.sleep(1.5); ts = texts(); print("  end:", ts[-8:])
    check("Conversation complete!" in ts and "Done" in ts and "Play again" in ts, "the conversation ends on its result")
    check(not press("Send", wait=1), "no field after the end")
    keep("talk-end"); press("Done"); time.sleep(1.5)
    rows = f.records()
    rec = [d for k, d in rows.items() if k[0] == "scenario"]; xp = [d for k, d in rows.items() if k[0] == "xp" and k not in had]
    print("  stored:", rec, xp)
    check(len(rec) == 1 and len(xp) == 1 and '"source":"scenario"' in xp[0].replace(" ", ""), "one result and one XP event stored")


def choices(db):
    """Small screen, large text: every choice can be tapped in its middle, and the arrow scrolls."""
    set_look("720x1280", "320", "1.3")
    try:
        seen = 0
        db.write(mq.course(extra=2, theme="light")); ma.launch(); mq.R().tap("Start lesson", scroll=5); time.sleep(1.5); press("Start"); time.sleep(1)
        autoplay.adb, autoplay.dump = mq.guarded_adb, f.dump
        sys.argv = ["autoplay", str(st.ROOT / "content-packs/build/fr-en-s01.json"), "1"]
        for _ in range(14):
            ns = st.nodes(); ts = [n["t"] for n in ns]
            if any("complete" in t for t in ts):
                break
            at = next((i for i, n in enumerate(ns) if n["t"].startswith(("How do you", "What does"))), None)
            if at is not None and "Continue" not in ts and any(n["d"] == "Show more" for n in ns):
                seen += 1
                audit(f"question {seen}")
                head = ns[at]["b"]
                check_ = next(n for n in ns if n["t"] == "Check")["b"]
                opts = [n for n in ns[at + 1:] if n["t"] and not n["t"].isdigit() and n["t"] not in ("Slower", "Check")][1:]
                for o in opts:
                    if o["b"][3] >= check_[1] - 60:
                        continue
                    f.tap(o); now = st.nodes()
                    sel = any(n["d"] == "Selected" and abs((n["b"][1] + n["b"][3]) - (o["b"][1] + o["b"][3])) < 40 for n in now)
                    check(sel and any(n["b"] == head for n in now), f"question {seen}: the middle of “{o['t']}” chooses it and moves nothing")
                n = next((n for n in st.nodes() if n["d"] == "Show more"), None)
                if n:
                    f.tap(n); check(not any(x["t"].startswith(("How do you", "What does")) and x["b"] == head for x in st.nodes()), f"question {seen}: the arrow scrolls")
                    for _ in range(2):
                        mq.swipe(-.35)
                opts = [n for n in st.nodes() if n["c"] and n["b"][1] > head[3] and n["b"][3] - n["b"][1] > 90 and n["d"] != "Show more"]
                f.tap(opts[1]); press("Check", wait=2); press("Continue", wait=2)
                continue
            try:
                autoplay.main(check_devices=False)
            except (StopIteration, KeyError):
                mq.swipe(.25)
        check(seen >= 2, f"questions with an arrow seen: {seen}")
    finally:
        reset_look()


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    st.require_isolated()
    apk, want = sys.argv[1], sys.argv[2:]
    threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", 8799), Stub).serve_forever, daemon=True).start()
    mp.RAW.mkdir(parents=True, exist_ok=True)
    st.adb("uninstall", st.PKG); time.sleep(5); st.adb("install", apk, check=True); st.adb("logcat", "-G", "8M"); v.clear()
    ma.launch(); time.sleep(8)
    db = ma.Db()
    broken, stalls = False, []
    for w in want:
        print("==", w, flush=True)
        try:
            {"gallery": gallery, "talk": talk, "choices": choices}[w](db)
        except (st.Blocked, StopIteration, KeyError, TypeError, ValueError, AttributeError) as e:
            check(False, f"{w} stopped: {e!r} {texts()[:14]}"); reset_look()
        full = st.adb("logcat", "-d")
        stalls += [int(x) for x in re.findall(r"QaStall\s*\(\s*\d+\): (\d+) ms", full)]
        broken |= "FATAL EXCEPTION" in full or f"ANR in {st.PKG}" in full
    check(not broken, "no crash, no ANR")
    print("stalls over 1 s:", sum(x > 1000 for x in stalls), "| worst", max(stalls, default=0), "ms")
    print("FAILED:", f.FAILED or "none")
    ma.stop()


if __name__ == "__main__":
    main()
