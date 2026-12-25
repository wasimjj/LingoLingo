"""Interface-language check on the EMULATOR (WP9a). Non-destructive: it does not clear app data.

1. Reads the home screen (English default) and the course/progress shown.
2. Me → Profile and languages → App interface → en-XA (pseudo-locale, debug builds only).
3. Screenshots the translated home screen, force-stops the app, relaunches it, screenshots again
   (persistence after restart).
4. Checks the course, level and XP are unchanged, then switches the interface back to English.

Usage: .tools/comfy_env/.venv/Scripts/python tools/qa/locale_check.py [en-XA|ar-XB]
Screenshots go to qa-evidence/m3-wp9a/ (git-ignored).
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "qa-evidence" / "m3-wp9a"
PKG = "com.dgs.learn.languages"
TAG = sys.argv[1] if len(sys.argv) > 1 and sys.argv[1] in ("en-XA", "ar-XB") else "en-XA"


def device() -> str:
    lines = subprocess.run(["adb", "devices"], capture_output=True, text=True, check=True).stdout.splitlines()
    emus = [l.split("\t")[0] for l in lines[1:] if l.endswith("\tdevice") and l.startswith("emulator-")]
    if not emus:
        sys.exit("Refusing: no emulator connected.")
    return emus[0]


DEV = device()


def adb(*a, binary=False):
    r = subprocess.run(["adb", "-s", DEV, *a], capture_output=True, check=True)
    return r.stdout if binary else r.stdout.decode(errors="replace")


def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("exec-out", "cat", "/sdcard/ui.xml")
    out = []
    for n in ET.fromstring(xml[xml.index("<"):]).iter("node"):
        x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
        out.append({"text": n.get("text") or "", "desc": n.get("content-desc") or "", "click": n.get("clickable") == "true",
                    "x": (x1 + x2) // 2, "y": (y1 + y2) // 2, "y1": y1})
    return out


def tap(n):
    adb("shell", "input", "tap", str(n["x"]), str(n["y"]))
    time.sleep(1.5)


def find(pred, what):
    for _ in range(3):
        hits = [n for n in nodes() if pred(n)]
        if hits:
            return hits
        adb("shell", "input", "swipe", "540", "1800", "540", "900", "400")
        time.sleep(1)
    sys.exit(f"Not found: {what}")


def shot(name):
    (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", binary=True))


def texts():
    return " | ".join(n["text"] for n in nodes() if n["text"])


def launch():
    adb("shell", "am", "start", "-n", f"{PKG}/com.multilingo.app.MainActivity")
    time.sleep(3)


def facts(t: str):
    """Course data and progress on the home screen: lesson title, CEFR tag, XP numbers (language-independent)."""
    return {"cefr": re.findall(r"(Pre-A1|A1\.\d|A2\.\d)", t)[:1], "lesson": "Saying hello" in t or "Bonjour" in t,
            "numbers": re.findall(r"\b\d+\b", t)[:4]}


RTL = {"on": False}


def tabs():
    """Bottom tabs in logical order (Home … Me): five equal slots on the navigation bar, mirrored in RTL.
    (uiautomator does not report the selected tab as clickable, so positions are computed.)"""
    w = int(re.search(r"(\d+)x(\d+)", adb("shell", "wm", "size")).group(1))
    ys = [n["y"] for n in nodes() if n["y1"] > 2100 and n["click"]]
    y = ys[0] if ys else 2230
    t = [{"x": int(w * (k + 0.5) / 5), "y": y} for k in range(5)]
    return t[::-1] if RTL["on"] else t


def open_profile():
    tap(tabs()[-1])  # Me
    cards = [n for n in nodes() if n["click"] and 300 < n["y1"] < 2000]
    tap(cards[1])  # second card: Profile and languages


def pick_ui_language(current_label: str, option_pred, label: str):
    btn = find(lambda n: n["text"] == current_label or (n["text"].startswith(current_label + " ·")), f"interface button {current_label}")
    # The interface picker is the second language button (after Native language).
    tap(btn[-1] if current_label in ("en-XA", "ar-XB") else btn[1])
    tap(find(option_pred, label)[-1])
    time.sleep(3)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    adb("shell", "am", "force-stop", PKG)
    launch()
    before = texts()
    shot("1-home-default")
    assert "Welcome back" in before or "Hi," in before, "English home screen expected first"
    print("default:", facts(before))

    open_profile()
    pick_ui_language("English", lambda n: n["text"] == TAG, TAG + " option")
    RTL["on"] = TAG == "ar-XB"
    adb("shell", "input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
    adb("shell", "input", "keyevent", "KEYCODE_BACK"); time.sleep(1)
    tap(tabs()[0])  # Home tab
    switched = texts()
    shot(f"2-home-{TAG}")
    assert "Welcome back" not in switched, "interface text should be pseudo-localised"

    adb("shell", "am", "force-stop", PKG)
    launch()
    restarted = texts()
    shot(f"3-home-{TAG}-after-restart")
    assert "Welcome back" not in restarted, "interface language should persist after restart"
    print("after switch + restart:", facts(restarted))
    assert facts(before) == facts(restarted), "course data and progress must not change"

    for i, name in enumerate(["learn", "practice", "tutor", "me"], start=1):  # every tab in this language
        tap(tabs()[i])
        shot(f"4-{TAG}-{name}")
    open_profile()
    shot(f"4-{TAG}-profile")
    pick_ui_language(TAG, lambda n: "English" in n["text"], "English option")
    RTL["on"] = False
    adb("shell", "am", "force-stop", PKG)
    launch()
    back = texts()
    shot("5-home-back-to-english")
    assert "Welcome back" in back or "Hi," in back, "English restored"
    print("restored:", facts(back))
    print("OK: default English, switch, persistence, course/progress unchanged, restored.")


if __name__ == "__main__":
    main()
