"""New options for one character whose voice was not approved; the approved voices stay untouched.

    options.py make qwen | make voxcpm | judge | lines      (voice environment)
    options.py page                                         (.tools/comfy_env, for Opus)
"""
import json
import sys

import bench
from bench import DEMO, OUT, ROOT

WHO = "david"
DIR = OUT / "david"
BASE = "native French speaker from France, natural everyday conversation, close microphone."
STYLES = {
    "A": ("Warm baritone", f"A man about sixty years old, {BASE} Warm, full, smooth baritone voice without any roughness. Calm, friendly, natural pace and lively, kind intonation."),
    "B": ("Gentle grandfather", f"A man about seventy years old, {BASE} Soft, mellow, slightly thin older voice, tender and smiling. Unhurried pace, gentle and affectionate intonation."),
    "C": ("Cheerful waiter", f"A man in his late fifties, {BASE} Rich, rounded, jovial baritone voice with a smile. Brisk, confident pace and generous, melodious intonation."),
    "D": ("Deep and clear", f"A man in his fifties, {BASE} Very deep, clear, velvety bass voice, clean and articulate. Steady, natural pace and composed, reassuring intonation."),
}
SEEDS = (1, 2, 3)
LINES = {"fr2": bench.LINES["fr2"], "fr5": bench.LINES["fr5"], "bill": ("French", "Voilà, monsieur. Un café et un croissant, ça fait quatre euros cinquante.")}


def load(engine):
    import torch
    if engine == "qwen":
        from qwen_tts import Qwen3TTSModel
        return Qwen3TTSModel.from_pretrained(bench.local("design"), device_map="cuda:0", dtype=torch.bfloat16, attn_implementation="sdpa")
    from voxcpm import VoxCPM
    return VoxCPM.from_pretrained(bench.local("voxcpm"), load_denoiser=False, optimize=False)


def make(engine):
    m, log = load(engine), {}
    for k, (_, design) in STYLES.items():
        for s in SEEDS:
            bench.seed(s); t = bench.time.time()
            if engine == "qwen":
                w, sr = m.generate_voice_design(text=DEMO, instruct=design, language="French")
                w = w[0]
            else:
                w, sr = m.generate(text=f"({design}){DEMO}", cfg_value=2.0, inference_timesteps=10), m.tts_model.sample_rate
            bench.save(DIR / f"{k}-{engine}-{s}.wav", w, sr, t, log)
    (DIR / f"log-{engine}.json").write_text(json.dumps(log, indent=1))


def judge():
    from judge import Judge, cos
    j = Judge()
    others = {c: j(ROOT / v["reference"], DEMO) for c, v in bench.VOICES.items()}
    out = {}
    for k in STYLES:
        rows = []
        for p in sorted(DIR.glob(f"{k}-*-?.wav")):
            x = j(p, DEMO)
            near = max((round(cos(x, o), 2), c) for c, o in others.items() if c != WHO)
            rows.append({"file": p.name, **{a: x[a] for a in ("wer", "lang", "lang_p", "f0", "syll_s")}, "near": near, "old": round(cos(x, others[WHO]), 2)})
            print(rows[-1], flush=True)
        # every word understood, sounds like a man of that age, unlike everyone else; then the most different from the others
        ok = [r for r in rows if r["wer"] == 0 and r["lang"] == "fr" and 70 <= r["f0"] <= 155 and r["near"][0] < .35]
        if ok:
            out[k] = min(ok, key=lambda r: r["near"][0])
    (DIR / "options.json").write_text(json.dumps(out, indent=1))
    print("OPTIONS", out)


