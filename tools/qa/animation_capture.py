"""Records the character animation demo on the EMULATOR (debug build), for owner review.

1. A real-time screen recording (MP4) of DesignGalleryActivity screen=animation.
2. Looping GIFs built from exact frames: the screen is opened with t=<seconds> (frozen clock) for
   N evenly spaced times, then cropped to the people (walk, wave) and to Kami.

Usage: .tools/comfy_env/.venv/Scripts/python tools/qa/animation_capture.py [theme]
Output: qa-evidence/m3-anim/ (git-ignored)
"""
import io
import subprocess
import sys
import time
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "qa-evidence" / "m3-anim"
ACTIVITY = "com.multilingo.app/.debug.DesignGalleryActivity"
THEME = sys.argv[1] if len(sys.argv) > 1 else "light"
FRAMES, SPAN = 24, 2.4  # 2.4 s covers two walk/wave cycles and one Kami sit cycle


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


def shot() -> Image.Image:
    return Image.open(io.BytesIO(adb("exec-out", "screencap", "-p", binary=True))).convert("RGB")


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    # 1. real-time recording
    adb("shell", "am", "start", "-S", "-n", ACTIVITY, "-e", "theme", THEME, "-e", "screen", "animation")
    time.sleep(2.5)
    adb("shell", "screenrecord", "--time-limit", "6", "--size", "540x1200", "/sdcard/anim.mp4")
    (OUT / f"animation-{THEME}.mp4").write_bytes(adb("exec-out", "cat", "/sdcard/anim.mp4", binary=True))
    adb("shell", "rm", "/sdcard/anim.mp4")
    # 2. exact frames
    frames = []
    for k in range(FRAMES):
        t = k * SPAN / FRAMES
        adb("shell", "am", "start", "-n", ACTIVITY, "-e", "theme", THEME, "-e", "screen", "animation", "-e", "t", f"{t:.3f}")
        time.sleep(1.2)
        frames.append(shot())
    w = frames[0].width
    crops = {"people": (0, 280, w, 1450), "kami": (0, 1940, w, 2330)}
    for name, box in crops.items():
        imgs = [f.crop(box).resize(((box[2] - box[0]) // 2, (box[3] - box[1]) // 2), Image.LANCZOS) for f in frames]
        imgs[0].save(OUT / f"{name}-{THEME}.gif", save_all=True, append_images=imgs[1:], duration=int(SPAN * 1000 / FRAMES), loop=0)
    print("saved", sorted(p.name for p in OUT.iterdir()))


if __name__ == "__main__":
    main()
