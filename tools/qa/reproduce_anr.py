"""Reproduces the ANR of 2026-11-28 21:56: impatient repeated taps on a lesson of the level screen.

Same protections as stability.py. Cold-starts the QA app first, so code is not yet compiled, as for a learner.
    python tools/qa/reproduce_anr.py <apk> [--busy]     --busy: 12 busy loops on the device while tapping, like a fresh boot
"""
import re
import sys
import threading
import time
from http.server import ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import stability as st  # noqa: E402


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    st.require_isolated()
    threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", 8799), st.Stub).serve_forever, daemon=True).start()
    st.adb("uninstall", st.PKG); time.sleep(5); st.adb("install", sys.argv[1], check=True)
    for attempt in range(3):
        st.adb("shell", "am", "force-stop", st.PKG); time.sleep(1)
        st.adb("shell", "am", "start", "-n", f"{st.PKG}/com.multilingo.app.MainActivity")
        time.sleep(25 if attempt == 0 else 8)
        r = st.Run()
        r.tap("Learn"); r.tap("Getting around", scroll=4)
        n = r.find("Stations and streets")
        for _ in range(4):
            if n is None:
                r.swipe(); n = r.find("Stations and streets")
        if n is None:
            print("lesson row not found"); continue
        st.adb("logcat", "-b", "all", "-c")
        x, y = (n["b"][0] + n["b"][2]) // 2, (n["b"][1] + n["b"][3]) // 2
        busy = "for j in 1 2 3 4 5 6 7 8 9 10 11 12; do timeout 14 sh -c 'while :; do :; done' & done; sleep 0.5; " if "--busy" in sys.argv else ""
        # eight impatient taps, 150 ms apart; nothing is sent unless the QA app has focus
        st.adb("shell", f"if {st.FOCUS}; then {busy}for i in 1 2 3 4 5 6 7 8; do input tap {x} {y} & sleep 0.15; done; wait; fi")
        time.sleep(9)
        log = st.adb("logcat", "-d", "-b", "all", "-v", "time")
        stalls = sorted((int(m[1]) for m in re.finditer(r"QaStall\s*\(\s*\d+\): (\d+) ms", log)), reverse=True)
        anr = len(re.findall(rf"am_anr.*{re.escape(st.PKG)},", log))
        print(f"attempt {attempt + 1}: longest freeze {stalls[0] if stalls else 0} ms, all {stalls[:8]}, ANR {anr}")
    st.adb("shell", "am", "force-stop", st.PKG)


if __name__ == "__main__":
    main()
