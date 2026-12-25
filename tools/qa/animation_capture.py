"""Records an animated debug-gallery screen on the EMULATOR, for owner review.

For one screen it saves:
1. a real-time screen recording (MP4, 6 s);
2. a looping GIF built from exact frames: the screen is opened with t=<seconds> (frozen clock) at N evenly
   spaced times, so the loop is smooth and repeatable.

Usage:
  .tools/comfy_env/.venv/Scripts/python tools/qa/animation_capture.py <name> <screen> [key=value ...] [--theme dark] [--no-video]
Examples:
  ... animation_capture.py people animation
  ... animation_capture.py kami-compare kami
  ... animation_capture.py kami-B kamianim concept=B
Output: qa-evidence/m3-anim/<name>-<theme>.{gif,mp4} (git-ignored)
"""
import argparse
import io
import subprocess
import sys
import time
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "qa-evidence" / "m3-anim"
ACTIVITY = "com.dgs.learn.languages/com.multilingo.app.debug.DesignGalleryActivity"
FRAMES, SPAN = 24, 2.4  # 2.4 s = two walk/wave/cheer cycles; idle loops are 3.6 s (2/3 shown)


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


def settled(last: Image.Image | None, timeout: float = 12.0) -> Image.Image:
    """Screenshot once the new frame has drawn: it must differ from the previous frame (for up to 4 s; after that a
    repeat is accepted as genuine) and be static (two identical shots, since the clock is frozen)."""
    time.sleep(0.6)
    start = time.time()
    while last is not None and time.time() - start < 4 and shot().tobytes() == last.tobytes():
        time.sleep(0.3)
    prev, end = shot(), time.time() + timeout
    while time.time() < end:
        time.sleep(0.4)
        cur = shot()
        if cur.tobytes() == prev.tobytes() and len(set(cur.convert("L").resize((40, 90)).tobytes())) > 3:
            return cur
        prev = cur
    sys.exit("Screen did not settle; is the emulator responsive?")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("name"); ap.add_argument("screen"); ap.add_argument("extras", nargs="*")
    ap.add_argument("--theme", default="light"); ap.add_argument("--no-video", action="store_true")
    ap.add_argument("--video-only", action="store_true", help="real-time MP4 and a still PNG only (light on the emulator)")
    a = ap.parse_args()
    extras = [x for kv in a.extras for x in ("-e", *kv.split("=", 1))]
    base = ["shell", "am", "start", "-n", ACTIVITY, "-e", "theme", a.theme, "-e", "screen", a.screen, *extras]
    OUT.mkdir(parents=True, exist_ok=True)
    if not a.no_video:
        adb("shell", "am", "start", "-S", *base[3:])
        time.sleep(2.5)
        adb("shell", "screenrecord", "--time-limit", "6", "--size", "540x1200", "/sdcard/anim.mp4")
        (OUT / f"{a.name}-{a.theme}.mp4").write_bytes(adb("exec-out", "cat", "/sdcard/anim.mp4", binary=True))
        adb("shell", "rm", "/sdcard/anim.mp4")
    if a.video_only:
        time.sleep(1.5)
        w, h = (img := shot()).size
        img.crop((0, 130, w, h - 90)).resize((int(w * 0.4), int((h - 220) * 0.4)), Image.LANCZOS).save(OUT / f"{a.name}-{a.theme}.png")
        adb("shell", "am", "force-stop", "com.dgs.learn.languages")
        print("saved", a.name, "(video)")
        return
    frames = []
    before = shot()  # frame 0 must differ from whatever is on screen now
    for k in range(FRAMES):
        # A fresh activity per frame (flags NEW_TASK | CLEAR_TASK = 0x10008000): an intent that differs only in its extras would otherwise
        # just bring the old instance to the front, and the frozen time (and theme) would be ignored.
        adb("shell", "am", "start", "-f", "0x10008000", *base[3:], "-e", "t", f"{k * SPAN / FRAMES:.3f}")
        frames.append(settled(frames[-1] if frames else before))
    w, h = frames[0].size
    box = (0, 130, w, h - 90)  # drop status bar and gesture bar
    scale = 0.4
    imgs = [f.crop(box).resize((int(w * scale), int((box[3] - box[1]) * scale)), Image.LANCZOS) for f in frames]
    imgs[0].save(OUT / f"{a.name}-{a.theme}.gif", save_all=True, append_images=imgs[1:], duration=int(SPAN * 1000 / FRAMES), loop=0)
    imgs[0].save(OUT / f"{a.name}-{a.theme}.png")
    print("saved", a.name)


if __name__ == "__main__":
    main()
