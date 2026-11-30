"""Records every scripted conversation line in its character's approved voice, and builds the app's voice assets.

    .tools/voice/.venv/Scripts/python tools/voice/record.py make [lang]     # VoxCPM2: one take per line, several if a take is rejected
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

LANG = sys.argv[2] if len(sys.argv) > 2 else "fr"
TAKES = OUT / f"takes-{LANG}"
ASSETS = ROOT / "app" / "src" / "main" / "assets" / "voices"
LOG = TAKES / "log.json"
ESPEAK = {"fr": "fr-fr", "es": "es", "de": "de"}
# The same words, punctuated the way the engine says them properly. What the app shows does not change.
SPOKEN = {("david", "Parfait. On commence !"): "Parfait, on commence !"}
SEEDS = tuple(range(7, 19))


def locked():
    for c, v in VOICES.items():
        if hashlib.sha256((ROOT / v["reference"]).read_bytes()).hexdigest() != v["sha256"] or v["status"] != "approved":
            sys.exit(f"{c}: the reference is not the approved recording of {v['id']}")


def wanted():
    """(cast member, text) of every line a character can say. The scenario's own name plays no part."""
    pack = json.loads((ROOT / "content-packs" / "build" / f"{LANG}-en-s01.json").read_text(encoding="utf-8"))
    roles = json.loads((ROOT / "app" / "src" / "main" / "assets" / "character-roles.json").read_text(encoding="utf-8"))["roles"]
    out = set()
    for sid, sc in pack["scenarios"].items():
        for t in sc["turns"]:
            if c := roles.get(sid, {}).get(t["by"]):
                out.add((c, t["say"]))
        for who in {t["by"] for t in sc["turns"]}:
            if c := roles.get(sid, {}).get(who):
                out.update((c, x) for x in sc.get("retry", []))
    return sorted(out)


def name(c, text):
    return hashlib.sha1(f"{VOICES[c]['id']}|{LANG}|{text}".encode()).hexdigest()[:12]


def phones(text):
    # How speech recognition writes prices, times and weights.
    for a, b in ((r"(\d+)[,.](\d\d)\s*(?:€|euros?)", r"\1 euros \2"), (r"(\d+)\s*€", r"\1 euros"), (r"(\d+)\s*h\s*(\d\d)", r"\1 heures \2"), (r"(\d+)\s*h\b", r"\1 heures"),
                 (r"\b1\s*kg\b", "un kilo"), (r"(\d+)\s*kg\b", r"\1 kilos")):
        text = re.sub(a, b, text)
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


