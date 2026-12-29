"""Records every scripted conversation line and everything lessons say, in the approved voices, and builds the app's voice assets.

    .tools/voice/.venv/Scripts/python tools/voice/record.py make [lang]     # VoxCPM2: one take per line, several if a take is rejected
    .tools/voice/.venv/Scripts/python tools/voice/record.py phrase [lang]   # what is still missing, said inside a short phrase
    .tools/voice/.venv/Scripts/python tools/voice/record.py redo [lang]     # words neither check heard right: again, kept only if better
    .tools/comfy_env/.venv/Scripts/python tools/voice/record.py pack [lang] # Opus files and manifests in app/src/main/assets/voices

Who speaks comes from app/src/main/assets/character-roles.json, the voice from voices.json. A reference recording that is not exactly
the approved one stops everything. Automatic checks per take: a voice in it, the right words (as sounds, so "18h20" and "dix-huit heures
vingt" are equal), the right speaker, a plausible length. A line without a good take gets no recording: the phone's voice says it.
None of this replaces a native listener (docs/voice-review-fr.html).
"""
import hashlib
import json
import re
import subprocess
import sys
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import bench
from bench import DEMO, OUT, ROOT, VOICES

DATA = json.loads((Path(__file__).parent / "voices.json").read_text(encoding="utf-8"))
LANG = sys.argv[2] if len(sys.argv) > 2 else "fr"
TAKES = OUT / f"takes-{LANG}"
ASSETS = ROOT / "app" / "src" / "main" / "assets" / "voices"
LOG = TAKES / "log.json"
ESPEAK = {"fr": "fr-fr", "es": "es", "de": "de"}
# The same words, punctuated the way the engine says them properly. What the app shows does not change.
SPOKEN = {("david", "Parfait. On commence !"): "Parfait, on commence !",
          # The letter M, which the engine reads as "mieux" or "hein".
          ("sarah", "Allez tout droit, puis à gauche. Une table pour deux, à Paris, avec M. ! Vous y allez ?"): "Allez tout droit, puis à gauche. Une table pour deux, à Paris, avec Emme ! Vous y allez ?",
          ("sarah", "M. ? Je connais Marc, Marie et Michel. Michel, c'est mon mari. Ce n'est pas lui, j'espère !"): "Emme ? Je connais Marc, Marie et Michel. Michel, c'est mon mari. Ce n'est pas lui, j'espère !"}
# Short words the engine said wrong in every take, given to it in another spelling of the same sound. The app still shows the word.
SAY = {"y": "I", "eu": "U", "queue": "Keu", "août": "Oute", "bu": "Bue", "œufs": "Eux"}
# Words that sound exactly alike: without a good take of its own, a word plays the speaker's take of the other.
SAME_SOUND = {"ans": "an", "en": "an", "ont": "on"}
SEEDS = tuple(range(7, 13)) + tuple(range(20, 28)) + tuple(range(30, 34))
EXCLAIM = 30  # from this seed on, a word or tile still without a good take is said with "!" instead of "."


def locked():
    for c, v in VOICES.items():
        if hashlib.sha256((ROOT / v["reference"]).read_bytes()).hexdigest() != v["sha256"] or v["status"] != "approved":
            sys.exit(f"{c}: the reference is not the approved recording of {v['id']}")


def tokens(sentence):
    """The tiles of the sentence exercises (AnswerChecker.tokenize)."""
    return [t for t in (w.strip(".,!?¿¡;:\"“”«»()…") for w in sentence.split()) if t]


def content():
    """Every stage pack of the course, merged: levels in order, vocabulary, sentences and scenarios together."""
    out = {"levels": [], "vocab": {}, "sentences": {}, "scenarios": {}, "episodes": {}}
    for f in sorted((ROOT / "content-packs" / "build").glob(f"{LANG}-en-s[0-9][0-9].json")):
        p = json.loads(f.read_text(encoding="utf-8"))
        out["levels"] += p["levels"]
        for k in ("vocab", "sentences", "scenarios", "episodes"):
            out[k].update(p.get(k, {}))
    return out


