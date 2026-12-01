"""M4.4a: opens and plays into lessons again and again in ONE process: the start page, Start, a few answers, quit. A crash of the interface showed here once.

    .tools/comfy_env/.venv/Scripts/python tools/qa/m44a_stress.py <apk> [rounds]
"""
import sys
import threading
import time
from http.server import ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import m43_fixes as f  # noqa: E402
import m43_path as mq  # noqa: E402
import m4_app as ma  # noqa: E402
import stability as st  # noqa: E402

sys.stdout.reconfigure(encoding="utf-8")
st.require_isolated()
threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", 8799), st.Stub).serve_forever, daemon=True).start()
st.adb("uninstall", st.PKG); time.sleep(5); st.adb("install", sys.argv[1], check=True); ma.launch(); time.sleep(8)
db = ma.Db()
crashes = done = 0
for theme, extra in (("light", 0), ("dark", 2), ("light", 8)):  # two parts, three parts, a speaking lesson
    db.write(mq.course(extra=extra, theme=theme, autoplay=True)); st.adb("logcat", "-b", "crash", "-c"); ma.launch()
    pid = st.adb("shell", "pidof", st.PKG).strip()
    for i in range(int(sys.argv[2]) if len(sys.argv) > 2 else 8):
        try:
            mq.R().tap("Start lesson", scroll=3); time.sleep(.8)
            if i % 3 == 1:
                mq.swipe(.3); mq.swipe(-.3)
            f.press("Start", wait=4)
            for _ in range(3):  # whatever is asked: the first thing that can be chosen, or skipped
                ns = st.nodes()
                n = next((n for n in ns if n["c"] and n["b"][1] > 500 and n["b"][3] - n["b"][1] > 90 and n["t"] not in ("Check", "Slower") and "🎤" not in n["t"] and not any("🎤" in q["t"] and n["b"][1] <= q["b"][1] < n["b"][3] for q in ns)), None)
                if n:
                    f.tap(n)
                f.press("Check", "Can't speak now", "Can't listen now", wait=1); f.press("Continue", wait=1)
            f.press("Quit lesson", wait=3); f.press("Quit", wait=3); time.sleep(.8)
            done += 1
        except (st.Blocked, KeyError, TypeError) as e:
            print("stopped:", e)
            break
    log = st.adb("logcat", "-b", "crash", "-d")
    n = log.count("FATAL EXCEPTION")
    crashes += n
    same = st.adb("shell", "pidof", st.PKG).strip() == pid
    print(theme, extra, "rounds so far", done, "crashes", n, "same process", same, flush=True)
    if n:
        print(log[:900])
print("CRASHES", crashes, "rounds", done)
