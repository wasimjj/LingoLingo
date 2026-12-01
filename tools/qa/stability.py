"""Controlled stability test (M4.0) on ONE already-running emulator.

It only ever installs, drives and clears the separate QA app `com.multilingo.app.qa` (built with -PqaApp), which fills its
own empty database with a heavy user's records. Two protections keep a person's app and data safe:
- it refuses to run unless the emulator was started with `-read-only` (everything written is discarded on exit);
- every tap, key and text is sent only if the QA app's window has focus at that moment, checked in the same shell command.
Start the emulator with:  emulator -avd MultiLingo_API_34 -read-only -no-snapshot-save
 A local stub server answers
sync and AI requests slowly (8 s), to prove that waiting never blocks the screen.

    gradlew assembleDebug -PqaApp -PapiBaseUrl=http://10.0.2.2:8799
    python tools/qa/stability.py <apk> <label> [--rounds 2]

Report: qa-evidence/m4-stability/<label>.json and <label>.log (git-ignored).
"""
import argparse
import html
import json
import re
import subprocess
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "qa-evidence" / "m4-stability"
PKG = "com.multilingo.app.qa"
DEV = "emulator-5554"
DELAY = 8.0
requests_seen: list[str] = []


class Stub(BaseHTTPRequestHandler):
    def do_POST(self):
        self.rfile.read(int(self.headers.get("Content-Length") or 0))
        requests_seen.append(self.path)
        time.sleep(DELAY)
        body = {"seq": 1, "changes": [], "more": False, "reply": "Bonjour !", "model": "stub", "objectives_met": []}
        data = json.dumps(body).encode()
        self.send_response(200)
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    do_GET = do_POST

    def log_message(self, *a):
        pass


def adb(*a, check=False) -> str:
    r = subprocess.run(["adb", "-s", DEV, *a], capture_output=True, timeout=90)
    if check and r.returncode:
        sys.exit(r.stderr.decode(errors="replace"))
    return r.stdout.decode("utf-8", "replace")


class Blocked(Exception):
    """Another window has focus: no input was sent."""


FOCUS = f"dumpsys window displays | grep mCurrentFocus | grep -q ' {PKG}/'"


def send(*cmd):
    """Runs `input ...` only while the QA app has focus. Waits up to 4 s for a screen transition to settle."""
    line = "input " + " ".join(cmd)
    for _ in range(8):
        if "SENT" in adb("shell", f"if {FOCUS}; then {line}; echo SENT; fi"):
            return
        time.sleep(0.5)
    raise Blocked(adb("shell", "dumpsys window displays | grep mCurrentFocus").strip())


def nodes():
    for _ in range(4):
        adb("shell", "uiautomator", "dump", "/sdcard/qa.xml")
        x = adb("shell", "cat", "/sdcard/qa.xml")
        if "<node" in x:
            break
        time.sleep(1)
    out = []
    for m in re.finditer(r"<node [^>]*>", x):
        t = m.group(0)
        g = lambda k: html.unescape((re.search(rf' {k}="([^"]*)"', t) or [0, ""])[1])
        b = [int(v) for v in re.findall(r"\d+", g("bounds"))]
        if len(b) == 4:
            out.append({"t": g("text"), "d": g("content-desc"), "b": b, "c": g("clickable") == "true", "e": g("enabled") == "true",
                        "k": g("class"), "pkg": g("package")})
    return out


class Run:
    def __init__(self):
        self.steps = []
        self.problems = []

    def point(self, n):
        b = n["b"]
        send("tap", str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2))

    def find(self, text, exact=True):
        ns = nodes()
        for n in ns:
            if any((text == s) if exact else (text in s) for s in (n["t"], n["d"])):
                return n
        return None

    def anr(self, where):
        if "Application Not Responding" in adb("shell", "dumpsys", "window", "windows"):
            self.problems.append(f"ANR dialog at: {where}")
            raise Blocked("ANR dialog")

    def tap(self, text, exact=True, scroll=0, need=True):
        n = self.find(text, exact)
        while n is None and scroll > 0:
            self.swipe()
            scroll -= 1
            n = self.find(text, exact)
        if n is None:
            if need:
                self.problems.append(f"not found: {text}; visible: " + str([x["t"] or x["d"] for x in nodes() if x["t"] or x["d"]][:14]))
            return False
        self.point(n)
        self.steps.append(text)
        time.sleep(1.2)
        self.anr(text)
        return True

    def swipe(self, up=True):
        a, b = ("1500", "700") if up else ("700", "1500")
        send("swipe", "540", a, "540", b, "250")
        time.sleep(0.5)

    def back(self):
        send("keyevent", "4")
        time.sleep(0.9)