def narration():
    """{text: (cast member, kind)}: every word, form, sentence and tile a lesson can say. Each has exactly one narrator, the one of the unit that
    introduces it, so a word always sounds the same. Who narrates a unit is data: voices.json, "narrators"."""
    pack, who, out = content(), DATA["narrators"].get(LANG, {}), {}
    for level in pack["levels"]:
        for u in level["units"]:
            if not (c := who.get(u["id"])):
                continue
            for k in u["lessons"]:
                for v in k["vocab"]:
                    e = pack["vocab"][v]
                    for t in (e["text"], e.get("feminine"), e.get("plural")):
                        if t:
                            out.setdefault(t, (c, "word"))
                for q in k["sentences"]:
                    out.setdefault(pack["sentences"][q]["text"], (c, "sentence"))
                    if f := pack["sentences"][q].get("from"):  # "Say it another way": the other form, in the same voice
                        out.setdefault(f, (c, "sentence"))
    first = {}
    for level in pack["levels"]:
        for u in level["units"]:
            for k in u["lessons"]:
                for q in k["sentences"]:
                    for t in tokens(pack["sentences"][q]["text"]) + tokens(pack["sentences"][q].get("from", "")):
                        if u["id"] in who:
                            first.setdefault(t.lower(), who[u["id"]])
    have = {t.lower() for t in out}
    for e in list(pack["sentences"].values()):  # examples no lesson uses
        if who:
            out.setdefault(e["text"], (next(iter(who.values())), "sentence"))
            for t in tokens(e["text"]):
                first.setdefault(t.lower(), next(iter(who.values())))
    for t, c in first.items():
        if t not in have:
            out[t] = (c, "tile")
    for e in pack["vocab"].values():
        if who:
            out.setdefault(e["text"], (next(iter(who.values())), "word"))
    return out


def wanted():
    """(cast member, text, kind) of everything a character says."""
    pack = content()
    roles = json.loads((ROOT / "app" / "src" / "main" / "assets" / "character-roles.json").read_text(encoding="utf-8"))["roles"]
    out = {}
    for sid, sc in pack["scenarios"].items():
        for t in sc["turns"]:
            if c := roles.get(sid, {}).get(t["by"]):
                out[(c, t["say"])] = "line"
        for who in {t["by"] for t in sc["turns"]}:
            if c := roles.get(sid, {}).get(who):
                out.update({(c, x): "line" for x in sc.get("retry", [])})
    for eid, ep in pack["episodes"].items():  # Kami Newsroom: the cast says its lines and outros
        for t in ep["lines"] + list(ep["outro"].values()):
            if c := roles.get(eid, {}).get(t["by"]):
                out[(c, t["say"])] = "line"
    for t, (c, kind) in narration().items():
        out.setdefault((c, t), kind)
    return sorted((c, t, k) for (c, t), k in out.items())


def spoken(c, text, kind):
    """What the engine is given. A word alone is said as a sentence of one word; what the app shows does not change."""
    if (c, text) in SPOKEN:
        return SPOKEN[(c, text)]
    if kind in ("line", "sentence"):
        return text
    w = SAY.get(text, text).rstrip(".…")
    return w[:1].upper() + w[1:] + "."


def name(c, text):
    return hashlib.sha1(f"{VOICES[c]['id']}|{LANG}|{text}".encode()).hexdigest()[:12]


# How speech recognition writes centuries.
CENTURY = {"IIe": "deuxième", "XVIe": "seizième", "XVIIIe": "dix-huitième"}


def phones(text):
    text = re.sub(r"\b[IVX]+e\b", lambda m: CENTURY.get(m[0], m[0]), text)
    text = text.replace("nonante", "90")  # recognition writes the number; whether "nonante" was said is for the phoneme check
    # How speech recognition writes prices, times and weights.
    for a, b in ((r"(\d+)[,.](\d\d)\s*(?:€|euros?)", r"\1 euros \2"), (r"(\d+)\s*€", r"\1 euros"), (r"(\d+)\s*h\s*(\d\d)", r"\1 heures \2"), (r"(\d+)\s*h\b", r"\1 heures"),
                 (r"\b1\s*kg\b", "un kilo"), (r"(\d+)\s*kg\b", r"\1 kilos")):
        text = re.sub(a, b, text)
    if LANG == "fr":
        from phonemes import plain
        text = plain(text)
    p = subprocess.run(["C:/Program Files/eSpeak NG/espeak-ng", "-q", "--ipa", "-v", ESPEAK[LANG], text], capture_output=True).stdout.decode("utf-8", "replace")
    return re.sub(r"\([a-z-]+\)|[\sˈˌː‿\u0361.-]+", "", p)


