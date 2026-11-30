"""Measures generated voices: is the text understood (speech recognition), is it the same speaker, how high and how fast.

    .tools/voice/.venv/Scripts/python tools/voice/judge.py [choose]

Speech recognition (Whisper large-v3, MIT) catches wrong or missing words and a wrong language. It does NOT prove a native accent:
that needs a French listener. Speaker similarity: ECAPA embeddings (Apache 2.0), cosine; above about 0.5 usually the same person.
`choose` picks one candidate per character: understood first, then as different as possible from the other characters.
"""
import itertools
import json
import re
import sys
import unicodedata
from pathlib import Path

import librosa
import numpy as np
import torch
from bench import DEMO, LINES, OUT, SEEDS, VOICES


def norm(s):
    s = unicodedata.normalize("NFC", s.lower()).replace("’", "'").replace("18h20", "dix-huit heures vingt").replace("18h", "dix-huit heures ")
    for a, b in (("18", "dix-huit"), ("20", "vingt"), ("enchantée", "enchanté"), ("désolée", "désolé"), ("sûre", "sûr")):
        s = s.replace(a, b)
    return re.sub(r"[^\w]+", " ", s).split()


def wer(ref, hyp):
    r, h = norm(ref), norm(hyp)
    d = np.arange(len(h) + 1)
    for i, a in enumerate(r, 1):
        prev, d[0] = d[0], i
        for j, b in enumerate(h, 1):
            prev, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, prev + (a != b))
    return d[-1] / max(1, len(r))


class Judge:
    def __init__(self, gpu=False):
        if gpu:  # faster-whisper finds its CUDA libraries in PyTorch
            import os
            os.add_dll_directory(os.path.join(os.path.dirname(torch.__file__), "lib"))
            os.environ["PATH"] = os.path.join(os.path.dirname(torch.__file__), "lib") + os.pathsep + os.environ["PATH"]
        from faster_whisper import WhisperModel
        from speechbrain.inference.speaker import EncoderClassifier
        from speechbrain.utils.fetching import LocalStrategy
        self.asr = WhisperModel("Systran/faster-whisper-large-v3", device="cuda" if gpu else "cpu", compute_type="int8_float16" if gpu else "int8", cpu_threads=12)
        self.spk = EncoderClassifier.from_hparams("speechbrain/spkrec-ecapa-voxceleb", savedir=str(OUT.parents[1] / ".tools" / "voice" / "ecapa"), local_strategy=LocalStrategy.COPY)

    def __call__(self, path, text, lang="fr", detect=True):
        y, sr = librosa.load(path, sr=16000)
        seg, info = self.asr.transcribe(y, language=lang, beam_size=5, condition_on_previous_text=False)
        heard = " ".join(s.text.strip() for s in seg)
        det = self.asr.transcribe(y, beam_size=1)[1] if detect else info
        f0, voiced, _ = librosa.pyin(y, fmin=55, fmax=600, sr=sr)
        f0 = f0[voiced & ~np.isnan(f0)]
        f0 = f0 if len(f0) else np.array([1.0])  # no voice in it: shows as 1 Hz
        e = self.spk.encode_batch(torch.tensor(y)[None]).squeeze().numpy()
        active = librosa.effects.split(y, top_db=35)
        dur = sum(b - a for a, b in active) / sr
        return {"wer": round(float(wer(text, heard)), 3), "heard": heard, "lang": det.language, "lang_p": round(det.language_probability, 2),
                "f0": round(float(np.median(f0))), "f0_range": round(float(12 * np.log2(np.percentile(f0, 90) / np.percentile(f0, 10))), 1),
                "syll_s": round(len(re.findall(r"[aeiouyàâéèêëîïôûùœæ]+", text.lower())) / max(dur, .1), 1), "emb": (e / np.linalg.norm(e)).tolist()}


def cos(a, b):
    return float(np.dot(a["emb"], b["emb"]))


