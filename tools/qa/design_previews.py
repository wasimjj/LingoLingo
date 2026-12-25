"""Capture the debug design previews on the emulator, light and dark side by side.

Usage (debug APK installed on an emulator):
    .tools/comfy_env/.venv/Scripts/python tools/qa/design_previews.py [screen ...]

Screens: gallery characters home map lesson vocab conversation tutor profile (default: all).
Raw screenshots go to qa-evidence/m3-design/ (git-ignored); paired sheets go to docs/design-preview/.
Emulator only: refuses to run against a physical device.
"""
import io
import subprocess
import sys
import time
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[2]
RAW = ROOT / "qa-evidence" / "m3-design"
OUT = ROOT / "docs" / "design-preview"
ACTIVITY = "com.dgs.learn.languages/com.multilingo.app.debug.DesignGalleryActivity"
ALL = ["gallery", "characters", "home", "map", "lesson", "vocab", "conversation", "tutor", "profile"]
TALL = {"characters": 3, "gallery": 2}  # screens captured as several scrolled pages


def adb(*args: str, binary: bool = False):
    out = subprocess.run(["adb", "-s", DEVICE, *args], capture_output=True, check=True)
    return out.stdout if binary else out.stdout.decode(errors="replace")


def device() -> str:
    lines = subprocess.run(["adb", "devices"], capture_output=True, text=True, check=True).stdout.splitlines()
    devs = [l.split("\t")[0] for l in lines[1:] if l.endswith("\tdevice")]
    emus = [d for d in devs if d.startswith("emulator-")]
    if not emus:
        sys.exit(f"Refusing: no emulator connected (found {devs}).")
    return emus[0]


def shot() -> Image.Image:
    return Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", binary=True))).convert("RGB")


def capture(screen: str, theme: str) -> list[Image.Image]:
    adb("shell", "am", "start", "-S", "-n", ACTIVITY, "-e", "theme", theme, "-e", "screen", screen)
    time.sleep(2.5)
    pages = [shot()]
    for _ in range(TALL.get(screen, 1) - 1):
        adb("shell", "input", "swipe", "540", "2000", "540", "500", "500")
        time.sleep(1.2)
        pages.append(shot())
    for i, p in enumerate(pages):
        p.save(RAW / f"{screen}-{theme}{'' if i == 0 else f'-{i + 1}'}.png")
    return pages


def pair(screen: str, light: list[Image.Image], dark: list[Image.Image]) -> None:
    scale = 0.45
    w, h = int(light[0].width * scale), int(light[0].height * scale)
    gap, head = 24, 56
    cols = len(light) * 2
    sheet = Image.new("RGB", (cols * w + (cols + 1) * gap, h + head + gap), (226, 230, 235))
    d = ImageDraw.Draw(sheet)
    try:
        font = ImageFont.truetype("arial.ttf", 26)
    except OSError:
        font = ImageFont.load_default()
    x = gap
    for label, pages in (("Light", light), ("Dark", dark)):
        for i, p in enumerate(pages):
            d.text((x, 16), f"{screen} · {label}" + (f" ({i + 1}/{len(pages)})" if len(pages) > 1 else ""), fill=(40, 44, 52), font=font)
            sheet.paste(p.resize((w, h), Image.LANCZOS), (x, head))
            x += w + gap
    sheet.save(OUT / f"{screen}.jpg", quality=86)


if __name__ == "__main__":
    DEVICE = device()
    RAW.mkdir(parents=True, exist_ok=True)
    OUT.mkdir(parents=True, exist_ok=True)
    for s in sys.argv[1:] or ALL:
        pair(s, capture(s, "light"), capture(s, "dark"))
        print("captured", s)
