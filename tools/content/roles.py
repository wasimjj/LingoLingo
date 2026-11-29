"""Review page for the proposed character roles. It writes one HTML file and changes nothing the app uses.

    .tools/comfy_env/.venv/Scripts/python tools/content/roles.py      # docs/character-roles-review.html

Roles are applied only on the owner's explicit decision, by editing app/src/main/assets/character-roles.json.
"""
import base64
import html
import io
import json
from pathlib import Path

import yaml
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
CAST = {"tina": "Tina", "sarah": "Sarah", "james": "James", "david": "David", "lucas": "Lucas"}
# The "happy" column of the app's own character sheet: centre x, centre y per character, and half the width (pixels).
FACES = {"tina": (148, 600), "sarah": (148, 662), "james": (148, 723), "david": (148, 785), "lucas": (148, 847)}
HALF = 25
SHEET = ROOT / "docs" / "design-preview" / "characters.jpg"
GROUPS = {"greetings": "Meeting people", "cafe": "Café", "restaurant": "Restaurant", "shopping": "Shops", "transport": "Getting around", "hotel": "Hotel",
          "everyday": "Everyday", "work": "Work", "problems": "When something goes wrong"}


def portraits() -> dict[str, str]:
    im = Image.open(SHEET).convert("RGB")
    out = {}
    for k, (x, y) in FACES.items():
        f = io.BytesIO()
        im.crop((x - HALF, y - HALF, x + HALF, y + HALF)).resize((112, 112), Image.LANCZOS).save(f, "JPEG", quality=88)
        out[k] = "data:image/jpeg;base64," + base64.b64encode(f.getvalue()).decode()
    return out


def load():
    pack = json.loads((ROOT / "content-packs" / "build" / "fr-en-s01.json").read_text(encoding="utf-8"))
    sc = pack["scenarios"]
    sc = sc if isinstance(sc, dict) else {s["id"]: s for s in sc}
    prop = yaml.safe_load((ROOT / "docs" / "character-roles-proposal.yaml").read_text(encoding="utf-8"))
    level = {i: lv["ordinal"] for lv in pack["levels"] for i in lv["scenarios"]}
    return sc, prop, level


def check(sc, prop):
    """Every scenario character has exactly one proposal, with a known cast member of the voice the scenario uses."""
    voice = {"tina": "f", "sarah": "f", "james": "m", "david": "m", "lucas": "m"}
    want = {(s["id"], c["id"]): c for s in sc.values() for c in s["characters"]}
    got = [(r["scenario"], r["who"]) for r in prop["roles"]]
    assert sorted(want) == sorted(got), set(want) ^ set(got)
    for r in prop["roles"]:
        assert voice[r["cast"]] == want[(r["scenario"], r["who"])]["voice"], r
    live = json.loads((ROOT / "app/src/main/assets/character-roles.json").read_text(encoding="utf-8"))["roles"]
    approved = {(s, w): c for s, m in live.items() for w, c in m.items()}
    assert approved == {(r["scenario"], r["who"]): r["cast"] for r in prop["roles"] if r.get("approved")}, "the app and the proposal disagree on what is approved"