def per(a, b):
    x, y = phones(a), phones(b)
    d = list(range(len(y) + 1))
    for i, p in enumerate(x, 1):
        prev, d[0] = d[0], i
        for j, q in enumerate(y, 1):
            prev, d[j] = d[j], min(d[j] + 1, d[j - 1] + 1, prev + (p != q))
    return d[-1] / max(1, len(x))


def voice(y):
    """The least voiced stretch of speech (until a pause): the share of its frames that are periodic. Voice is, a whisper is not.
    Control: whispered noise 0.07, the approved references 0.37 to 1.0. (A pitch tracker proved unreliable on short stretches.)"""
    import librosa
    import numpy as np

    def share(x):
        n, best = 640, []
        for i in range(0, len(x) - n, 320):
            f = x[i:i + n] - x[i:i + n].mean()
            if np.sqrt((f ** 2).mean()) < .25 * np.sqrt((x ** 2).mean()):
                continue
            a = np.correlate(f, f, "full")[n - 1:]
            lags = np.arange(35, 267)
            best.append((a[lags] / np.maximum(a[0] * (n - lags) / n, 1e-9)).max())
        return float(np.mean(np.array(best) > .6)) if best else 0.0
    parts = [y[a:b] for a, b in librosa.effects.split(y, top_db=35, frame_length=2048, hop_length=512)]
    long = [x for x in parts if len(x) >= 4800]
    return min(share(x) for x in long) if long else max((share(x) for x in parts), default=0.0)


THREE = 20  # from this seed on, words and tiles are said three times in one take
PITCH = {"tina": 256, "sarah": 204, "james": 130, "david": 100, "lucas": 282, "kami": 255}
# Takes of everything that is short are made several times at once and the best is kept; a longer line only again if its take is not good.
SEVERAL = {"line": 1, "sentence": 2, "word": 4, "tile": 3}
LIMIT = {"line": .25, "sentence": .22, "word": .34, "tile": .4}  # share of sounds heard wrong (phonemes.py)


def rank(q):
    return (-len(q["rejected"]), -(q.get("sounds", 2) + .5 * q.get("per", 1)), q.get("same", 0))


def thirds(f):
    """Cuts a take of "Word. Word. Word." at its pauses. Nothing if there are not exactly three stretches: a wrong cut would be a wrong word."""
    import librosa
    import soundfile as sf
    y, sr = librosa.load(f, sr=None)
    cuts = []
    for a, b in librosa.effects.split(y, top_db=38, frame_length=2048, hop_length=256):
        if cuts and a - cuts[-1][1] < .16 * sr:
            cuts[-1][1] = b
        else:
            cuts.append([a, b])
    cuts = [c for c in cuts if c[1] - c[0] > .1 * sr]
    if len(cuts) != 3:
        return []
    out = []
    for n, (a, b) in enumerate(cuts):
        g = f.with_name(f"{f.stem}{'abc'[n]}.wav")
        sf.write(g, y[max(0, a - int(.06 * sr)): b + int(.1 * sr)], sr)
        out.append(g)
    return out


