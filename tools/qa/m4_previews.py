"""Captures the M4.1 Compose previews (real UI, GPU rendering) from the QA app on the read-only emulator.

    gradlew assembleDebug -PqaApp
    .tools/comfy_env/.venv/Scripts/python tools/qa/m4_previews.py <apk> [screen ...]

Single screenshots: qa-evidence/m4-previews/ (git-ignored). Light/dark sheets: docs/design-preview/m4/.
"""
import io
import subprocess
import sys
import time
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

sys.path.insert(0, str(Path(__file__).parent))
import stability as st  # noqa: E402

RAW = st.ROOT / "qa-evidence" / "m4-previews"
OUT = st.ROOT / "docs" / "design-preview" / "m4"
# screen -> (title, number of pages)
SCREENS = {"system": ("Design system", 2), "home": ("1 Home", 1), "path": ("2 Learning path", 1), "level": ("3 Level and units", 2),
           "lessonintro": ("4a Lesson introduction", 1), "lesson": ("4b Lesson exercise", 1), "vocab": ("5 Vocabulary", 2),
           "conversation": ("6 Conversation", 1), "tutor": ("7 AI tutor", 1)}


def shot() -> Image.Image:
    return Image.open(io.BytesIO(subprocess.run(["adb", "-s", st.DEV, "exec-out", "screencap", "-p"], capture_output=True, check=True).stdout)).convert("RGB")


def show(screen: str, theme: str, *extra: str):
    st.adb("shell", "am", "start", "-S", "-W", "-n", f"{st.PKG}/com.multilingo.app.debug.M4PreviewActivity", "-e", "screen", screen, "-e", "theme", theme, *extra)
    time.sleep(4.5)  # the greeting has settled


def pages(n: int) -> list[Image.Image]:
    out = [shot()]
    for _ in range(n - 1):
        st.send("swipe", "540", "1900", "540", "500", "400")
        time.sleep(1.2)
        out.append(shot())
    return out


def font(size: int):
    try:
        return ImageFont.truetype("arial.ttf", size)
    except OSError:
        return ImageFont.load_default()


def sheet(name: str, items: list[tuple[str, Image.Image]], scale=.42, cols=None):
    cols = cols or len(items)
    w, h = int(items[0][1].width * scale), int(items[0][1].height * scale)
    gap, head = 24, 44
    rows = -(-len(items) // cols)
    im = Image.new("RGB", (cols * (w + gap) + gap, rows * (h + head + gap)), (205, 210, 218))
    d = ImageDraw.Draw(im)
    for i, (label, p) in enumerate(items):
        x, y = gap + (i % cols) * (w + gap), (i // cols) * (h + head + gap)
        d.text((x, y + 12), label, fill=(30, 36, 46), font=font(24))
        im.paste(p.resize((w, h), Image.LANCZOS), (x, y + head))
    im.save(OUT / f"{name}.jpg", quality=88)


def main():
    st.require_isolated()
    RAW.mkdir(parents=True, exist_ok=True)
    OUT.mkdir(parents=True, exist_ok=True)
    st.adb("install", "-r", sys.argv[1], check=True)
    wanted = sys.argv[2:] or [*SCREENS, "variants", "motion", "overview"]
    for s in [w for w in wanted if w in SCREENS]:
        title, n = SCREENS[s]
        items = []
        for theme in ("light", "dark"):
            show(s, theme)
            for i, p in enumerate(pages(n)):
                p.save(RAW / f"{s}-{theme}-{i + 1}.png")
                items.append((f"{title} · {theme}" + (f" ({i + 1}/{n})" if n > 1 else ""), p))
        sheet(s, items)
        print("captured", s)
    if "variants" in wanted:
        items = []
        for label, s, theme, extra in (
            ("Unit completed · light", "level", "light", ["-e", "stage", "done"]), ("Unit completed · dark", "level", "dark", ["-e", "stage", "done"]),
            ("Tutor, immersion", "tutor", "light", ["-e", "mode", "1"]), ("Tutor, interview", "tutor", "dark", ["-e", "mode", "2"]),
            ("Large text 1.5", "lesson", "light", ["-e", "scale", "1.5"]), ("High contrast", "path", "dark", ["-e", "hc", "true"]),
            ("High contrast", "level", "light", ["-e", "hc", "true"]), ("Right to left", "path", "light", ["-e", "rtl", "true"]),
            ("Reduced motion", "home", "dark", ["-e", "reduce", "true"]), ("Large text 1.5", "home", "light", ["-e", "scale", "1.5"])):
            show(s, theme, *extra)
            p = shot()
            p.save(RAW / f"variant-{s}-{theme}-{extra[1]}.png")
            items.append((label if s in ("tutor",) or "Unit" in label else f"{label} ({s})", p))
        sheet("variants", items, .34, 5)
        print("captured variants")
    if "motion" in wanted:
        for theme in ("light", "dark"):
            subprocess.Popen(["adb", "-s", st.DEV, "shell", "screenrecord", "--time-limit", "9", "--size", "540x1200", "/sdcard/m4.mp4"])
            time.sleep(1)
            show("level", theme, "-e", "play", "true")
            time.sleep(6)
            (OUT / f"unit-complete-{theme}.mp4").write_bytes(subprocess.run(["adb", "-s", st.DEV, "exec-out", "cat", "/sdcard/m4.mp4"], capture_output=True).stdout)
        st.adb("shell", "rm", "/sdcard/m4.mp4")
        # cost: frame times while the completion plays, then CPU once everything has settled
        for s in ("level", "home", "vocab", "conversation"):
            st.adb("shell", "am", "start", "-S", "-W", "-n", f"{st.PKG}/com.multilingo.app.debug.M4PreviewActivity", "-e", "screen", s, "-e", "play", "true")
            time.sleep(1.5)
            st.adb("shell", "dumpsys", "gfxinfo", st.PKG, "reset")
            time.sleep(5)
            for k in range(6):
                a, b = ("1700", "700") if k % 2 == 0 else ("700", "1700")
                st.send("swipe", "540", a, "540", b, "300")
            g = st.adb("shell", "dumpsys", "gfxinfo", st.PKG)
            time.sleep(3)
            cpu = [l.split()[8] for l in st.adb("shell", "top", "-b", "-n", "2", "-d", "4").splitlines() if st.PKG in l]
            pick = lambda t: next((l.strip() for l in g.splitlines() if l.startswith(t)), "?")
            print(s, "|", pick("Total frames"), "|", pick("50th"), "|", pick("90th"), "|", pick("99th"), "| settled CPU %", cpu[-1] if cpu else "0")
    if "overview" in wanted:
        sheet("overview", [(SCREENS[s][0] + f" · {t}", Image.open(RAW / f"{s}-{t}-1.png")) for t in ("light", "dark")
                           for s in ("home", "path", "level", "lesson", "vocab", "conversation", "tutor")], .3, 7)


if __name__ == "__main__":
    main()
