"""Screenshots of the REAL screens in light and dark, from the QA app's own database (read-only emulator, see stability.py).

Each state is written into the QA app's records the way the app stores them, then the app is started normally and reads it.
    .tools/comfy_env/.venv/Scripts/python tools/qa/m4_app.py <apk>
"""
import datetime
import json
import sqlite3
import subprocess
import sys
import tempfile
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import m4_previews as mp  # noqa: E402
import stability as st  # noqa: E402

TODAY = datetime.date.today()
TMP = Path(tempfile.mkdtemp()) / "multilingo.db"


def adb(*a):
    return subprocess.run(["adb", "-s", st.DEV, *a], capture_output=True)


def stop():
    st.adb("shell", "am", "force-stop", st.PKG); time.sleep(.8)


def launch():
    st.adb("shell", "am", "start", "-W", "-n", f"{st.PKG}/com.multilingo.app.MainActivity"); time.sleep(6)


class Db:
    """Edits the QA app's database while it is stopped. `base` is the untouched copy every state starts from."""

    def __init__(self):
        stop()
        self.base = adb("exec-out", "run-as", st.PKG, "cat", "databases/multilingo.db").stdout
        self.prefs = {}

    def write(self, sql_steps):
        stop()
        TMP.write_bytes(self.base)
        c = sqlite3.connect(TMP)
        sql_steps(c)
        c.commit(); c.close()
        adb("push", str(TMP), "/data/local/tmp/qa.db")
        adb("shell", f"run-as {st.PKG} cp /data/local/tmp/qa.db databases/multilingo.db; run-as {st.PKG} rm -f databases/multilingo.db-journal; rm /data/local/tmp/qa.db")


def put(c, kind, key, data):
    c.execute("insert or replace into record values(?,?,?,0,?,1)", (kind, key, json.dumps(data), 1_800_000_000_000))


def settings(c, theme, goal=20, **extra):
    put(c, "pref", "settings", {"goal": goal, "autoplay": False, "theme": theme.upper(), **extra})
    put(c, "pref", "profile", {"name": "", "onboarded": True, "active_course": "fr"})


def early(c):
    """A learner in level 1, unit 2: 7 lessons done."""
    c.execute("delete from record where kind in ('lesson','level_test','xp','mistake','srs','achievement')")
    for u, n in ((1, 5), (2, 2)):
        for k in range(1, n + 1):
            put(c, "lesson", f"fr|fr.l01.u{u}.k{k}", {"n": 1, "best": 90, "last": str(TODAY - datetime.timedelta(days=2))})
    for d in (3, 2, 1):
        put(c, "xp", f"y{d}", {"xp": 20, "day": str(TODAY - datetime.timedelta(days=d)), "source": "Lesson", "course": "fr"})
    for i, w in enumerate(["bonjour", "salut", "bonsoir", "merci", "oui", "non", "madame", "monsieur", "pardon", "de-rien"]):
        put(c, "srs", f"fr|fr.v.{w}", {"interval": 3, "ease": 2.5, "reps": 3 if i % 2 else 1, "lapses": 0,
            "due": str(TODAY + datetime.timedelta(days=0 if i < 6 else 4)), "last": str(TODAY - datetime.timedelta(days=3))})


def today(c, xps, lessons=0, items=0):
    for i, x in enumerate(xps):
        put(c, "xp", f"t{i}", {"xp": x, "day": str(TODAY), "source": "c", "course": "fr"})
    for k in range(lessons):
        put(c, "lesson", f"fr|fr.l01.u2.k{2 - k}", {"n": 1, "best": 90, "last": str(TODAY)})
    for w in ["bonjour", "salut", "bonsoir", "merci", "oui", "non", "madame", "monsieur"][:items]:
        put(c, "srs", f"fr|fr.v.{w}", {"interval": 3, "ease": 2.5, "reps": 3, "lapses": 0, "due": str(TODAY + datetime.timedelta(days=3)), "last": str(TODAY)})


