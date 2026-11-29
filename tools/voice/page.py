"""Listening page for the owner, and the clips of the debug voice demo. Changes nothing the app uses.

    .tools/comfy_env/.venv/Scripts/python tools/voice/page.py <engine>      # docs/character-voices.html, app/src/debug/assets/voice-demo

Every clip is brought to the same loudness and stored as Opus (32 kbit/s, 48 kHz mono), which Android plays from API 21.
"""
import base64
import html
import io
import json
import sys
from pathlib import Path

import av
import numpy as np

sys.path.insert(0, str(Path(__file__).parent))
ROOT = Path(__file__).resolve().parents[2]
OUT = ROOT / "qa-evidence" / "voices"
VOICES = json.loads((Path(__file__).parent / "voices.json").read_text(encoding="utf-8"))["voices"]
DEMO = "Bonjour ! Enchanté de vous rencontrer. Vous allez bien ? Moi, je voudrais un café et un croissant, s'il vous plaît. Merci beaucoup, et à bientôt !"
NAMES = {"qwen": "Qwen3-TTS 1.7B", "voxcpm": "VoxCPM2", "kokoro": "Kokoro 82M (installed skill)"}
KOKORO = {"tina": "af_nova (English voice)", "sarah": "ff_siwis (its only French voice)", "james": "am_michael (English voice)", "david": "bm_george (English voice)",
          "lucas": "am_puck (English voice)", "kami": "af_sky (English voice)"}


def opus(path: Path) -> bytes:
    with av.open(str(path)) as c:
        rs = av.AudioResampler("flt", "mono", 48000)
        y = np.concatenate([f.to_ndarray().reshape(-1) for fr in c.decode(audio=0) for f in rs.resample(fr)])
    loud = y[np.abs(y) > 0.02] if (np.abs(y) > 0.02).any() else y
    y = y * (0.11 / max(float(np.sqrt(np.mean(loud ** 2))), 1e-6))
    y = y / max(1.0, float(np.abs(y).max()) / 0.95)
    quiet = np.flatnonzero(np.abs(y) > 0.01)
    y = y[max(0, quiet[0] - 2400): quiet[-1] + 7200]
    buf = io.BytesIO()
    with av.open(buf, "w", format="ogg") as o:
        s = o.add_stream("libopus", rate=48000)
        s.bit_rate = 32000
        s.layout = "mono"
        for i in range(0, len(y), 960):
            f = av.AudioFrame.from_ndarray((np.pad(y[i:i + 960], (0, max(0, 960 - len(y[i:i + 960])))) * 32767).astype(np.int16)[None], format="s16", layout="mono")
            f.sample_rate, f.pts = 48000, i
            o.mux(s.encode(f))
        o.mux(s.encode(None))
    return buf.getvalue()


def audio(path: Path) -> str:
    return f'<audio controls preload="none" src="data:audio/ogg;base64,{base64.b64encode(opus(path)).decode()}"></audio>' if path.exists() else "–"