def assess(f, c, text, kind, judge, ear, refs):
    import librosa
    from judge import cos
    y, _ = librosa.load(f, sr=16000)
    active = sum(b - a for a, b in librosa.effects.split(y, top_db=35)) / 16000
    syll = max(1, len(re.findall(r"[aeiouyàâéèêëîïôûùœæ]+", text.lower())))
    x = {"take": f.name, "voiced": 0.0, "syll_s": round(syll / max(active, .05), 1), "audio_s": round(len(y) / 16000, 2), "rejected": ["no voice or odd length"]}
    if len(y) < 2400 or active < .1:
        return x
    x["voiced"] = round(voice(y), 2)
    short = kind in ("word", "tile")
    if x["voiced"] < (.3 if short else .35) or not (.6 if short else 1.5) <= x["syll_s"] <= 11 or active > 1.5 + syll * .8:
        return x
    r = judge(f, text, LANG, detect=False)
    sims = {o: cos(refs[o], r) for o in refs}
    x.update(per=round(per(text, r["heard"]), 3), heard=r["heard"], f0=r["f0"], same=round(sims[c], 2), closest=max(sims, key=sims.get), **ear(y, text))
    why = []
    if not short:
        if x["per"] > .08 or x["sounds"] > LIMIT[kind]:
            why.append("words" if x["per"] > .08 else "sounds")
    # Alone, a word is easily written as another one that sounds alike: either ear may confirm it.
    elif x["sounds"] > LIMIT[kind] and not (x["per"] == 0 and x["sounds"] <= .6):
        why.append("sounds")
    # On one syllable the speaker measure is weak (it calls many voices "Lucas", whose reference is the lightest): there the pitch must fit.
    if x["closest"] != c and not (short and active < .8 and sims[c] > sims[x["closest"]] - .12 and abs(12 * __import__("math").log2(max(r["f0"], 1) / PITCH[c])) < 5):
        why.append("speaker")
    x["rejected"] = why
    return x


def accepted(e):
    """What pack keeps: no doubt, or only the phoneme check doubts what recognition heard exactly. make and phrase leave it alone."""
    return not e["rejected"] or (e["rejected"] == ["sounds"] and e.get("per") == 0)


def make():
    """Rounds: the speaking model makes takes of everything still missing, then leaves the GPU to the checks. May be interrupted and started again."""
    import gc
    import librosa
    import numpy as np
    import soundfile as sf
    import torch
    locked()
    TAKES.mkdir(parents=True, exist_ok=True)
    log = json.loads(LOG.read_text(encoding="utf-8")) if LOG.exists() else {}
    everything = wanted()
    for n, s in enumerate(SEEDS):
        def open_(c, t, k):
            e = log.get(name(c, t))
            return e is None or not accepted(e) or (s < THREE and len(e.get("tried", [])) < SEVERAL[k])
        todo = [(c, t, k) for c, t, k in everything if open_(c, t, k) and s not in log.get(name(c, t), {}).get("tried", [])]
        if not todo:
            continue
        from voxcpm import VoxCPM
        m = VoxCPM.from_pretrained(bench.local("voxcpm"), load_denoiser=False, optimize=False)
        sr = m.tts_model.sample_rate
        for c, text, kind in todo:
            f = TAKES / f"{name(c, text)}-{s}.wav"
            if not f.exists():
                bench.seed(s)
                ref = str(ROOT / VOICES[c]["reference"])
                said = spoken(c, text, kind)
                if s >= EXCLAIM and kind in ("word", "tile"):
                    said = said.rstrip(".") + " !"
                w = np.asarray(m.generate(text=" ".join([said] * (3 if s >= THREE and kind in ("word", "tile") else 1)), prompt_wav_path=ref, prompt_text=DEMO, reference_wav_path=ref, cfg_value=2.0, inference_timesteps=10), dtype=np.float32).squeeze()
                sf.write(f, w, sr)
        print("round", s, "made", len(todo), flush=True)
        del m
        gc.collect(); torch.cuda.empty_cache()
        from judge import Judge, cos
        from phonemes import Ear
        judge, ear = Judge(gpu=True), Ear()
        refs = {c: judge(ROOT / v["reference"], DEMO, detect=False) for c, v in VOICES.items()}
        for c, text, kind in todo:
            k = name(c, text)
            # A word alone may be said three times in one take: each time is a candidate of its own.
            for f in [TAKES / f"{k}-{s}.wav"] if s < THREE or kind not in ("word", "tile") else thirds(TAKES / f"{k}-{s}.wav"):
                x = assess(f, c, text, kind, judge, ear, refs)
                old = log.get(k)
                if old is None or "sounds" not in old or rank(x) > rank(old):
                    log[k] = {"character": c, "voice": VOICES[c]["id"], "kind": kind, "text": text, **x, "tried": (old or {}).get("tried", [])}
            if k in log:
                log[k]["tried"] = log[k].get("tried", []) + [s]
        LOG.write_text(json.dumps(log, indent=1, ensure_ascii=False), encoding="utf-8")
        bad = [v for v in log.values() if v["rejected"]]
        print("round", s, "rejected:", len(bad), {q: sum(v["kind"] == q for v in bad) for q in SEVERAL}, flush=True)
        del judge, ear
        gc.collect(); torch.cuda.empty_cache()
    print("DONE", len(log), [(v["character"], v["kind"], v["text"], v["rejected"], v.get("heard"), v.get("sounds")) for v in log.values() if v["rejected"]], flush=True)