def main():
    j = Judge()
    if sys.argv[1:] == ["choose"]:
        chosen, rep = {}, {}
        for eng in ("qwen", "voxcpm"):
            c = {}
            for v in VOICES:
                for s in SEEDS:
                    p = OUT / eng / f"{v}-design-{s}.wav"
                    if p.exists():
                        c[(v, s)] = j(p, DEMO)
                        x = c[(v, s)]
                        print(eng, v, s, "wer", x["wer"], x["lang"], x["lang_p"], "f0", x["f0"], "rate", x["syll_s"], x["heard"][:200] if x["wer"] else "", flush=True)
            if not c:
                continue
            def off(v, x):  # semitones outside the range that fits the character
                lo, hi = VOICES[v]["pitch_hz"]
                return max(0, 12 * np.log2(lo / x["f0"]), 12 * np.log2(x["f0"] / hi))
            best = None
            for combo in itertools.product(SEEDS, repeat=len(VOICES)):
                xs = [c[(v, s)] for v, s in zip(VOICES, combo)]
                sims = [cos(a, b) for a, b in itertools.combinations(xs, 2)]
                score = (-3 * sum(x["wer"] for x in xs) - sum(1 - x["lang_p"] if x["lang"] == "fr" else 1 for x in xs) - 0.15 * sum(off(v, x) for v, x in zip(VOICES, xs)) - max(sims) - np.mean(sims), combo)
                best = max(best, score) if best else score
            chosen[eng] = {v: f"{v}-design-{s}.wav" for v, s in zip(VOICES, best[1])}
            rep[eng] = {f"{v}-{s}": {k: w for k, w in x.items() if k != "emb"} for (v, s), x in c.items()}
            print(eng, chosen[eng])
        (OUT / "chosen.json").write_text(json.dumps(chosen, indent=1))
        (OUT / "design-report.json").write_text(json.dumps(rep, indent=1, ensure_ascii=False), encoding="utf-8")
        return
    chosen = json.loads((OUT / "chosen.json").read_text())
    f = OUT / "report.json"
    rep = json.loads(f.read_text(encoding="utf-8")) if f.exists() else {}
    for eng in sys.argv[1:] or ("kokoro", "qwen", "voxcpm"):
        refs, lines = {}, {}
        for v in VOICES:
            p = OUT / eng / (f"{v}.wav" if eng == "kokoro" else chosen.get(eng, {}).get(v, "none"))
            if not p.exists():
                continue
            refs[v] = j(p, DEMO)
            for k, (lang, text) in LINES.items():
                q = OUT / eng / f"{v}-{k}.wav"
                if q.exists():
                    lines[(v, k)] = j(q, text, {"French": "fr", "English": "en", "Spanish": "es", "German": "de"}[lang])
        if not refs:
            continue
        pair = {f"{a}/{b}": round(cos(refs[a], refs[b]), 2) for a, b in itertools.combinations(refs, 2)}
        rep[eng] = {"ref": {v: {k: x for k, x in r.items() if k != "emb"} for v, r in refs.items()}, "between_characters": pair,
                    "lines": {f"{v}-{k}": {**{a: b for a, b in x.items() if a != "emb"}, "same_speaker": round(cos(refs[v], x), 2),
                              "closest": max(refs, key=lambda o: cos(refs[o], x))} for (v, k), x in lines.items()}}
        print("==", eng, "mean WER demo", round(np.mean([r["wer"] for r in refs.values()]), 3), "closest pair", max(pair.items(), key=lambda t: t[1]), "james/david", pair.get("james/david"))
        for v, r in refs.items():
            ls = {k: x for (vv, k), x in lines.items() if vv == v}
            fr = [x for k, x in ls.items() if k.startswith("fr")]
            print(f"  {v:6} wer {r['wer']} {r['lang']} {r['lang_p']} f0 {r['f0']} range {r['f0_range']} rate {r['syll_s']}", "| lines fr wer", round(np.mean([x["wer"] for x in fr]), 3) if fr else "-",
                  "same", [round(cos(r, x), 2) for x in ls.values()], "| others", {k: ls[k]["wer"] for k in ls if not k.startswith("fr")},
                  "| wrong", [(k, x["heard"]) for k, x in ls.items() if x["wer"] > 0], "" if not r["wer"] else r["heard"], flush=True)
    (OUT / "report.json").write_text(json.dumps(rep, indent=1, ensure_ascii=False), encoding="utf-8")


if __name__ == "__main__":
    main()