def page() -> str:
    sc, prop, level = load()
    check(sc, prop)
    pic = portraits()
    e = html.escape
    face = lambda c: f'<img src="{pic[c]}" alt="" width=56 height=56>'
    count = {c: sum(r["cast"] == c for r in prop["roles"]) for c in CAST}
    cast = "".join(f'<li>{face(c)}<span><b>{n}</b><br>{count[c]} role{"s" if count[c] != 1 else ""}</span></li>' for c, n in CAST.items())
    by: dict[str, list] = {}
    for r in prop["roles"]:
        by.setdefault(sc[r["scenario"]]["category"], []).append(r)
    body = ""
    for g in [*[k for k in GROUPS if k in by], *[k for k in by if k not in GROUPS]]:
        body += f"<h2>{e(GROUPS.get(g, g.title()))}</h2>"
        for r in by[g]:
            s = sc[r["scenario"]]
            name = next(c["name"] for c in s["characters"] if c["id"] == r["who"])
            ref = f'{r["scenario"]}/{r["who"]}'
            if r.get("approved"):
                pick = '<p class=ok>Approved</p>'
            else:
                opts = "".join(f'<option value="{c}"{" selected" if c == r["cast"] else ""}>{n}</option>' for c, n in CAST.items())
                pick = (f'<label>Played by <select data-ref="{ref}" data-start="{r["cast"]}">{opts}<option value="none">Nobody (no portrait)</option></select></label>'
                        f'<label class=c><input type=checkbox data-ok="{ref}"> Approve</label>')
            body += (f'<div class=o><span class=f data-f="{ref}">{face(r["cast"])}</span><div><p class=t>{e(name)}</p>'
                     f'<p class=m>{e(s["title"])} · level {level[r["scenario"]]}</p><p>{CAST[r["cast"]]}: {e(r["why"])}</p><div class=p>{pick}</div></div></div>')
    later = "".join(f'<li><b>{e(x["role"])}</b> (idea: {CAST[x["cast"]]}). {e(x["note"])}</li>' for x in prop["later"])
    return f"""<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>Character roles review</title><style>
:root{{color-scheme:light dark;--bg:#edf0f5;--fg:#1e2936;--mut:#536072;--card:#f5f7fa;--line:#d3dae4;--acc:#3a5fab;--on:#fff;--ok:#2a7062}}
@media(prefers-color-scheme:dark){{:root{{--bg:#181e27;--fg:#e5eaf1;--mut:#a4b0c0;--card:#212934;--line:#333e4c;--acc:#8fafea;--on:#0f1f3b;--ok:#7bc5b3}}}}
body{{background:var(--bg);color:var(--fg);font:16px/1.5 system-ui,sans-serif;max-width:800px;margin:0 auto;padding:16px 16px 260px}}
h2{{margin:32px 0 8px}}p{{margin:0}}.m{{color:var(--mut);font-size:14px}}.t{{font-weight:600;font-size:17px}}.ok{{color:var(--ok);font-weight:600}}
img{{border-radius:28px;display:block}}.o{{display:flex;gap:16px;background:var(--card);border:1px solid var(--line);border-radius:14px;padding:12px;margin:8px 0}}
.p{{display:flex;flex-wrap:wrap;gap:4px 20px;align-items:center;margin-top:8px}}select,button{{font:inherit;padding:8px 10px;min-height:44px}}.c{{padding:10px 0}}
#cast{{list-style:none;padding:0;display:flex;flex-wrap:wrap;gap:12px 24px}}#cast li{{display:flex;gap:10px;align-items:center}}
#bar{{position:fixed;inset:auto 0 0;background:var(--card);border-top:2px solid var(--line);padding:12px 16px}}#bar div{{max-width:800px;margin:auto}}
textarea{{width:100%;height:80px;box-sizing:border-box;font:13px monospace;background:var(--bg);color:var(--fg)}}
button{{background:var(--acc);color:var(--on);border:0;border-radius:10px;cursor:pointer}}
</style></head><body><h1>Who plays whom?</h1>
<p>A proposal for {len(prop["roles"])} conversation roles. Only David as Marc is approved and in the app; until you decide, everyone else has no portrait.
Change the character if you like, tick Approve, then copy your decisions and send them to Claude. Nothing is applied by this page.</p>
<ul id=cast>{cast}</ul>
<ul><li>A character's identity never changes. The scenario keeps its own name: David stays David, and plays Marc, Jean or Julien.</li>
<li>The same person in two conversations keeps one face (Paul, the waiter). People who work together have different faces.</li>
<li>The voice of the conversation was matched. Lucas is a child, and no conversation has a child, so Lucas has no role.</li></ul>
{body}<h2>Roles with no conversation yet</h2><ul>{later}</ul>
<div id=bar><div><button id=all>Approve all</button> <button id=copy>Copy decisions</button> <span id=n role=status></span><textarea id=out readonly aria-label="Decisions"></textarea></div></div>
<script>
const pic={json.dumps(pic)},sel=[...document.querySelectorAll('select')],box=r=>document.querySelector('[data-ok="'+r+'"]');
function show(){{const a=sel.filter(s=>box(s.dataset.ref).checked);out.value=a.map(s=>'role '+s.dataset.ref+' = '+s.value).join('\\n');n.textContent=a.length+' of '+sel.length+' decided'}}
sel.forEach(s=>s.onchange=()=>{{document.querySelector('[data-f="'+s.dataset.ref+'"]').innerHTML=s.value=='none'?'':'<img src="'+pic[s.value]+'" alt="" width=56 height=56>';show()}});
document.querySelectorAll('[data-ok]').forEach(b=>b.onchange=show);
all.onclick=()=>{{document.querySelectorAll('[data-ok]').forEach(b=>b.checked=true);show()}};
copy.onclick=()=>{{out.select();navigator.clipboard?navigator.clipboard.writeText(out.value):document.execCommand('copy');n.textContent='Copied'}};show()
</script></body></html>
"""


if __name__ == "__main__":
    (ROOT / "docs" / "character-roles-review.html").write_text(page(), encoding="utf-8", newline="\n")
    print("docs/character-roles-review.html written")
