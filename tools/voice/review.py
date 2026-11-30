"""Pages for people to listen: docs/character-voices-app.html (the owner: what the app plays) and docs/voice-review-fr.html (a native French listener).

    .tools/comfy_env/.venv/Scripts/python tools/voice/review.py
"""
import base64
import html
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "app" / "src" / "main" / "assets" / "voices"
V = json.loads((Path(__file__).parent / "voices.json").read_text(encoding="utf-8"))["voices"]
FR = json.loads((ASSETS / "fr.json").read_text(encoding="utf-8"))
LOG = json.loads((ROOT / "qa-evidence" / "voices" / "takes-fr" / "log.json").read_text(encoding="utf-8"))
CSS = """body{font:16px/1.5 system-ui;max-width:960px;margin:2rem auto;padding:0 1rem;background:#edf0f5;color:#1d2733}section{background:#f6f8fb;border-radius:20px;padding:1rem 1.4rem;margin:1rem 0}
audio{height:34px;width:260px}table{width:100%;border-collapse:collapse}td,th{padding:.3rem .4rem;border-bottom:1px solid #dde3ec;text-align:left;vertical-align:middle}.m{color:#556;font-size:.85rem}
button{font:inherit;padding:.6rem 1.2rem;border:0;border-radius:12px;background:#3a5fa8;color:#fff}input[type=text],textarea{font:inherit;width:100%}select{font:inherit}"""


def audio(c, text):
    data = (ASSETS / "fr" / f"{FR['clips'][c][text]}.ogg").read_bytes()
    return f'<audio controls preload="none" src="data:audio/ogg;base64,{base64.b64encode(data).decode()}"></audio>'


def page(name, title, lang, body):
    (ROOT / "docs" / name).write_text(f'<!doctype html><html lang={lang}><meta charset=utf-8><meta name=viewport content="width=device-width"><title>{title}</title><style>{CSS}</style><h1>{title}</h1>{body}</html>', encoding="utf-8", newline="\n")
    print(name, (ROOT / "docs" / name).stat().st_size // 1024, "KB")


def main():
    demo = FR["demo"]
    rows = "".join(f"<tr><td>{c.title()}</td><td><code>{v['id']}</code></td><td>{html.escape(v['age'])}: {html.escape(v['personality'])}</td><td>{audio(c, demo)}</td></tr>" for c, v in V.items())
    # David: three lines that he says in the app
    david = "".join(f"<tr><td>{html.escape(t)}</td><td>{audio('david', t)}</td></tr>" for t in [x for x in FR["clips"]["david"] if x != demo][:5])
    more = "".join(f"<tr><td>{c.title()}</td><td>{html.escape(t)}</td><td>{audio(c, t)}</td></tr>" for c in ("tina", "sarah", "james") for t in [x for x in FR["clips"][c] if x != demo][5:8])
    page("character-voices-app.html", "Character voices as the app plays them", "en", f"""<p>These are the very files inside the app.</p>
<section><h2>The same dialogue, six voices</h2><blockquote lang=fr>{demo}</blockquote><table><tr><th>Character</th><th>Voice</th><th></th><th></th></tr>{rows}</table></section>
<section><h2>David is option D</h2><p class=m>{html.escape(V['david']['chosen'])}. Reference SHA-256 {V['david']['sha256'][:16]}… is byte for byte the take D of character-voices-david.html.</p><table>{david}</table></section>
<section><h2>More lines</h2><table>{more}</table></section>
<section><h2>Status</h2><table><tr><th>Technically integrated</th><td>Yes</td></tr><tr><th>Speech-recognition tested</th><td>Yes: words only, not accent</td></tr><tr><th>Native French listener reviewed</th><td><b>No, outstanding</b></td></tr><tr><th>Finally approved</th><td><b>No</b>, waits for that review</td></tr></table></section>""")

    crit = [("p", "Prononciation"), ("a", "Accent"), ("r", "Rythme"), ("n", "Naturel")]
    secs = []
    for c, v in V.items():
        texts = [demo] + [t for t in FR["clips"][c] if t != demo]
        sel = lambda i: "".join(f"<td><select data-k='{FR['clips'][c][texts[i]]}-{k}' title='{lab}'><option></option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td>" for k, lab in crit)
        body = "".join(f"<tr><td lang=fr>{html.escape(t)}</td><td>{audio(c, t)}</td>{sel(i)}<td><input type=text data-k='{FR['clips'][c][t]}-c'></td></tr>" for i, t in enumerate(texts))
        secs.append(f"<section><h2>{c.title()}</h2><table><tr><th>Phrase</th><th></th>{''.join(f'<th>{lab[:5]}.</th>' for _, lab in crit)}<th>Remarque</th></tr>{body}</table></section>")
    names = json.dumps({f: f"{c}: {t}" for c, x in FR["clips"].items() for t, f in x.items()}, ensure_ascii=False)
    page("voice-review-fr.html", "Écoute des voix par une personne francophone", "fr", f"""<section><p>Ces voix sont produites par une intelligence artificielle pour une application qui enseigne le français. Merci de les écouter comme si c'étaient des personnes.</p>
<p>Notez de 1 (inacceptable) à 5 (comme une personne de langue maternelle) : la <b>prononciation</b> (sons, liaisons, nasales, u/ou), l'<b>accent</b>, le <b>rythme</b> et l'intonation, le <b>naturel</b>. Une remarque suffit si quelque chose ne va pas : mot mal dit, chuchoté, coupé.</p>
<p>Vos réponses restent dans ce navigateur. À la fin, copiez le texte et envoyez-le. <i>(English: rate each line 1–5 for pronunciation, accent, rhythm, naturalness; then press the button and send the text.)</i></p>
<p><input type=text id=who placeholder="Votre région d'origine en francophonie (facultatif)"></p></section>{''.join(secs)}
<section><button onclick="out()">Afficher mes réponses</button><textarea id=t rows=10></textarea></section>
<script>const N={names};const f=[...document.querySelectorAll('[data-k]')];f.forEach(e=>{{e.value=localStorage.getItem('vr-'+e.dataset.k)||'';e.onchange=()=>localStorage.setItem('vr-'+e.dataset.k,e.value)}});
function out(){{const r={{}};f.forEach(e=>{{if(e.value){{const i=e.dataset.k.lastIndexOf('-');(r[e.dataset.k.slice(0,i)]??={{}})[e.dataset.k.slice(i+1)]=e.value}}}});t.value='voice review fr '+(who.value||'')+'\\n'+Object.entries(r).map(([k,v])=>N[k]+' | '+Object.entries(v).map(x=>x.join('=')).join(' ')).join('\\n')}}</script>""")


if __name__ == "__main__":
    main()
