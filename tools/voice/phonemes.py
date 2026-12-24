"""Hears sounds, not words: wav2vec2 (facebook/wav2vec2-lv-60-espeak-cv-ft, Apache 2.0) writes the phonemes it hears, without a dictionary
that could repair a wrong sound. Compared with the phonemes the text should have (espeak-ng, fr-fr). It is a machine's ear: a help to find
weak recordings, not a judgement of accent.
"""
import json
import re
import subprocess

import numpy as np
import torch

REPO, REV = "facebook/wav2vec2-lv-60-espeak-cv-ft", "ae45363bf3413b374fecd9dc8bc1df0e24c3b7f4"


def plain(text):
    """Spellings espeak-ng reads wrong in French: "œ" (sœur as "s ɛ yʁ"), a lone "y" (the letter name "i grec"), and the English "wifi", "maths", "thune"."""
    for a, b in (("œ", "oe"), ("Œ", "Oe"), (r"(?i)(^|-)y\b", r"\1i"), (r"(?i)\bwifi\b", "wi-fi"), (r"(?i)\bmaths\b", "mat"), (r"(?i)\bthunes?\b", "tune")):
        text = re.sub(a, b, text)
    return text


assert plain("Vas-y, des œufs, le wifi, les maths") == "Vas-i, des oeufs, le wi-fi, les mat" and plain("y") == "i" and plain("Il y a") == "Il y a" and plain("la thune") == "la tune"


def expected(text, voice="fr-fr"):
    p = subprocess.run(["C:/Program Files/eSpeak NG/espeak-ng", "-q", "--ipa", "-v", voice, plain(text) if voice.startswith("fr") else text], capture_output=True).stdout.decode("utf-8", "replace")
    return re.sub(r"\([a-z-]+\)", "", p)


def units(ipa):
    """One entry per sound; a nasal vowel is one sound. Spellings of the same French sound are folded."""
    s = re.sub(r"[ˈˌː‿ˑ͡\s.\-|ʔ_]", "", ipa)
    for a, b in (("ɡ", "g"), ("r", "ʁ"), ("ɹ", "ʁ"), ("χ", "ʁ"), ("x", "ʁ"), ("ɛ̃", "1"), ("œ̃", "1"), ("æ̃", "1"), ("ɑ̃", "2"), ("ã", "2"), ("ɔ̃", "3"), ("õ", "3"), ("ʃ", "ʃ"), ("ɑ", "a"), ("ʲ", ""), ("ʰ", ""), ("̃", "")):
        s = s.replace(a, b)
    return list(s)


# Sounds a French ear hardly tells apart, or that fluent speech merges: half an error.
NEAR = [set(x) for x in ("eɛ", "oɔ", "øœə", "13", "23", "12", "jiɥ", "uw", "yɥ", "sz", "bp", "dt", "gk", "fv")]


def cost(a, b):
    return 0 if a == b else .5 if any(a in n and b in n for n in NEAR) else 1


def distance(want, got):
    """(share of wrong sounds, what was wrong)."""
    n, m = len(want), len(got)
    d = np.zeros((n + 1, m + 1)); d[:, 0] = np.arange(n + 1); d[0] = np.arange(m + 1)
    for i in range(1, n + 1):
        for j in range(1, m + 1):
            # a silent e may come or go
            dele = .3 if want[i - 1] == "ə" else 1
            ins = .3 if got[j - 1] == "ə" else 1
            d[i, j] = min(d[i - 1, j] + dele, d[i, j - 1] + ins, d[i - 1, j - 1] + cost(want[i - 1], got[j - 1]))
    i, j, wrong = n, m, []
    while i or j:
        if i and j and abs(d[i, j] - d[i - 1, j - 1] - cost(want[i - 1], got[j - 1])) < 1e-9:
            if cost(want[i - 1], got[j - 1]):
                wrong.append(f"{want[i - 1]}>{got[j - 1]}")
            i, j = i - 1, j - 1
        elif i and (not j or abs(d[i, j] - d[i - 1, j] - (.3 if want[i - 1] == "ə" else 1)) < 1e-9):
            wrong.append(f"{want[i - 1]}>-"); i -= 1
        else:
            wrong.append(f"->{got[j - 1]}"); j -= 1
    return float(d[n, m] / max(1, n)), wrong[::-1]


class Ear:
    def __init__(self):
        from huggingface_hub import snapshot_download
        from transformers import Wav2Vec2FeatureExtractor, Wav2Vec2ForCTC
        p = snapshot_download(REPO, revision=REV, local_files_only=True)
        self.fx = Wav2Vec2FeatureExtractor.from_pretrained(p)
        self.m = Wav2Vec2ForCTC.from_pretrained(p).to("cuda").eval()
        self.v = {i: t for t, i in json.load(open(p + "/vocab.json", encoding="utf-8")).items()}
        # only sounds French has may be heard: otherwise it reports the nearest sound of any language in the world
        french = set("pbtdkgfvszʃʒmnɲŋlʁjɥwiyueøoəɛœɔa123r ɡɑɹ") | {"ɛ̃", "ɑ̃", "ɔ̃", "œ̃", "aː", "iː", "eː", "oː", "uː", "yː", "ɛː", "ɔː", "øː", "œː", "ɑː"}
        self.mask = torch.tensor([t in french or t in ("<pad>", "|") for _, t in sorted(self.v.items())], device="cuda")

    def hear(self, y):
        """y: 16 kHz mono. Half a second of silence around it, as the model was trained on whole sentences."""
        y = np.pad(y, 8000)
        x = self.fx(y, sampling_rate=16000, return_tensors="pt").input_values.to("cuda")
        with torch.no_grad():
            l = self.m(x).logits[0]
        l[:, ~self.mask[: l.shape[1]]] = -1e9
        ids = torch.unique_consecutive(l.argmax(-1)).tolist()
        return "".join(self.v[i] for i in ids if not self.v[i].startswith("<"))

    def __call__(self, y, text):
        got = self.hear(y)
        e, wrong = distance(units(expected(text)), units(got))
        return {"sounds": round(e, 3), "heard_ipa": got, "wrong": wrong}
