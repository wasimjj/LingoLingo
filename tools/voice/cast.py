"""Chooses one reference per character out of ALL candidates of all engines: fits the character (pitch, pace), and every pair as different as possible.
James and David may be at most 0.2 alike. Writes chosen.json: the references, spoken by VoxCPM2 ("voxcpm" lines)."""
import itertools
import json
import re

import librosa
import numpy as np
import torch
from bench import DEMO, OUT, SEEDS, VOICES
from speechbrain.inference.speaker import EncoderClassifier
from speechbrain.utils.fetching import LocalStrategy

UNSTABLE = {("voxcpm", "james", 22)}  # says short phrases without voice (3 of 3 tries)
RATE = {"tina": (5.0, 6.6), "sarah": (4.4, 5.6), "james": (4.8, 6.2), "david": (3.8, 5.1), "lucas": (3.8, 5.8), "kami": (4.4, 6.2)}
spk = EncoderClassifier.from_hparams("speechbrain/spkrec-ecapa-voxceleb", savedir=str(OUT.parents[1] / ".tools" / "voice" / "ecapa"), local_strategy=LocalStrategy.COPY)
cand = {}
rep = json.loads((OUT / "design-report.json").read_text(encoding="utf-8"))  # only takes in which every word was understood
for v in VOICES:
    for e in ("voxcpm", "qwen"):
        for s in SEEDS:
            p = OUT / e / f"{v}-design-{s}.wav"
            if rep[e][f"{v}-{s}"]["wer"] > 0 or (e, v, s) in UNSTABLE:
                continue
            y, _ = librosa.load(p, sr=16000)
            f, voiced, _ = librosa.pyin(y, fmin=55, fmax=600, sr=16000)
            hz = float(np.median(f[voiced & ~np.isnan(f)]))
            dur = sum(b - a for a, b in librosa.effects.split(y, top_db=35)) / 16000
            rate = len(re.findall(r"[aeiouyàâéèêëîïôûùœæ]+", DEMO.lower())) / dur
            emb = spk.encode_batch(torch.tensor(y)[None]).squeeze().numpy()
            lo, hi = VOICES[v]["pitch_hz"]
            off = max(0, 12 * np.log2(lo / hz), 12 * np.log2(hz / hi)) / 2 + max(0, RATE[v][0] - rate, rate - RATE[v][1])
            cand.setdefault(v, []).append((off, f"../{e}/{p.name}", round(hz), round(rate, 1), emb / np.linalg.norm(emb)))
for v in cand:
    cand[v] = sorted(cand[v], key=lambda c: c[0])[:6]
    print(v, [(c[1][3:], c[2], c[3], round(c[0], 1)) for c in cand[v]])
best, names = None, list(VOICES)
jd = (names.index("james"), names.index("david"))
for combo in itertools.product(*[cand[v] for v in names]):
    sims = {(i, k): float(combo[i][4] @ combo[k][4]) for i, k in itertools.combinations(range(6), 2)}
    score = -sum(c[0] for c in combo) * .25 - 2 * max(sims.values()) - np.mean(list(sims.values())) - 5 * max(0, sims[jd] - .2)
    if best is None or score > best[0]:
        best = (score, combo, sims)
print({v: (c[1][3:], c[2], c[3]) for v, c in zip(names, best[1])}, {f"{names[a]}/{names[b]}": round(x, 2) for (a, b), x in best[2].items()})
f = OUT / "chosen.json"
d = json.loads(f.read_text())
d["voxcpm"] = {v: c[1] for v, c in zip(names, best[1])}
f.write_text(json.dumps(d, indent=1))
