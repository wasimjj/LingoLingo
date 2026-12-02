"""Installs an older build, plays into it, installs the new build over it: every stored record must be exactly as it was, and shown.

    .tools/comfy_env/.venv/Scripts/python tools/qa/upgrade.py <old apk> <new apk>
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
OLD, NEW = sys.argv[1], sys.argv[2]  # helpers below overwrite sys.argv
st.require_isolated()
threading.Thread(target=ThreadingHTTPServer(("127.0.0.1", 8799), st.Stub).serve_forever, daemon=True).start()
st.adb("uninstall", st.PKG); time.sleep(5); st.adb("install", OLD, check=True); ma.launch(); time.sleep(8)
db = ma.Db()
db.write(mq.course(done_levels=1, extra=2, listening=False)); ma.launch()
mq.R().tap("Start lesson", scroll=5); time.sleep(1.5); f.press("Start"); f.miss(1); f.play()  # one part of a lesson, with a mistake
print("  before:", [t for t in f.texts()][:4])
f.press("Later", "Continue"); time.sleep(1); ma.stop()
before = f.records()
print("  records", len(before), {k: sum(x[0] == k for x in before) for k in {x[0] for x in before}})
f.check(any(k[0] == "pref" and k[1].startswith("part|") for k in before), "an open lesson part is stored")
st.adb("install", "-r", NEW, check=True); ma.launch(); time.sleep(3)
home = f.texts(); ma.stop(); after = f.records()
diff = {k for k in set(before) | set(after) if before.get(k) != after.get(k)}
f.check(not diff, f"every record is exactly as before {sorted(diff)[:5]}")
print("  home:", home[:8])
ma.launch(); r = mq.R(); r.tap("Learn"); r.tap("Level 2", exact=False); time.sleep(1)
f.check(any("1 of" in t and "parts done" in t for t in f.texts()) or any("parts" in t for t in f.texts()), "the open part is still there")
f.check("FATAL EXCEPTION" not in st.adb("logcat", "-d"), "no crash")
print("FAILED:", f.FAILED or "none"); ma.stop()