def main():
    best = sys.argv[1]
    chosen = json.loads((OUT / "chosen.json").read_text())
    rep = json.loads((OUT / "report.json").read_text(encoding="utf-8"))
    logs = {e: json.loads((OUT / f"log-{e}-design.json").read_text()) for e in ("qwen", "voxcpm")}
    for e in logs:
        old = OUT / f"log-{e}-design-1.json"
        logs[e] = {**(json.loads(old.read_text()) if old.exists() else {}), **logs[e]}
    demo = ROOT / "app" / "src" / "debug" / "assets" / "voice-demo"
    demo.mkdir(parents=True, exist_ok=True)
    manifest, cards = {}, []
    other = "voxcpm" if best == "qwen" else "qwen"
    for c, v in VOICES.items():
        p = OUT / best / chosen[best][c]
        data = opus(p)
        (demo / f"{c}.ogg").write_bytes(data)
        manifest[c] = {"id": v["id"], "engine": NAMES[best], "model": "see tools/voice/bench.py MODELS", "languages": ["fr"], "clips": {f"fr|{DEMO}": f"voice-demo/{c}.ogg"}}
        r = rep[best]["ref"][c]
        src = p.resolve().relative_to(OUT).as_posix()
        g = logs[src.split('/')[0]].get(src, {})
        ln = {k[len(c) + 1:]: x for k, x in rep[best]["lines"].items() if k.startswith(c + "-")}
        same = np.mean([x["same_speaker"] for x in ln.values()])
        rows = "".join(f"<tr><td>{lab}</td><td>{audio(OUT / best / f'{c}-{k}.wav')}</td></tr>" for k, lab in
                       (("fr2", "Un bon vin blanc, ça coûte combien ?"), ("fr5", "Je suis désolé, le train de dix-huit heures vingt…"), ("fr6", "Merci"), ("en1", "The same voice in English"), ("es1", "in Spanish"), ("de1", "in German")))
        cards.append(f"""<section><h2>{c.title()} <small>{v['id']}</small></h2><p>{html.escape(v['age'])} · {html.escape(v['personality'])}</p>
<p class=d>{html.escape(v['design'])}</p><p><b>Proposed</b> — voice designed with {NAMES[src.split('/')[0]]}, every line spoken by {NAMES[best]}; French from France; made on this PC, free and offline, in {g.get('gen_s', '?')} s for {g.get('audio_s', '?')} s of sound, {len(data) // 1024} KB</p>{audio(p)}
<p class=m>Understood by speech recognition: {100 - round(r['wer'] * 100)}% · pitch {r['f0']} Hz · {r['syll_s']} syllables/s · same speaker in other lines {same:.2f}</p>
<details><summary>More lines in this voice</summary><table>{rows}</table></details>
<details><summary>Compare: other engines, same dialogue</summary><table><tr><td>{NAMES[other]}</td><td>{audio(OUT / other / json.loads((OUT / 'chosen-1.json').read_text())[other][c])}</td></tr>
<tr><td>{NAMES['kokoro']}: {KOKORO[c]}</td><td>{audio(OUT / 'kokoro' / f'{c}.wav')}</td></tr></table></details>
<details><summary>Other candidates for {c.title()}</summary><table>{''.join(f'<tr><td>{NAMES[e]} {q.stem.split("-")[-1]}</td><td>{audio(q)}</td></tr>' for e in (best, other) for q in sorted((OUT / e).glob(f'{c}-design-*.wav')) if q.resolve() != p.resolve())}</table></details>
<fieldset><legend>Your decision</legend><label><input type=radio name={c} value=approve> Approve</label> <label><input type=radio name={c} value=change> Change</label> <input name={c}-note placeholder="note, e.g. deeper, or the name of another candidate" size=44></fieldset></section>""")
    (demo / "manifest.json").write_text(json.dumps({"about": "Debug demo only. Not approved, not in release builds.", "voices": manifest}, ensure_ascii=False, indent=1), encoding="utf-8")
    pairs = rep[best]["between_characters"]
    table = "".join(f"<tr><td>{k}</td><td>{x}</td></tr>" for k, x in sorted(pairs.items(), key=lambda t: -t[1]))
    page = f"""<!doctype html><html lang=en><meta charset=utf-8><meta name=viewport content="width=device-width"><title>MultiLingo character voices</title>
<style>body{{font:16px/1.5 system-ui;max-width:860px;margin:2rem auto;padding:0 1rem;background:#edf0f5;color:#1d2733}}section{{background:#f6f8fb;border-radius:20px;padding:1rem 1.4rem;margin:1rem 0;box-shadow:0 6px 18px #cbd2de}}
h2 small,.m,.d{{color:#556;font-size:.85rem;font-weight:400}}audio{{width:100%;min-width:260px;height:38px}}table{{width:100%}}td:first-child{{width:38%}}summary{{cursor:pointer;color:#3a5fa8;margin:.4rem 0}}fieldset{{border:1px solid #ccd3de;border-radius:12px}}button{{font:inherit;padding:.6rem 1.2rem;border:0;border-radius:12px;background:#3a5fa8;color:#fff}}textarea{{width:100%}}</style>
<h1>Character voices: proposal</h1><p>Nothing here is in the app. All six say the same text, at the same loudness:</p><blockquote lang=fr>{DEMO}</blockquote>
<p>These voices are designed from a description; they are not copies of real people. A native French listener should judge the accent: speech recognition only proves that the words are right.</p>
{''.join(cards)}<section><h2>How alike are they?</h2><p class=m>1.00 = the same voice. Above about 0.5 two voices may be confused.</p><table>{table}</table></section>
<section><button onclick="t.value=[...document.querySelectorAll('input[type=radio]:checked')].map(r=>'voice '+r.name+' = '+r.value+(document.querySelector('[name='+r.name+'-note]').value?' ('+document.querySelector('[name='+r.name+'-note]').value+')':'')).join('\\n')">Show my decisions</button><p><textarea id=t rows=7 placeholder="Copy this text into the chat"></textarea></section></html>"""
    (ROOT / "docs" / "character-voices.html").write_text(page, encoding="utf-8")
    print("page", len(page) // 1024, "KB; clips", sum(f.stat().st_size for f in demo.glob("*.ogg")) // 1024, "KB")


if __name__ == "__main__":
    main()