PHRASE_SEEDS = tuple(range(40, 48))


REDO_SEEDS = tuple(range(50, 58))
RESPELL_SEEDS = tuple(range(60, 68))  # new seeds, so takes made before the respellings are not reused


def doubtful(e):
    """A word kept although neither ear heard it right: recognition wrote another word and the phoneme check found a wrong sound."""
    return not accepted(e) or (e["kind"] in ("word", "tile") and e.get("per", 1) > 0 and e.get("sounds", 1) > .1)


def phrase(seeds=PHRASE_SEEDS, again=lambda e: not accepted(e)):
    """For what still has no good take: the text said inside "Alors. … Merci." and the middle cut out at its pauses, so it is
    neither the first nor the last thing the engine says (where words were misheard or cut off). A line is retried as it is."""
    import gc
    import numpy as np
    import soundfile as sf
    import torch
    locked()
    log = json.loads(LOG.read_text(encoding="utf-8"))
    for s in seeds:
        todo = [(c, t, k) for c, t, k in wanted() if name(c, t) in log and again(log[name(c, t)])]  # never made: that is for make
        print("seed", s, "open", len(todo), flush=True)
        if not todo:
            break
        from voxcpm import VoxCPM
        m = VoxCPM.from_pretrained(bench.local("voxcpm"), load_denoiser=False, optimize=False)
        for c, text, kind in todo:
            f = TAKES / f"{name(c, text)}-p{s}.wav"
            if f.exists():
                continue
            bench.seed(s)
            ref = str(ROOT / VOICES[c]["reference"])
            said = spoken(c, text, kind) if kind == "line" else f"Alors. {spoken(c, text, kind)} Merci."
            w = np.asarray(m.generate(text=said, prompt_wav_path=ref, prompt_text=DEMO, reference_wav_path=ref, cfg_value=2.0, inference_timesteps=10), dtype=np.float32).squeeze()
            sf.write(f, w, m.tts_model.sample_rate)
        del m
        gc.collect(); torch.cuda.empty_cache()
        from judge import Judge
        from phonemes import Ear
        judge, ear = Judge(gpu=True), Ear()
        refs = {c: judge(ROOT / v["reference"], DEMO, detect=False) for c, v in VOICES.items()}
        for c, text, kind in todo:
            f = TAKES / f"{name(c, text)}-p{s}.wav"
            parts = [f] if kind == "line" else thirds(f)[1:2]  # the middle of exactly three stretches, or nothing
            for g in parts:
                x = assess(g, c, text, kind, judge, ear, refs)
                old = log[name(c, text)]
                if (accepted(x) and not accepted(old)) or rank(x) > rank(old):
                    log[name(c, text)] = {**old, **x, "tried": old.get("tried", []) + [f"p{s}"]}
        LOG.write_text(json.dumps(log, indent=1, ensure_ascii=False), encoding="utf-8")
        del judge, ear
        gc.collect(); torch.cuda.empty_cache()
    print("DONE", [(v["character"], v["kind"], v["text"], v["rejected"], v.get("heard")) for v in log.values() if v["rejected"]
                   and not (v["rejected"] == ["sounds"] and v.get("per") == 0)], flush=True)