def sequence(r: Run):
    def home():
        """Back until the tab bar is visible, then the Home tab. Never presses Back on a tab (that would leave the app)."""
        for _ in range(9):
            if "mInputShown=true" in adb("shell", "dumpsys", "input_method"):
                r.back()  # the keyboard covers the tab bar: Back only closes it
                continue
            ns = nodes()
            quit_ = next((n for n in ns if n["t"] == "Quit"), None)
            tab = next((n for n in ns if n["t"] == "Home"), None)
            if quit_:
                r.point(quit_); time.sleep(0.8)
            elif tab:
                r.point(tab); time.sleep(1.0); r.anr("home"); return
            else:
                r.back()
        r.problems.append("could not return to Home")

    def field():
        return next((n for n in nodes() if n["k"].endswith("EditText")), None)

    for tab in ("Learn", "Practice", "Tutor", "Me", "Home"):
        r.tap(tab)
    # level screen and lesson start: where the recorded ANR happened
    r.tap("Learn"); r.tap("Getting around", exact=False, scroll=4); r.swipe(); r.swipe(False)
    r.tap("Stations and streets", scroll=4); time.sleep(1.5)
    if r.find("Check") is None and r.find("CHECK") is None and r.find("Quit lesson") is None:
        r.problems.append("lesson did not open")
    home()
    # vocabulary
    r.tap("Learn"); [r.swipe(False) for _ in range(4)]; r.tap("Level 1 · Bonjour!"); [r.swipe() for _ in range(9)]
    r.tap("merci", exact=False); r.swipe(); home()
    # conversation
    r.tap("Practice"); r.tap("First French class", scroll=2); r.swipe(); r.tap("Start", exact=False, scroll=2); time.sleep(1); home()
    # tutor: send while the server takes 8 s, and keep moving between screens meanwhile
    r.tap("Tutor")
    f = field()
    if f:
        r.point(f); time.sleep(0.8); send("text", "bonjour"); r.tap("Send", need=False); home()
        for tab in ("Me", "Learn", "Tutor", "Home"):
            r.tap(tab)
    else:
        r.problems.append("no tutor input field")
    # progress, profile (typing a name saves on every key), settings
    r.tap("Me"); r.tap("Progress and achievements"); r.swipe(); home()
    r.tap("Me"); r.tap("Profile and languages")
    f = field()
    if f:
        r.point(f); send("text", "Stability")
    home()
    r.tap("Me"); r.tap("Settings"); r.swipe(); home()
    # review of 15 items
    r.tap("Review now", scroll=2)
    time.sleep(1.5)
    if r.find("Quit lesson") is None:
        r.problems.append("review did not open")
    home()  # playing a session to the end and saving it: completion.py
    # start a lesson and leave at once, in one shell command: it must not open over the other screen
    n, learn = r.find("Start lesson"), r.find("Learn")
    if n and learn:
        xy = lambda b: f"{(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}"
        send("tap", xy(n["b"]), "&", "input", "tap", xy(learn["b"]))
        time.sleep(3)
        ns = {x["t"] or x["d"] for x in nodes()}
        if "Quit lesson" in ns and "Home" in ns:
            r.problems.append("a lesson opened over another screen")
    home()
    # rapid taps on a heavy action must start one session only
    n = r.find("Start lesson")
    if n:
        for _ in range(4):
            r.point(n)
        time.sleep(3)
        home()
    else:
        r.problems.append("no Start lesson button")
    bar = {n["t"]: n for n in nodes() if n["t"] in ("Home", "Learn", "Practice", "Me")}
    if len(bar) == 4:
        for _ in range(5):
            for t in ("Learn", "Practice", "Me", "Home"):
                r.point(bar[t])
        time.sleep(2)
    else:
        r.problems.append("bottom bar not visible before rapid switching")
    r.anr("rapid switching")


