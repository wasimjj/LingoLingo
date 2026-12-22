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
D6, A6, CS6, E7 = 1174.7, 1760.0, 1108.7, 2637.0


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


def zap(length, hi=3200, lo=500, seed=3):
    """An electric crackle: a falling buzzy tone chopped into tiny bursts, with a little static. Bright, short, never harsh."""
    n = int(RATE * length)
    t = np.arange(n) / RATE
    freq = np.geomspace(hi, lo, n)
    phase = 2 * np.pi * np.cumsum(freq) / RATE
    tone = np.tanh(2.5 * np.sin(phase)) * .6 + .4 * np.sin(2 * phase)
    rng = np.random.default_rng(seed)
    chop = (rng.random(n // 220 + 1) > .35).repeat(220)[:n]  # 5 ms crackle bursts
    static = rng.standard_normal(n) * .25
    env = np.exp(-t * 9 / length) * np.minimum(1, t / .002)
    return (tone * (.55 + .45 * chop) + static * chop) * env


def rise(length, lo=180, hi=900):
    """A charge building up: a tone gliding upwards and getting louder, with a soft shimmer."""
    n = int(RATE * length)
    t = np.arange(n) / RATE
    phase = 2 * np.pi * np.cumsum(np.geomspace(lo, hi, n)) / RATE
    y = np.sin(phase) + .3 * np.sin(2 * phase) + .12 * np.sin(3 * phase)
    return y * (t / length) ** 1.6 * np.minimum(1, (length - t) / .015 + 0)


def fall(length, hi=900, lo=160):
    """Energy draining away: a tone gliding down and fading out."""
    n = int(RATE * length)
    t = np.arange(n) / RATE
    phase = 2 * np.pi * np.cumsum(np.geomspace(hi, lo, n)) / RATE
    return (np.sin(phase) + .25 * np.sin(2 * phase)) * (1 - t / length) ** 2 * np.minimum(1, t / .01)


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
    # Booster on: a charge builds, the bolt strikes, a bright chord rings out. Synced with the reveal's release.
    "sfx_boost_on": mix([(0, rise(.42), .45), (.40, zap(.22), .55), (.40, whoosh(.35, 800, 6000), .25)]
                        + [(.42 + d, mallet(f, .55, 1.2, 1.2), g) for d, f, g in ((0, C6, .7), (.02, E6, .55), (.04, G6, .5), (.06, C7, .35))], 1.6, .55),
    # Booster saved for later: two soft notes and a small sparkle, calmer than "on".
    "sfx_boost_saved": mix([(0, mallet(G5, .25, .8, .9), .7), (.1, mallet(C6, .35, .9, .9), .8), (.16, zap(.1, 4000, 1500, 5), .18)], 1.0, .42),
    # Multiplier up: three quick notes climbing, then a short crackle.
    "sfx_boost_up": mix([(0, mallet(E6, .08, 1, .4), .6), (.06, mallet(G6, .08, 1, .4), .7), (.12, mallet(C7, .2, 1, .6), .8),
                         (.14, zap(.16, 4200, 1200, 9), .35)], .75, .5),
    # Booster over: two gentle notes falling and the energy fading out. Never a buzzer.
    "sfx_boost_end": mix([(0, mallet(G5, .3, .6, 1.0), .7), (.14, mallet(C5, .45, .5, 1.0), .6), (0, zap(.5, 1600, 300, 11), .08)], 1.1, .34),

    # Options B and C of each boost sound, to choose from in the QA menu (A is the one in use above).
    # shortcut: the options ship in the app until one is chosen; then keep the winner under the plain name and delete the rest.
    # B, "arcade": a quick power-up arpeggio, bright and playful.
    "sfx_boost_on_b": mix([(i * .055, mallet(f, .18 if i < 5 else .7, 1.1, 1.0), .55 + .06 * i) for i, f in enumerate((C5, E5, G5, C6, E6, G6))]
                          + [(.3, zap(.15, 5000, 2000, 4), .25)], 1.2, .52),
    # C, "thunder": a deep crack and a big bright A-major bell.
    "sfx_boost_on_c": mix([(0, rise(.3, 120, 500), .35), (.28, zap(.3, 1800, 200, 8), .6), (.28, whoosh(.5, 300, 4000), .35)]
                          + [(.3 + d, mallet(f, .7, 1.3, 1.3), g) for d, f, g in ((0, A5, .7), (.015, CS6, .55), (.03, E6, .5), (.045, A6, .35))], 1.7, .55),
    "sfx_boost_saved_b": mix([(0, mallet(C6, .5, .8, 1.0), .8), (.03, mallet(G6, .4, .8, 1.0), .3), (.05, zap(.12, 5000, 2500, 6), .12)], 1.0, .40),
    "sfx_boost_saved_c": mix([(0, mallet(G5, .2, .7, .9), .7), (.12, mallet(D6, .4, .9, .9), .8), (0, whoosh(.3, 1500, 5000), .12)], 1.0, .40),
    "sfx_boost_up_b": mix([(0, rise(.22, 600, 2400), .4), (.2, mallet(C7, .3, 1.2, .6), .9)], .7, .5),
    "sfx_boost_up_c": mix([(0, mallet(G6, .1, 1, .4), .7), (.1, mallet(C7, .35, 1.1, .7), .8), (.1, mallet(E7, .3, 1.1, .7), .5)], .8, .5),
    "sfx_boost_end_b": mix([(0, fall(.6), .7), (0, zap(.4, 1200, 200, 13), .06)], .8, .32),
    "sfx_boost_end_c": mix([(0, mallet(C5, .6, .5, 1.2), .8), (0, whoosh(.5, 2000, 300), .15)], 1.2, .30),
}

if __name__ == "__main__":
    OUT.mkdir(parents=True, exist_ok=True)
    for name, y in SOUNDS.items():
        sf.write(OUT / f"{name}.ogg", y.astype(np.float32), RATE, format="OGG", subtype="VORBIS")
        print(f"{name}.ogg {len(y) / RATE:.2f}s {(OUT / f'{name}.ogg').stat().st_size // 1024} KB")
