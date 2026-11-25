"""Exports approved source art (assets-src/…) as optimized app assets.

    .tools/comfy_env/.venv/Scripts/python tools/comfy/optimize_assets.py <src.png> <name> --dp 120 [--trim] [--out app/src/main/res]
    .tools/comfy_env/.venv/Scripts/python tools/comfy/optimize_assets.py --sheet <dir> <out.jpg>      # contact sheet for review

- Density buckets: mdpi 1x, hdpi 1.5x, xhdpi 2x, xxhdpi 3x, xxxhdpi 4x of the requested dp size, as
  res/drawable-<bucket>/<name>.webp (quality 85; lossless for images with transparency).
- Never upscales: buckets larger than the source are skipped (and reported).
- Uses Pillow from the ComfyUI environment, so no extra dependency for the project.
"""
from __future__ import annotations

import argparse
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageOps

BUCKETS = {"mdpi": 1.0, "hdpi": 1.5, "xhdpi": 2.0, "xxhdpi": 3.0, "xxxhdpi": 4.0}


def export(src: Path, name: str, dp: int, out: Path, trim: bool) -> None:
    img = Image.open(src).convert("RGBA")
    if trim and (bbox := img.getbbox()):
        img = img.crop(bbox)
    has_alpha = img.getextrema()[3][0] < 255
    for bucket, scale in BUCKETS.items():
        px = round(dp * scale)
        if px > max(img.size):
            print(f"skip {bucket}: needs {px}px, source is {max(img.size)}px")
            continue
        resized = ImageOps.contain(img, (px, px), Image.LANCZOS)
        target = out / f"drawable-{bucket}" / f"{name}.webp"
        target.parent.mkdir(parents=True, exist_ok=True)
        resized.save(target, "WEBP", quality=85, lossless=has_alpha, method=6)
        print(f"{bucket}: {resized.size[0]}x{resized.size[1]} -> {target} ({target.stat().st_size // 1024} KB)")


def sheet(folder: Path, out: Path, cell: int = 360) -> None:
    """One labelled thumbnail per image (item/seed), for choosing between directions."""
    files = sorted(p for p in folder.rglob("*.png"))
    cols = 4
    rows = (len(files) + cols - 1) // cols
    canvas = Image.new("RGB", (cols * cell, rows * (cell + 28)), "white")
    draw = ImageDraw.Draw(canvas)
    for i, f in enumerate(files):
        thumb = ImageOps.contain(Image.open(f).convert("RGB"), (cell - 8, cell - 8))
        x, y = (i % cols) * cell, (i // cols) * (cell + 28)
        canvas.paste(thumb, (x + (cell - thumb.width) // 2, y + 4))
        draw.text((x + 6, y + cell + 6), f"{f.parent.name} · seed {f.stem}", fill="black")
    out.parent.mkdir(parents=True, exist_ok=True)
    canvas.save(out, "JPEG", quality=82, optimize=True)
    print(f"{len(files)} images -> {out} ({out.stat().st_size // 1024} KB)")


def main(argv=None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--sheet", nargs=2, metavar=("DIR", "OUT"))
    ap.add_argument("src", nargs="?")
    ap.add_argument("name", nargs="?")
    ap.add_argument("--dp", type=int, default=120)
    ap.add_argument("--trim", action="store_true")
    ap.add_argument("--out", type=Path, default=Path("app/src/main/res"))
    a = ap.parse_args(argv)
    if a.sheet:
        sheet(Path(a.sheet[0]), Path(a.sheet[1]))
        return 0
    if not a.src or not a.name:
        ap.error("src and name are required")
    export(Path(a.src), a.name, a.dp, a.out, a.trim)
    return 0


if __name__ == "__main__":
    sys.exit(main())
