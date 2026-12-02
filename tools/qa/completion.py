"""Finishes a whole review in the QA app, kills the app the moment the result appears, and checks the saved records.

Same protections as stability.py (read-only emulator, input only while the QA app has focus).
    python tools/qa/completion.py <apk>
"""
import json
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
import stability as st  # noqa: E402


def rows(name: str) -> dict:
    d = Path(tempfile.mkdtemp())
    for f in ("multilingo.db", "multilingo.db-journal"):
        r = subprocess.run(["adb", "-s", st.DEV, "exec-out", "run-as", st.PKG, "cat", f"databases/{f}"], capture_output=True)
        if r.returncode == 0 and b"No such file" not in r.stdout[:80]:
            (d / f).write_bytes(r.stdout)
    c = sqlite3.connect(d / "multilingo.db")
    out = {(k, key): json.loads(data) for k, key, data in c.execute("select kind, key, data from record where deleted = 0")}
    c.close()
    print(name, {k: sum(x[0] == k for x in out) for k in ("xp", "srs", "lesson", "level_test", "mistake", "scenario")})
    return out


def play(r: "st.Run") -> bool:
    for i in range(160):
        ns = st.nodes()
        texts = {n["t"] for n in ns}
        if any("complete" in t.lower() and len(t) < 30 for t in texts) and "Continue" in texts:
            return True
        low = {n["t"].lower(): n for n in ns if n["t"]}
        if "continue" in low:
            r.point(low["continue"]); time.sleep(0.3)
        elif "start" in low and "before you start" in low:  # the lesson's start page
            r.point(low["start"]); time.sleep(1.5)
        elif any(t.startswith("can't") for t in low):
            r.point(next(n for t, n in low.items() if t.startswith("can't"))); time.sleep(0.3)
        elif "check" in low:
            f = next((n for n in ns if n["k"].endswith("EditText")), None)
            if f:
                r.point(f); st.send("text", "x")
                if "mInputShown=true" in st.adb("shell", "dumpsys", "input_method"):
                    r.back()
                ck = next((n for n in st.nodes() if n["t"] == "Check"), None)
            else:
                ck = low["check"]
                opts = [n for n in ns if n["c"] and n["e"] and n["b"][1] > 560 and n["b"][3] <= ck["b"][1] - 20]
                if not opts:
                    print("no options:", sorted(texts)); return False
                r.point(opts[-1]); time.sleep(0.2)
            if ck:
                r.point(ck); time.sleep(0.3)
        else:  # match pairs
            cards = [n for n in ns if n["c"] and n["b"][1] > 400]
            left = [n for n in cards if n["b"][2] <= 545]
            right = [n for n in cards if n["b"][0] >= 535]
            for a in left:
                for b in right:
                    r.point(a); r.point(b)
            time.sleep(0.6)
    print("stuck on:", sorted(n["t"] for n in st.nodes() if n["t"]))
    return False


def main():
    st.require_isolated()
    threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", 8799), st.Stub).serve_forever, daemon=True).start()
    start = lambda: (st.adb("shell", "am", "start", "-W", "-n", f"{st.PKG}/com.multilingo.app.MainActivity"), time.sleep(8))
    st.adb("uninstall", st.PKG); time.sleep(5); st.adb("install", sys.argv[1], check=True); start()
    before = rows("before   ")
    r = st.Run()
    st.adb("logcat", "-c")
    r.tap("Review now", scroll=2)
    t = time.time()
    finished = play(r)
    print("reached result screen:", finished, f"({time.time() - t:.0f} s)")
    st.adb("shell", "am", "force-stop", st.PKG)  # at once: what the learner saw as finished must already be on disk
    after = rows("after kill")
    xp = [k for k in after if k[0] == "xp" and k not in before]
    changed = lambda kind: sorted(k[1] for k in after if k[0] == kind and after[k] != before.get(k))
    same = lambda kind: {k: v for k, v in before.items() if k[0] == kind} == {k: v for k, v in after.items() if k[0] == kind}
    print("new XP events:", len(xp), [after[k] for k in xp])
    print("review items rescheduled:", len(changed("srs")), "| lost rows:", len([k for k in before if k not in after and k[0] != "mistake"]))
    print("lessons, tests, scenarios unchanged:", same("lesson") and same("level_test") and same("scenario"))
    st.adb("shell", "am", "force-stop", st.PKG); start()
    again = rows("restarted ")
    print("restart changes nothing:", {k: v for k, v in again.items()} == {k: v for k, v in after.items()})
    log = st.adb("logcat", "-d", "-v", "time")
    stalls = [int(m[1]) for m in re.finditer(r"QaStall\s*\(\s*\d+\): (\d+) ms", log)]
    print("stalls while playing, saving and restarting:", stalls, "| ANR:", log.count(f"ANR in {st.PKG}"), "| crash:", log.count("FATAL EXCEPTION"))
    st.adb("shell", "am", "force-stop", st.PKG)


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