def pack():
    from page import opus
    locked()
    log = json.loads(LOG.read_text(encoding="utf-8"))
    (ASSETS / LANG).mkdir(parents=True, exist_ok=True)
    for f in (ASSETS / LANG).glob("*.ogg"):
        f.unlink()
    clips, told, missing = {c: {} for c in VOICES}, narration(), []

    def put(c, text, wav):
        (ASSETS / LANG / f"{name(c, text)}.ogg").write_bytes(opus(wav))
        clips[c][text] = name(c, text)
    for c, text, _ in wanted():
        e = log.get(name(c, text), {"rejected": ["not made"]})
        # Speech recognition heard exactly the right sounds and only the phoneme check doubts it: kept, and listed as weak.
        o = log.get(name(c, SAME_SOUND.get(text, text)))
        if not accepted(e) and o and o["character"] == c and accepted(o):
            e = o
        if not accepted(e):
            missing.append((c, text, e["rejected"]))
        else:
            put(c, text, TAKES / e["take"])
    if LANG == "fr":  # the dialogue all six say, from the approved recordings themselves
        for c, v in VOICES.items():
            put(c, DEMO, ROOT / v["reference"])
    narrators = {}
    for t, (c, _) in sorted(told.items()):
        if t in clips[c]:
            narrators.setdefault(c, []).append(t)
    (ASSETS / f"{LANG}.json").write_text(json.dumps({"language": LANG, "demo": DEMO if LANG == "fr" else "", "clips": clips, "narrators": narrators}, ensure_ascii=False, indent=0) + "\n", encoding="utf-8", newline="\n")
    (ASSETS / "voices.json").write_text(json.dumps({
        "about": "Voice per cast member (tools/voice/voices.json). 'device' is the phone's own voice. tutor: AI replies. Lessons: narrators in the language files.",
        "tutor": "device",
        "voices": {c: {"id": v["id"], "engine": v["made_with"]["lines"], "design": v["made_with"]["design"]} for c, v in VOICES.items()},
    }, ensure_ascii=False, indent=1) + "\n", encoding="utf-8", newline="\n")
    lines = sorted(({k: v.get(k) for k in ("character", "voice", "kind", "text", "take", "heard", "heard_ipa", "wrong", "sounds", "per", "same", "closest", "voiced", "f0", "audio_s", "rejected")}
                    for v in log.values()), key=lambda v: (v["character"], v["kind"], v["text"]))
    (Path(__file__).parent / f"recordings-{LANG}.json").write_text(json.dumps({"about": "How every recording was made and what the automatic checks measured. sounds: share of sounds heard wrong "
        "(phonemes.py); per: the same from speech recognition; same: similarity to the approved reference; voiced: least voiced stretch. Machines' ears: no judgement of accent.",
        "lines": lines}, ensure_ascii=False, indent=1) + "\n", encoding="utf-8", newline="\n")
    files = list((ASSETS / LANG).glob("*.ogg"))
    print(len(files), "files", sum(f.stat().st_size for f in files) // 1024, "KB;", {c: len(x) for c, x in clips.items()}, "narration", {c: len(x) for c, x in narrators.items()}, "without recording:", missing)


def rejudge():
    """Checks every doubted take again, as it is, against the current expected pronunciation. Nothing new is recorded."""
    from judge import Judge
    from phonemes import Ear
    log = json.loads(LOG.read_text(encoding="utf-8"))
    judge, ear = Judge(gpu=True), Ear()
    refs = {c: judge(ROOT / v["reference"], DEMO, detect=False) for c, v in VOICES.items()}
    for k, e in log.items():
        if e["rejected"] and (TAKES / e["take"]).exists():
            log[k] = {**e, **assess(TAKES / e["take"], e["character"], e["text"], e["kind"], judge, ear, refs)}
    LOG.write_text(json.dumps(log, indent=1, ensure_ascii=False), encoding="utf-8")
    print("DONE still doubted:", [(v["character"], v["text"]) for v in log.values() if v["rejected"]], flush=True)


if __name__ == "__main__":
    {"make": make, "phrase": phrase, "redo": lambda: phrase(REDO_SEEDS, doubtful), "respell": lambda: phrase(RESPELL_SEEDS, doubtful), "rejudge": rejudge, "pack": pack}[sys.argv[1]]()