def require_isolated():
    if adb("get-state").strip() != "device":
        sys.exit("No running emulator (emulator-5554).")
    ps = subprocess.run(["powershell", "-NoProfile", "-Command", "(Get-CimInstance Win32_Process -Filter \"name like 'qemu-system%'\").CommandLine"],
                        capture_output=True, text=True).stdout.strip().splitlines()
    if len(ps) != 1 or "-read-only" not in ps[0]:
        sys.exit("Refusing: exactly one emulator, started with -read-only, must be running.")
    # A run that was stopped half-way may have left a small screen or large text behind.
    for c in (("wm", "size", "reset"), ("wm", "density", "reset"), ("settings", "put", "system", "font_scale", "1.0")):
        adb("shell", *c)
    time.sleep(2)


def mem() -> int:
    m = re.search(r"TOTAL PSS:\s+(\d+)", adb("shell", "dumpsys", "meminfo", PKG))
    return int(m[1]) // 1024 if m else -1


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("apk"); ap.add_argument("label"); ap.add_argument("--rounds", type=int, default=2)
    a = ap.parse_args()
    require_isolated()
    OUT.mkdir(parents=True, exist_ok=True)
    srv = ThreadingHTTPServer(("127.0.0.1", 8799), Stub)
    threading.Thread(target=srv.serve_forever, daemon=True).start()
    adb("uninstall", PKG)  # the QA app only
    time.sleep(5)
    adb("install", a.apk, check=True)
    adb("logcat", "-G", "16M"); adb("logcat", "-c")
    t0 = adb("shell", "date", "+%s").strip()
    launch = []
    for _ in range(3):  # cold starts
        adb("shell", "am", "force-stop", PKG); time.sleep(1)
        m = re.search(r"TotalTime: (\d+)", adb("shell", "am", "start", "-W", "-n", f"{PKG}/com.multilingo.app.MainActivity"))
        launch.append(int(m[1]) if m else -1)
        time.sleep(6)
    r = Run()
    memory = [mem()]
    pid = adb("shell", "pidof", PKG).strip()
    for i in range(a.rounds):
        try:
            sequence(r)
        except Blocked as e:
            r.problems.append(f"round {i + 1} stopped after '{r.steps[-1] if r.steps else ''}': focus was {e}")
            adb("shell", "am", "start", "-n", f"{PKG}/com.multilingo.app.MainActivity")
            time.sleep(6)
        memory.append(mem())
    same_process = adb("shell", "pidof", PKG).strip() == pid
    gfx = adb("shell", "dumpsys", "gfxinfo", PKG)
    log = adb("logcat", "-d", "-v", "time")
    (OUT / f"{a.label}.log").write_text(log, encoding="utf-8")
    stalls = [(int(m[1]), m[2][:420]) for m in re.finditer(r"QaStall\s*\(\s*\d+\): (\d+) ms \| (.*)", log)]
    strict = re.findall(r"StrictMode policy violation; ~duration=(\d+) ms: \S*?(Disk\w+|Network\w*)", log)
    ours = len(re.findall(r"StrictMode.*at com\.multilingo\.app\.data\.", log))
    g = lambda p: (re.search(p, gfx) or [0, "?"])[1]
    rep = {
        "label": a.label, "steps": len(r.steps), "problems": r.problems, "same_process": same_process,
        "anr": len(re.findall(rf"ANR in {re.escape(PKG)}", log)), "crash": log.count("FATAL EXCEPTION"),
        "cold_start_ms": launch, "memory_mb": memory,
        "stalls_over_200ms": len(stalls), "worst_stall_ms": max((s[0] for s in stalls), default=0),
        "stalls_over_1s": sum(s[0] > 1000 for s in stalls),
        "strict_mode_main_thread_io": len(strict), "strict_mode_from_our_storage": ours,
        "frames": g(r"Total frames rendered: (\d+)"), "janky": g(r"Janky frames: (.*)"), "p50": g(r"50th percentile: (\w+)"),
        "p90": g(r"90th percentile: (\w+)"), "p99": g(r"99th percentile: (\w+)"),
        "sync_requests": sum("/sync" in p for p in requests_seen), "ai_requests": sum("/ai/" in p for p in requests_seen),
        "top_stalls": sorted(stalls, reverse=True)[:12],
        "dropbox_anr": [l for l in adb("shell", "dumpsys", "dropbox", "data_app_anr").splitlines() if "data_app_anr" in l][-2:],
        "started_at": t0,
    }
    (OUT / f"{a.label}.json").write_text(json.dumps(rep, indent=1, ensure_ascii=False), encoding="utf-8")
    print(json.dumps(rep, indent=1, ensure_ascii=False))
    adb("shell", "am", "force-stop", PKG)


if __name__ == "__main__":
    sys.stdout.reconfigure(encoding="utf-8")
    main()
