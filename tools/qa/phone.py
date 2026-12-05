"""Physical-phone checks, in the separate QA app only (com.multilingo.app.qa, its own data): input is sent only while it
has focus, so the phone's real MultiLingo app and its progress are never touched.

    .tools/comfy_env/.venv/Scripts/python tools/qa/phone.py <serial> speak     # play a lesson up to its first speaking question
"""
import sys
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import stability as st  # noqa: E402

st.DEV = sys.argv[1]
sys.stdout.reconfigure(encoding="utf-8")


def texts():
    return [n["t"] for n in st.nodes() if n["t"]]


def tap(n):
    st.send("tap", str((n["b"][0] + n["b"][2]) // 2), str((n["b"][1] + n["b"][3]) // 2))


def find(ns, *names):
    return next((n for n in ns if n["t"] in names), None)


def to_speaking(limit=250):
    """Answers anything until a speaking question shows. Answers may be wrong: this is the QA app's own data."""
    for _ in range(limit):
        ns = st.nodes()
        ts = [n["t"] for n in ns]
        if any(t.startswith("Say this") for t in ts):
            return True
        if (n := find(ns, "Start", "Continue", "Start lesson", "Continue to part 2", "Continue to part 3")) is not None:
            tap(n); time.sleep(1.2); continue
        check = find(ns, "Check")
        if check:
            field = next((n for n in ns if n["k"].endswith("EditText")), None)
            if field:
                tap(field); st.send("text", "x"); st.send("keyevent", "4")
            else:
                opts = [n for n in ns if n["c"] and n["e"] and n["t"] not in ("Check", "Slower", "Normal speed", "Play slowly", "Can't listen now") and n["b"][3] < check["b"][1]
                        and n["b"][1] > ns[0]["b"][1] + 300]
                if opts:
                    tap(opts[-1])
            time.sleep(.4)
            tap(find(st.nodes(), "Check") or check); time.sleep(1); continue
        if any(t.startswith("Tap the matching") for t in ts):  # match pairs: every left word against every right word
            i = next(i for i, t in enumerate(ts) if t.startswith("Tap the matching"))
            cards = [n for n in ns[i + 1:] if n["t"]]
            w = ns[0]["b"][2]
            left = [n for n in cards if (n["b"][0] + n["b"][2]) // 2 < w // 2]
            right = [n for n in cards if (n["b"][0] + n["b"][2]) // 2 >= w // 2]
            for a in left:
                for b in right:
                    tap(a); tap(b)
            continue
        time.sleep(1)
    print("stuck:", texts()[:20])
    return False


if __name__ == "__main__":
    if "speak" in sys.argv:
        st.adb("shell", "am", "force-stop", st.PKG)
        st.adb("shell", "am", "start", "-W", "-n", f"{st.PKG}/com.multilingo.app.MainActivity"); time.sleep(5)
        r = st.Run()
        r.tap("Start lesson", scroll=3)
        time.sleep(2)
        print("speaking question:", to_speaking())
        print(texts()[:20])
