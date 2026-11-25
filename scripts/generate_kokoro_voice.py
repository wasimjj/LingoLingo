from __future__ import annotations

import argparse
from pathlib import Path


def main() -> None:
    parser = argparse.ArgumentParser(description="Generate a game character voice line with Kokoro.")
    parser.add_argument("--text", help="Text to speak")
    parser.add_argument("--voice", default="af_heart", help="Kokoro voice preset (default: af_heart)")
    parser.add_argument("--lang", default="a", help="Kokoro language code (default: a, American English)")
    parser.add_argument("--speed", type=float, default=1.0, help="Speech speed (default: 1.0)")
    parser.add_argument("--output", help="Destination WAV file")
    parser.add_argument("--list-voices", action="store_true", help="Show available voice preset IDs")
    args = parser.parse_args()

    try:
        from kokoro import KPipeline
        import numpy as np
        import soundfile as sf
    except ImportError as exc:
        raise SystemExit(f"Kokoro isn't installed in this Python environment. Run scripts\\install_kokoro.ps1. Details: {exc}")

    pipeline = KPipeline(lang_code=args.lang)
    if args.list_voices:
        print("Find voice preset IDs in Kokoro's official README: https://github.com/hexgrad/kokoro")
        return
    if not args.text or not args.output:
        parser.error("--text and --output are required unless --list-voices is used")

    chunks = [audio.detach().cpu().numpy() for _, _, audio in pipeline(args.text, voice=args.voice, speed=args.speed)]
    if not chunks:
        raise SystemExit("Kokoro returned no audio for this text.")
    output = Path(args.output)
    output.parent.mkdir(parents=True, exist_ok=True)
    sf.write(output, np.concatenate(chunks), 24000)
    print(output.resolve())


if __name__ == "__main__":
    main()