def lines():
    import librosa
    import numpy as np
    from judge import Judge, cos
    m, opts, log, j = load("voxcpm"), json.loads((DIR / "options.json").read_text()), {}, None
    for k, o in opts.items():
        for n, (_, text) in LINES.items():
            for s in (7, 8, 9):
                bench.seed(s); t = bench.time.time()
                w = m.generate(text=text, prompt_wav_path=str(DIR / o["file"]), prompt_text=DEMO, reference_wav_path=str(DIR / o["file"]), cfg_value=2.0, inference_timesteps=10)
                y = librosa.resample(np.asarray(w, dtype=np.float32).squeeze(), orig_sr=m.tts_model.sample_rate, target_sr=16000)
                if np.mean(librosa.pyin(y, fmin=55, fmax=600, sr=16000)[1]) > .15:
                    break
            bench.save(DIR / f"line-{k}-{n}.wav", w, m.tts_model.sample_rate, t, log)
    del m
    j = Judge()
    for k, o in opts.items():
        ref = j(DIR / o["file"], DEMO)
        o["lines"] = {n: {"wer": x["wer"], "same": round(cos(ref, x), 2), "heard": x["heard"]} for n, (_, text) in LINES.items() for x in [j(DIR / f"line-{k}-{n}.wav", text)]}
        print(k, o["lines"], flush=True)
    (DIR / "options.json").write_text(json.dumps(opts, indent=1, ensure_ascii=False), encoding="utf-8")


def page():
    from page import NAMES, audio
    opts = json.loads((DIR / "options.json").read_text(encoding="utf-8"))
    logs = {**json.loads((DIR / "log-qwen.json").read_text()), **json.loads((DIR / "log-voxcpm.json").read_text())}
    cards = f"<section><h2>For comparison: the David you did not approve</h2>{audio(ROOT / bench.VOICES[WHO]['reference'])}</section>"
    cards += f"<section><h2>For comparison: James (approved)</h2>{audio(ROOT / bench.VOICES['james']['reference'])}</section>"
    for k, o in opts.items():
        eng = o["file"].split("-")[1]
        g = logs[f"david/{o['file']}"]
        rows = "".join(f"<tr><td>{LINES[n][1]}</td><td>{audio(DIR / f'line-{k}-{n}.wav')}</td></tr>" for n in LINES)
        rest = "".join(f"<tr><td>{q.stem[2:]}</td><td>{audio(q)}</td></tr>" for q in sorted(DIR.glob(f"{k}-*-?.wav")) if q.name != o["file"])
        cards += f"""<section><h2>{k} · {STYLES[k][0]}</h2><p class=m>{STYLES[k][1]}</p>{audio(DIR / o['file'])}
<p class=m>Designed with {NAMES[eng]}, made on this PC in {g['gen_s']} s for {g['audio_s']} s. Pitch {o['f0']} Hz, closest other character: {o['near'][1]} {o['near'][0]:.2f} (1 = identical). Every word understood.</p>
<h3>Further lines in this voice</h3><table>{rows}</table><details><summary>Other takes of {k}</summary><table>{rest}</table></details>
<label><input type=radio name=d value={k}> Choose {k}</label></section>"""
    (ROOT / "docs" / "character-voices-david.html").write_text(f"""<!doctype html><html lang=en><meta charset=utf-8><meta name=viewport content="width=device-width"><title>New voices for David</title>
<style>body{{font:16px/1.5 system-ui;max-width:860px;margin:2rem auto;padding:0 1rem;background:#edf0f5;color:#1d2733}}section{{background:#f6f8fb;border-radius:20px;padding:1rem 1.4rem;margin:1rem 0}}.m{{color:#556;font-size:.85rem}}audio{{width:100%;min-width:240px}}table{{width:100%}}td:first-child{{width:42%}}summary{{color:#3a5fa8;cursor:pointer}}button{{font:inherit;padding:.6rem 1.2rem;border:0;border-radius:12px;background:#3a5fa8;color:#fff}}input[type=text],textarea{{width:100%;font:inherit}}</style>
<h1>David: new voices to choose from</h1><p>Same dialogue and loudness as before. The other five voices are approved and unchanged.</p>{cards}
<section><label><input type=radio name=d value=none> None of these</label><p><input type=text id=n placeholder="What should be different? e.g. younger, slower, warmer, or another take"></p>
<button onclick="const r=document.querySelector('input[name=d]:checked');t.value='voice david = '+(r?r.value:'?')+(n.value?' ('+n.value+')':'')">Show my decision</button><textarea id=t rows=2></textarea></section></html>""", encoding="utf-8")


if __name__ == "__main__":
    {"make": lambda: make(sys.argv[2]), "judge": judge, "lines": lines, "page": page}[sys.argv[1]]()
