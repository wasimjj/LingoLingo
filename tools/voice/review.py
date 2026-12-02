"""Pages for people to listen: docs/character-voices-app.html (the owner: what the app plays) and docs/voice-review-fr.html (a native French listener).
Also the package to send to that listener, qa-evidence/voice-review-fr.zip: the page, every recording as a file, and a transcript to fill in.
The listener does not see what machines doubt (voice-review-fr-machine-doubts.csv stays with the owner): it would steer the judgement.

    .tools/comfy_env/.venv/Scripts/python tools/voice/review.py
"""
import base64
import csv
import html
import io
import json
import re
import unicodedata
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "app" / "src" / "main" / "assets" / "voices"
V = json.loads((Path(__file__).parent / "voices.json").read_text(encoding="utf-8"))["voices"]
FR = json.loads((ASSETS / "fr.json").read_text(encoding="utf-8"))
REC = {(v["character"], v["text"]): v for v in json.loads((Path(__file__).parent / "recordings-fr.json").read_text(encoding="utf-8"))["lines"]}
NARR = {t: c for c, ts in FR["narrators"].items() for t in ts}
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
    def rows_of(pairs, extra=False):
        return "".join(f"<tr><td lang=fr>{html.escape(t)}</td><td>{c.title()}</td><td>{audio(c, t)}</td>" + (f"<td class=m>{why}</td>" if extra else "") + "</tr>" for c, t, why in pairs)
    recs = [v for v in REC.values() if v["text"] in FR["clips"][v["character"]]]
    pick = lambda kind, n: [(v["character"], v["text"], "") for c in ("sarah", "james", "tina", "david") for v in [x for x in recs if x["kind"] == kind and x["character"] == c][3::max(1, sum(x["kind"] == kind and x["character"] == c for x in recs) // n)][:n]]
    weak = sorted((v for v in recs if (v["sounds"] or 0) >= .34 and v["kind"] != "tile"), key=lambda v: -v["sounds"])
    tiles = sorted((v for v in recs if (v["sounds"] or 0) >= .5 and v["kind"] == "tile"), key=lambda v: -v["sounds"])
    why = lambda v: f"{v['sounds']:.0%} of sounds doubted; phoneme check heard /{html.escape(v['heard_ipa'] or '')}/, speech recognition “{html.escape(v['heard'] or '')}”"
    missing = [(c, t) for (c, t), v in REC.items() if t not in FR["clips"][c]]
    page("character-voices-app.html", "Character voices as the app plays them", "en", f"""<p>These are the very files inside the app.</p>
<section><h2>The same dialogue, six voices</h2><blockquote lang=fr>{demo}</blockquote><table><tr><th>Character</th><th>Voice</th><th></th><th></th></tr>{rows}</table></section>
<section><h2>Lessons: single words</h2><table>{rows_of(pick("word", 8))}</table></section>
<section><h2>Lessons: complete sentences</h2><table>{rows_of(pick("sentence", 6))}</table></section>
<section><h2>Lessons: sentence tiles</h2><table>{rows_of(pick("tile", 4))}</table></section>
<section><h2>Conversations</h2><table>{rows_of(pick("line", 4))}</table></section>
<section><h2>Weakest words, sentences and lines ({len(weak)})</h2><p class=m>The phoneme check doubts a third or more of the sounds. On one or two sounds it is often wrong itself: please judge by ear.</p><table>{rows_of([(v["character"], v["text"], why(v)) for v in weak], True)}</table></section>
<section><h2>Weakest tiles ({len(tiles)})</h2><table>{rows_of([(v["character"], v["text"], why(v)) for v in tiles], True)}</table></section>
<section><h2>No recording good enough ({len(missing)}): the phone says these</h2><p>{", ".join(f"{html.escape(t)} ({c.title()})" for c, t in missing)}</p></section>
<section><h2>Status</h2><table><tr><th>Technically integrated</th><td>Yes</td></tr><tr><th>Speech-recognition and phoneme tested</th><td>Yes: machines' ears, no judgement of accent</td></tr><tr><th>Native French listener reviewed</th><td><b>No, outstanding</b></td></tr><tr><th>Finally approved</th><td><b>No</b>, waits for that review</td></tr></table></section>""")

    crit = [("p", "Prononciation"), ("a", "Accent"), ("r", "Rythme"), ("n", "Naturel")]
    secs = []
    # Part A: the weakest by machine, mixed with ordinary ones, so nothing tells them apart. A voice can be judged by it alone.
    ordinary = {(c, t) for k, n in (("line", 6), ("sentence", 6), ("word", 8), ("tile", 3)) for c, t, _ in pick(k, n)}
    first = {(c, demo) for c in V} | ordinary | {(x["character"], x["text"]) for x in weak + tiles}
    kind = lambda c, t: (REC.get((c, t)) or {"kind": "demo"})["kind"]
    for part, c in [(p, c) for p in "AB" for c in V]:
        texts = [demo] + sorted((t for t in FR["clips"][c] if t != demo), key=lambda t: ("line", "sentence", "word", "tile").index(kind(c, t)))
        texts = [t for t in texts if ((c, t) in first) == (part == "A")]
        if not texts:
            continue
        sel = lambda i: "".join(f"<td><select data-k='{FR['clips'][c][texts[i]]}-{k}' title='{lab}'><option></option><option>1</option><option>2</option><option>3</option><option>4</option><option>5</option></select></td>" for k, lab in crit)
        body = "".join(f"<tr><td lang=fr>{html.escape(t)}</td><td>{audio(c, t)}</td>{sel(i)}<td><input type=text data-k='{FR['clips'][c][t]}-c'></td></tr>" for i, t in enumerate(texts))
        secs.append(f"<section><h2>Partie {part} : {c.title()} ({len(texts)})</h2><table><tr><th>Phrase</th><th></th>{''.join(f'<th>{lab[:5]}.</th>' for _, lab in crit)}<th>Remarque</th></tr>{body}</table></section>")
    names = json.dumps({f: f"{c}: {t}" for c, x in FR["clips"].items() for t, f in x.items()}, ensure_ascii=False)
    page("voice-review-fr.html", "Écoute des voix par une personne francophone", "fr", f"""<section><p>Ces voix sont produites par une intelligence artificielle pour une application qui enseigne le français. Merci de les écouter comme si c'étaient des personnes.</p>
<p>Notez de 1 (inacceptable) à 5 (comme une personne de langue maternelle) : la <b>prononciation</b> (sons, liaisons, nasales, u/ou), l'<b>accent</b>, le <b>rythme</b> et l'intonation, le <b>naturel</b>. Une remarque suffit si quelque chose ne va pas : mot mal dit, chuchoté, coupé.</p>
<p><b>Partie A</b> ({len(first)} enregistrements, environ 25 minutes) est la plus importante. La partie B (tout le reste) est facultative.</p>
<p>Vos réponses restent dans ce navigateur. À la fin, copiez le texte et envoyez-le. <i>(English: rate each line 1–5 for pronunciation, accent, rhythm, naturalness; then press the button and send the text.)</i></p>
<p><input type=text id=who placeholder="Votre région d'origine en francophonie (facultatif)"></p></section>{''.join(secs)}
<section><button onclick="out()">Afficher mes réponses</button><textarea id=t rows=10></textarea></section>
<script>const N={names};const f=[...document.querySelectorAll('[data-k]')];f.forEach(e=>{{e.value=localStorage.getItem('vr-'+e.dataset.k)||'';e.onchange=()=>localStorage.setItem('vr-'+e.dataset.k,e.value)}});
function out(){{const r={{}};f.forEach(e=>{{if(e.value){{const i=e.dataset.k.lastIndexOf('-');(r[e.dataset.k.slice(0,i)]??={{}})[e.dataset.k.slice(i+1)]=e.value}}}});t.value='voice review fr '+(who.value||'')+'\\n'+Object.entries(r).map(([k,v])=>N[k]+' | '+Object.entries(v).map(x=>x.join('=')).join(' ')).join('\\n')}}</script>""")

    package(first, demo, kind)


README = """ÉCOUTE DES VOIX FRANÇAISES / FRENCH VOICE REVIEW

FR
Ces voix sont produites par une intelligence artificielle, pour une application qui enseigne le français à des débutants.
1. Ouvrez voice-review-fr.html dans un navigateur (tout est dedans, rien n'est envoyé).
2. Écoutez d'abord la partie A ({a} enregistrements, environ 25 minutes). La partie B est facultative.
3. Notez de 1 (inacceptable) à 5 (comme une personne de langue maternelle) : prononciation, accent, rythme et intonation, naturel.
4. À la fin : « Afficher mes réponses », copiez le texte et renvoyez-le.
Vous préférez un tableau ? Remplissez transcripts.csv ; chaque ligne nomme son fichier dans audio/.
Écoutez surtout : on/an/in, u/ou, le r final, les liaisons, la dernière syllabe accentuée, les mots coupés ou chuchotés.

EN
AI-made voices for an app that teaches French to beginners. Open voice-review-fr.html, rate part A ({a} recordings, about 25 minutes)
from 1 to 5 for pronunciation, accent, rhythm and naturalness, press the button and send the text back. Part B is optional.
Or fill in transcripts.csv. No machine results are included, so that they cannot influence you.

STATUS: not reviewed by a native listener. Only a completed review changes that.
"""


def package(first, demo, kind):
    pack = json.loads((ROOT / "content-packs" / "build" / "fr-en-s01.json").read_text(encoding="utf-8"))
    tr = {x["text"]: x.get("tr") for x in pack["sentences"].values()} | {x["text"]: "; ".join(x["gloss"]) for x in pack["vocab"].values()}
    tr |= {t["say"]: t.get("tr") for sc in pack["scenarios"].values() for t in sc["turns"]}
    ipa = {x["text"]: x.get("ipa") for x in pack["vocab"].values()}
    out, doubts, files = io.StringIO(), io.StringIO(), []
    w, d = csv.writer(out), csv.writer(doubts)
    w.writerow(["part", "file", "character", "voice_id", "kind", "french", "english", "ipa_in_course", "pronunciation_1_5", "accent_1_5", "rhythm_1_5", "naturalness_1_5", "comment"])
    d.writerow(["file", "character", "french", "sounds_doubted", "phonemes_heard", "words_heard"])
    n = 0
    for part in "AB":
        for c, v in V.items():
            for t in sorted((t for t in FR["clips"][c] if ((c, t) in first) == (part == "A")), key=lambda t: (t != demo, ("line", "sentence", "word", "tile", "demo").index(kind(c, t)))):
                n += 1
                slug = re.sub(r"[^a-z0-9]+", "-", unicodedata.normalize("NFKD", t.lower()).encode("ascii", "ignore").decode()).strip("-")[:40]
                name = f"audio/{part}/{c}/{n:03d}-{slug}.ogg"
                files.append((name, ASSETS / "fr" / f"{FR['clips'][c][t]}.ogg"))
                w.writerow([part, name, c, v["id"], kind(c, t), t, tr.get(t) or "", ipa.get(t) or "", "", "", "", "", ""])
                r = REC.get((c, t))
                if r:
                    d.writerow([name, c, t, r["sounds"], r["heard_ipa"], r["heard"]])
    zp = ROOT / "qa-evidence" / "voice-review-fr.zip"
    with zipfile.ZipFile(zp, "w", zipfile.ZIP_DEFLATED) as z:
        z.writestr("README.txt", "\ufeff" + README.format(a=len(first)))
        z.writestr("transcripts.csv", "\ufeff" + out.getvalue())
        z.write(ROOT / "docs" / "voice-review-fr.html", "voice-review-fr.html")
        for name, p in files:
            z.write(p, name)
    (ROOT / "qa-evidence" / "voice-review-fr-machine-doubts.csv").write_text("\ufeff" + doubts.getvalue(), encoding="utf-8", newline="")
    assert len(files) == sum(len(x) for x in FR["clips"].values())
    print(zp.name, zp.stat().st_size // 1024, "KB,", len(files), "recordings, part A", len(first))


if __name__ == "__main__":
    main()