def make():
    """Rounds: the speaking model makes a take of every line still missing, then leaves the GPU to speech recognition."""
    import gc
    import librosa
    import numpy as np
    import soundfile as sf
    import torch
    locked()
    TAKES.mkdir(parents=True, exist_ok=True)
    log = json.loads(LOG.read_text(encoding="utf-8")) if LOG.exists() else {}
    for s in SEEDS:
        todo = [(c, t) for c, t in wanted() if log.get(name(c, t), {"rejected": ["none yet"]})["rejected"]]
        if not todo:
            break
        from voxcpm import VoxCPM
        m, times = VoxCPM.from_pretrained(bench.local("voxcpm"), load_denoiser=False, optimize=False), {}
        sr = m.tts_model.sample_rate
        for c, text in todo:
            f = TAKES / f"{name(c, text)}-{s}.wav"
            if not f.exists():
                bench.seed(s); t = bench.time.time()
                ref = str(ROOT / VOICES[c]["reference"])
                w = np.asarray(m.generate(text=SPOKEN.get((c, text), text), prompt_wav_path=ref, prompt_text=DEMO, reference_wav_path=ref, cfg_value=2.0, inference_timesteps=10), dtype=np.float32).squeeze()
                sf.write(f, w, sr)
                times[f.name] = round(bench.time.time() - t, 2)
        print("round", s, "made", len(todo), flush=True)
        del m
        gc.collect(); torch.cuda.empty_cache()
        from judge import Judge, cos
        judge = Judge(gpu=True)
        refs = {c: judge(ROOT / v["reference"], DEMO, detect=False) for c, v in VOICES.items()}
        for c, text in todo:
            k = name(c, text)
            f = TAKES / f"{k}-{s}.wav"
            y, _ = librosa.load(f, sr=16000)
            active = sum(b - a for a, b in librosa.effects.split(y, top_db=35)) / 16000
            syll = max(1, len(re.findall(r"[aeiouyàâéèêëîïôûùœæ]+", text.lower())))
            voiced = voice(y)
            x = {"take": f.name, "voiced": round(voiced, 2), "syll_s": round(syll / max(active, .05), 1), "gen_s": times.get(f.name), "audio_s": round(len(y) / 16000, 2)}
            why = []
            if voiced < .35 or not 1.5 <= x["syll_s"] <= 11:
                why.append("no voice or odd length")
            else:
                r = judge(f, text, LANG, detect=False)
                sims = {o: cos(refs[o], r) for o in refs}
                x.update(per=round(per(text, r["heard"]), 3), heard=r["heard"], f0=r["f0"], same=round(sims[c], 2), closest=max(sims, key=sims.get))
                if x["per"] > .08:
                    why.append("words")
                if x["closest"] != c:
                    why.append("speaker")
            x["rejected"] = why
            old = log.get(k)
            rank = lambda q: (-len(q["rejected"]), -q.get("per", 1), q.get("same", 0))
            if old is None or rank(x) > rank(old):
                log[k] = {"character": c, "voice": VOICES[c]["id"], "text": text, **x}
        LOG.write_text(json.dumps(log, indent=1, ensure_ascii=False), encoding="utf-8")
        print("round", s, "still rejected:", [(v["character"], v["text"], v["rejected"], v.get("heard")) for v in log.values() if v["rejected"]], flush=True)
        del judge
        gc.collect(); torch.cuda.empty_cache()
    print("DONE", len(log), flush=True)


def pack():
    from page import opus
    locked()
    log = json.loads(LOG.read_text(encoding="utf-8"))
    (ASSETS / LANG).mkdir(parents=True, exist_ok=True)
    for f in (ASSETS / LANG).glob("*.ogg"):
        f.unlink()
    clips = {c: {} for c in VOICES}

    def put(c, text, wav):
        (ASSETS / LANG / f"{name(c, text)}.ogg").write_bytes(opus(wav))
        clips[c][text] = name(c, text)
    for c, text in wanted():
        if not log[name(c, text)]["rejected"]:
            put(c, text, TAKES / log[name(c, text)]["take"])
    if LANG == "fr":  # the dialogue all six say, from the approved recordings themselves
        for c, v in VOICES.items():
            put(c, DEMO, ROOT / v["reference"])
    (ASSETS / f"{LANG}.json").write_text(json.dumps({"language": LANG, "demo": DEMO if LANG == "fr" else "", "clips": clips}, ensure_ascii=False, indent=1) + "\n", encoding="utf-8", newline="\n")
    (ASSETS / "voices.json").write_text(json.dumps({
        "about": "Voice per cast member (tools/voice/voices.json). 'device' is the phone's own voice. tutor: AI replies. lessons: words and sentences of lessons, which no character says.",
        "tutor": "device", "lessons": "device",
        "voices": {c: {"id": v["id"], "engine": v["made_with"]["lines"], "design": v["made_with"]["design"]} for c, v in VOICES.items()},
    }, ensure_ascii=False, indent=1) + "\n", encoding="utf-8", newline="\n")
    files = list((ASSETS / LANG).glob("*.ogg"))
    print(len(files), "files", sum(f.stat().st_size for f in files) // 1024, "KB;", {c: len(x) for c, x in clips.items()}, "without recording:", [v["text"] for v in log.values() if v["rejected"]])


if __name__ == "__main__":
    {"make": make, "pack": pack}[sys.argv[1]]()
