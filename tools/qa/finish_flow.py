"""Leaving a session must land on a drawn screen, never on a blank one (phone report of 2026-11-29).

Same protections as stability.py. Checks the page itself before touching any tab, because tapping a tab would repair it.
    python tools/qa/finish_flow.py <apk> [--full]     --full also plays a review and a lesson through the reward pages; --lesson only the lesson
"""
import subprocess
import sys
import threading
import time
from http.server import ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import completion as co  # noqa: E402
import stability as st  # noqa: E402

TABS = {"Home", "Learn", "Practice", "Tutor", "Me"}


def blank() -> bool:
    time.sleep(2)
    return not ({n["t"] for n in st.nodes() if n["t"]} - TABS)


def shot(name: str):
    (st.OUT / f"{name}.png").write_bytes(subprocess.run(["adb", "-s", st.DEV, "exec-out", "screencap", "-p"], capture_output=True).stdout)


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    st.require_isolated()
    threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", 8799), st.Stub).serve_forever, daemon=True).start()
    st.adb("uninstall", st.PKG); time.sleep(5); st.adb("install", sys.argv[1], check=True)
    bad = 0

    def fresh():
        st.adb("shell", "am", "force-stop", st.PKG); time.sleep(1)
        st.adb("shell", "am", "start", "-W", "-n", f"{st.PKG}/com.multilingo.app.MainActivity"); time.sleep(5)
        return st.Run()

    def report(name, b):
        nonlocal bad
        bad += b
        print(f"{name}: {'BLANK' if b else 'ok'}", flush=True)

    for i in range(0 if "--lesson" in sys.argv else 3):
        r = fresh()
        r.tap("Start lesson", scroll=2); time.sleep(2); r.back(); r.tap("Quit")
        report(f"quit lesson {i + 1}", blank())
    r = fresh()  # impatient: two Back presses on a pushed screen
    r.tap("Me"); r.tap("Progress and achievements")
    n = r.find("Back")
    if n:
        x, y = (n["b"][0] + n["b"][2]) // 2, (n["b"][1] + n["b"][3]) // 2
        st.adb("shell", f"if {st.FOCUS}; then input tap {x} {y} & input tap {x} {y} & input tap {x} {y}; wait; fi")
        report("triple tap on Back", blank())
    if "--full" in sys.argv or "--lesson" in sys.argv:
        for what in ("Start lesson",) if "--lesson" in sys.argv else ("Review now", "Start lesson"):
            r = fresh()
            r.tap(what, scroll=2); time.sleep(2)
            if not co.play(r):
                report(f"{what}: never reached the result", True); continue
            for page in range(5):
                shot(f"reward-{what.split()[1]}-{page + 1}")
                n = next((n for n in st.nodes() if n["t"] == "Continue"), None)
                if n is None or {x["t"] for x in st.nodes()} >= TABS:
                    break
                r.point(n); time.sleep(1.8)
            report(f"after {what}", blank())
    log = st.adb("logcat", "-d")
    print("crash", log.count("FATAL EXCEPTION"), "| blank screens", bad)
    st.adb("shell", "am", "force-stop", st.PKG)


if __name__ == "__main__":
    main()