def main():
    st.require_isolated()
    mp.RAW.mkdir(parents=True, exist_ok=True); mp.OUT.mkdir(parents=True, exist_ok=True)
    st.adb("uninstall", st.PKG); time.sleep(5); st.adb("install", sys.argv[1], check=True)
    st.adb("logcat", "-c")
    launch()
    db = Db()
    r = st.Run()
    only = sys.argv[2:]
    want = lambda n: not only or n in only

    def shots(name, setup, steps, themes=("light", "dark"), pages=1, **extra):
        if not want(name):
            return []
        out = []
        for t in themes:
            db.write(lambda c: (early(c), setup(c), settings(c, t, **extra)))
            launch()
            steps()
            time.sleep(3)
            for i, p in enumerate(mp.pages(pages)):
                p.save(mp.RAW / f"app-{name}-{t}-{i + 1}.png")
                out.append((f"{name.replace('-', ' ')} · {t}" + (f" ({i + 1})" if pages > 1 else ""), p))
        print("captured", name, flush=True)
        return out

    goal = lambda: r.tap("See how it counts")
    n = lambda c: None
    a = shots("goal-start", n, goal) + shots("goal-partway", lambda c: today(c, [5], 0, 4), goal, pages=2) + shots("goal-done", lambda c: today(c, [10, 5, 10], 2, 8), goal, pages=2)
    if a:
        mp.sheet("daily-goal", a, .38, 5 if len(a) == 10 else None)
    for name, setup, steps, pages in (
        ("home", lambda c: today(c, [5], 0, 4), lambda: None, 2),
        ("path", n, lambda: r.tap("Learn"), 1),
        ("level", n, lambda: (r.tap("Learn"), r.tap("Level 1 · Bonjour!")), 1),
        ("practice", n, lambda: r.tap("Practice"), 1),
        ("me", n, lambda: r.tap("Me"), 1),
        ("progress", n, lambda: (r.tap("Me"), r.tap("Progress and achievements")), 1),
        ("settings", n, lambda: (r.tap("Me"), r.tap("Settings")), 1),
        ("tutor", n, lambda: r.tap("Tutor"), 1),
        ("lesson", n, lambda: (r.tap("Start lesson", scroll=2), time.sleep(2)), 1),
        ("word", n, lambda: (r.tap("Learn"), r.tap("Level 1 · Bonjour!"), [r.swipe() for _ in range(9)], r.tap("merci", exact=False)), 1),
    ):
        items = shots(name, setup, steps, pages=pages)
        if items:
            mp.sheet(f"app-{name}", items)

    def cafe():
        r.tap("Practice"); r.tap("Ordering at a café", scroll=6)

    def open4(c):
        put(c, "enrollment", "fr", {"explain": "en", "start": 4, "active": True})
    items = shots("cafe-intro", open4, cafe) + shots("cafe-talk", open4, lambda: (cafe(), r.swipe(), r.tap("Start conversation", exact=False, scroll=2, need=False) or r.tap("Start", exact=False)))
    if items:
        mp.sheet("app-conversation", items)
    v = shots("goal-large-text", lambda c: today(c, [5], 0, 4), goal, ("light",), textScale=1.5) + shots("goal-high-contrast", lambda c: today(c, [5], 0, 4), goal, ("dark",), contrast=True) \
        + shots("goal-reduced-motion", lambda c: today(c, [10, 10], 2, 8), goal, ("light",), reduceMotion=True) + shots("home-reduced-motion", n, lambda: None, ("dark",), reduceMotion=True)
    if v:
        mp.sheet("app-accessibility", v)
    log = st.adb("logcat", "-d")
    print("problems", r.problems, "| crash", log.count("FATAL EXCEPTION"), "| ANR", log.count(f"ANR in {st.PKG}"))
    stop()


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
