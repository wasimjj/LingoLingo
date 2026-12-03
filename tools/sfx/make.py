"""MultiLingo's own sound effects, made from notes: soft mallet tones, no samples, nothing licensed.

    .tools/voice/.venv/Scripts/python tools/sfx/make.py [outdir]   # default app/src/main/res/raw

Each sound is a list of (start seconds, frequency Hz, decay seconds, loudness). Change a line here and run it again.
"""
import sys
from pathlib import Path

import numpy as np
import soundfile as sf

RATE = 44100
OUT = Path(sys.argv[1]) if len(sys.argv) > 1 else Path(__file__).resolve().parents[2] / "app" / "src" / "main" / "res" / "raw"

# Equal-tempered notes.
C5, E5, G5, B5, C6, E6, G6, C7 = 523.25, 659.25, 783.99, 987.77, 1046.5, 1318.5, 1568.0, 2093.0
G4, D4, AS3 = 392.0, 293.66, 233.08
F5, A5 = 698.46, 880.0


def mallet(f, tau, bright=1.0, length=None):
    """A soft struck tone: a few partials, each fading faster than the one below; 4 ms attack, so it never clicks."""
    n = int(RATE * (length or tau * 6))
    t = np.arange(n) / RATE
    y = np.zeros(n)
    for k, (ratio, amp, speed) in enumerate(((1, 1, 1), (2, .22 * bright, 2.2), (3, .07 * bright, 3.5), (4.01, .05 * bright, 5))):
        if f * ratio < RATE / 2.2:
            y += amp * np.sin(2 * np.pi * f * ratio * t + k) * np.exp(-t * speed / tau)
    return y * np.minimum(1, t / .004)


def whoosh(length, lo=300, hi=3000):
    """Noise through a band that sweeps upwards: air rushing in."""
    n = int(RATE * length)
    rng = np.random.default_rng(7)
    noise = rng.standard_normal(n)
    freq = np.geomspace(lo, hi, n)
    out, a, b = np.zeros(n), 0.0, 0.0
    for i in range(n):  # two one-pole filters: low-pass at the sweep minus a slower low-pass = a band around it
        k = 1 - np.exp(-2 * np.pi * freq[i] / RATE)
        a += k * (noise[i] - a)
        b += k * .25 * (a - b)
        out[i] = a - b
    env = np.sin(np.pi * np.linspace(0, 1, n)) ** 2
    return out * env


def mix(parts, length, peak):
    y = np.zeros(int(RATE * length))
    for start, sound, gain in parts:
        s = int(RATE * start)
        seg = sound[: len(y) - s]
        y[s:s + len(seg)] += gain * seg
    fade = int(RATE * .03)
    y[-fade:] *= np.linspace(1, 0, fade)
    return y / np.abs(y).max() * peak


def notes(seq, length, peak, bright=1.0):
    return mix([(s, mallet(f, tau, bright, length), g) for s, f, tau, g in seq], length, peak)


SOUNDS = {
    # A right answer: two quick notes going up.
    "sfx_correct": notes([(0, E5, .12, .8), (.07, B5, .16, 1)], .4, .5),
    # A wrong answer: two low, round notes going down. Quieter, never a buzzer.
    "sfx_wrong": notes([(0, D4, .1, 1), (.1, AS3, .14, .9)], .4, .32, bright=.4),
    # Finished, below 70%: three notes up, calm.
    "sfx_done": notes([(0, C5, .2, .8), (.11, E5, .2, .85), (.22, G5, .3, 1)], 1.0, .45),
    # Finished, 70-99%: four notes up to the octave.
    "sfx_good": notes([(0, C5, .18, .75), (.09, E5, .18, .8), (.18, G5, .2, .85), (.27, C6, .45, 1)], 1.3, .48),
    # Perfect: the same run, then a bright chord that rings.
    "sfx_perfect": mix([(s, mallet(f, tau, 1, 1.9), g) for s, f, tau, g in
                        [(0, C5, .16, .7), (.08, E5, .16, .75), (.16, G5, .18, .8), (.24, C6, .3, .9),
                         (.4, E6, .6, .5), (.4, G6, .6, .45), (.42, C7, .5, .35), (.4, C6, .7, .6)]], 1.9, .5),
    # The streak grows: air rushing in, then a warm chord.
    "sfx_streak": mix([(0, whoosh(.55), .5)] + [(.42, mallet(f, .5, .7, 1.0), g) for f, g in ((F5, .8), (A5, .7), (C6, .6))], 1.45, .45),
    # A level passed: a call up, then the full chord held.
    "sfx_level": mix([(s, mallet(f, tau, 1, 2.3), g) for s, f, tau, g in
                      [(0, G4, .15, .7), (.13, C5, .15, .75), (.26, E5, .15, .8),
                       (.42, C5, .9, .6), (.42, E5, .9, .55), (.42, G5, .9, .55), (.44, C6, .8, .6), (.46, E6, .6, .3)]], 2.3, .5),
}

if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for name, y in SOUNDS.items():
        sf.write(OUT / f"{name}.ogg", y.astype(np.float32), RATE, format="OGG", subtype="VORBIS")
        print(f"{name}.ogg {len(y) / RATE:.2f}s {(OUT / f'{name}.ogg').stat().st_size // 1024} KB")
