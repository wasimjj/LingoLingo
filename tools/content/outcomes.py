"""Owner review of learning outcomes, one outcome at a time.

    server/.venv/Scripts/python tools/content/outcomes.py page               # write docs/outcome-review.html
    server/.venv/Scripts/python tools/content/outcomes.py approve REF...     # draft -> reviewed
    server/.venv/Scripts/python tools/content/outcomes.py publish REF...     # reviewed -> published
    server/.venv/Scripts/python tools/content/outcomes.py withdraw REF...    # back to draft

REF is <language>:<level or unit id>#<outcome id>@<hash>, as the review page prints it, e.g. en:fr.l01#g1@1a2b3c4d5e6f.
The hash is of the wording the owner saw: the current text, or the suggested text (which then replaces the current one).
A wording that has changed since is refused. Run these only on the owner's explicit decision; nothing else approves.
All references are checked before any file is written, so a bad one changes nothing.
"""
from __future__ import annotations

import html
import json
import re
import sys
from pathlib import Path

import yaml

sys.path.insert(0, str(Path(__file__).resolve().parent))
import compile as cc  # noqa: E402

REF = re.compile(r"^([A-Za-z-]+):([a-z0-9._-]+)#([a-z0-9]+)@([0-9a-f]{12})$")
ORDER = ("id", "review", "approved", "text", "suggest", "why")


def line_for(goal: dict) -> str:
    """The single YAML line an outcome is stored on."""
    bare = ("id", "review")
    return "    - {" + ", ".join(f"{k}: {goal[k] if k in bare else json.dumps(goal[k], ensure_ascii=False)}"
                                 for k in ORDER if goal.get(k)) + "}"


def find(lines: list[str], item: str, gid: str) -> int | None:
    inside = False
    for i, line in enumerate(lines):
        if line and not line[0].isspace() and not line.startswith("#"):
            inside = line.startswith(item + ":")
        elif inside and line.startswith(f"    - {{id: {gid},"):
            return i
    return None


def change(action: str, goal: dict, digest: str) -> dict:
    g = dict(goal)
    if action == "approve":
        if g.get("review", "draft_ai") in cc.APPROVED:
            raise ValueError("is already approved")
        if digest == cc.text_hash(g.get("suggest", "")) and g.get("suggest"):
            g["text"] = g["suggest"]
        elif digest != cc.text_hash(g["text"]):
            raise ValueError("wording differs from the one reviewed")
        g.pop("suggest", None)
        g.pop("why", None)
        g["review"], g["approved"] = "reviewed", cc.text_hash(g["text"])
        return g
    if digest != cc.text_hash(g["text"]):
        raise ValueError("wording differs from the one reviewed")
    if action == "publish":
        if g.get("review") != "reviewed":
            raise ValueError("must be reviewed before it is published")
        g["review"] = "published"
    else:
        g["review"] = "draft_human"
        g.pop("approved", None)
    return g


def apply(content: Path, action: str, refs: list[str]) -> list[str]:
    files: dict[Path, list[str]] = {}
    done = []
    for ref in refs:
        m = REF.match(ref)
        if not m:
            raise ValueError(f"{ref}: not a reference")
        lang, item, gid, digest = m.groups()
        for f in sorted((content / item.split(".")[0] / "i18n" / lang).glob("*.yaml")):
            lines = files[f] if f in files else f.read_bytes().decode("utf-8").split("\n")
            at = find(lines, item, gid)
            if at is None:
                continue
            goal = yaml.safe_load(lines[at].strip()[2:])
            try:
                new = change(action, goal, digest)
            except ValueError as e:
                raise ValueError(f"{ref}: {e}") from None
            lines[at] = line_for(new) + ("\r" if lines[at].endswith("\r") else "")
            files[f] = lines
            done.append(f"{item}#{gid}: {new['review']}: {new['text']}")
            break
        else:
            raise ValueError(f"{ref}: no such outcome")
    for f, lines in files.items():
        f.write_bytes("\n".join(lines).encode("utf-8"))
    return done


# --- review page -------------------------------------------------------------------------------------

def page(courses: list[cc.Course]) -> str:
    e = html.escape
    body, pending, total = [], 0, 0
    for c in courses:
        # Only the languages a course ships in: trial overlays (Urdu, Arabic, Persian…) wait for native reviewers, not the owner.
        for lang in sorted(set(c.overlays) & set(c.meta["explain_langs"])):
            ov = c.overlays[lang]

            def cards(iid: str) -> str:
                nonlocal pending, total
                out = []
                for g in cc.normalise_goals(ov.get(iid, {}).get("goals"), iid, cc.Report()):
                    total += 1
                    ref = f"{lang}:{iid}#{g['id']}@"
                    state = cc.STATE_NAMES[g["review"]]
                    h = f'<div class=o><p class=t>{e(g["text"])}</p><p class=m><code>{iid}#{g["id"]}</code> · {state}</p>'
                    if g.get("suggest"):
                        h += f'<p class=s><b>Suggested:</b> {e(g["suggest"])}<br><small>{e(g.get("why", ""))}</small></p>'
                    if g["review"] not in cc.APPROVED:
                        pending += 1
                        opts = [(f"approve {ref}{cc.text_hash(g['text'])}", "Approve current" if g.get("suggest") else "Approve")]
                        if g.get("suggest"):
                            opts.append((f"approve {ref}{cc.text_hash(g['suggest'])}", "Approve suggested"))
                        opts += [(f"change {ref}{cc.text_hash(g['text'])}", "Needs changes"), ("", "Decide later")]
                        h += f'<fieldset data-ref="{iid}#{g["id"]}"><legend class=v>Decision for {iid}#{g["id"]}</legend>' + "".join(
                            f'<label><input type=radio name="{lang}:{iid}#{g["id"]}" value="{v}"{"" if v else " checked"}> {t}</label>'
                            for v, t in opts) + (f'<input class=n placeholder="New wording or note" '
                                                 f'aria-label="Note for {iid}#{g["id"]}"></fieldset>')
                    out.append(h + "</div>")
                return "".join(out) or "<p class=m>No outcomes written.</p>"

            for _, pack in c.build_packs(lang):
                if not any(ov.get(i["id"], {}).get("goals") for lv in pack["levels"] for i in [lv] + lv["units"]):
                    continue  # demo courses have no outcomes to review
                names = {sid: s.get("title") or sid for sid, s in pack["scenarios"].items()}
                scen = lambda ids: e(", ".join(names[s] for s in ids)) or "none"  # noqa: E731
                for lv in pack["levels"]:
                    cov = lv["coverage"]
                    us = lv["units"]
                    body.append(
                        f'<section data-l="{lv["ordinal"]}"><h2>Level {lv["ordinal"]}: {e(lv["title"])}</h2><p class=m>'
                        f'{"Covers parts of " + " and ".join(cov) if cov else "CEFR coverage unavailable"} · '
                        f'{sum(len(u["new_vocab"]) for u in us)} new words · {sum(len(u["new_sentences"]) for u in us)} new sentences'
                        f'<br>Conversations: {scen(lv["scenarios"])}</p><h3>Level goals</h3>{cards(lv["id"])}')
                    for n, u in enumerate(us, 1):
                        body.append(f'<div class=u><h3>Unit {n}: {e(u["title"])}</h3><p class=m>{len(u["new_vocab"])} new words · '
                                    f'{len(u["new_sentences"])} new sentences<br>Conversations using these words: '
                                    f'{scen(u["situations"])}</p>{cards(u["id"])}</div>')
                    body.append("</section>")
    unavailable = ", ".join(f"{c.id} level {lv['ordinal']}" for c in courses for lv in c.levels if not c.level_coverage(lv))
    return (PAGE.replace("@@BODY@@", "".join(body)).replace("@@PENDING@@", str(pending)).replace("@@TOTAL@@", str(total))
            .replace("@@UNAVAILABLE@@", e(unavailable) or "none"))


PAGE = """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Outcome review</title><style>
:root{color-scheme:light dark;--bg:#f7f7f4;--fg:#1d2321;--mut:#5b6562;--card:#fff;--line:#d5dad7;--acc:#0b6b58;--sug:#fff3d6}
@media(prefers-color-scheme:dark){:root{--bg:#141816;--fg:#e9eeeb;--mut:#a3aeaa;--card:#1d2321;--line:#38423e;--acc:#5fd0b3;--sug:#3a3018}}
body{background:var(--bg);color:var(--fg);font:16px/1.5 system-ui,sans-serif;max-width:800px;margin:0 auto;padding:16px 16px 240px}
h2{margin:40px 0 4px;border-top:2px solid var(--line);padding-top:24px}h3{margin:24px 0 4px}
.m{color:var(--mut);font-size:14px;margin:0 0 8px}.o{background:var(--card);border:1px solid var(--line);border-radius:8px;padding:12px;margin:8px 0}
.o p{margin:0 0 6px}.t{font-size:17px;font-weight:600}.s{background:var(--sug);border-radius:6px;padding:8px}
fieldset{border:0;margin:0;padding:0;display:flex;flex-wrap:wrap;gap:4px 16px}.v{position:absolute;width:1px;height:1px;overflow:hidden;clip-path:inset(50%)}
label{padding:6px 0}.n{flex:1 1 100%;display:none;font:inherit;padding:8px}fieldset:has([value^="change"]:checked) .n{display:block}
#bar{position:fixed;inset:auto 0 0;background:var(--card);border-top:2px solid var(--line);padding:12px 16px}
#bar div{max-width:800px;margin:auto}textarea{width:100%;height:90px;box-sizing:border-box;font:13px monospace}
.g{display:flex;gap:8px;flex-wrap:wrap;margin:4px 0 8px}.g button{padding:4px 12px;font-size:14px}
.g button.r{background:transparent;color:var(--acc);border:1px solid var(--line)}#bar input{width:4em;font:inherit;padding:4px}
button{font:inherit;padding:8px 16px;background:var(--acc);color:var(--bg);border:0;border-radius:6px;cursor:pointer}
</style></head><body><h1>Outcome review</h1>
<p>@@PENDING@@ of @@TOTAL@@ outcomes are drafts. Decide each one separately; anything left on "Decide later" stays a draft.
Group buttons fill in a whole level or unit at once ("Approve" picks the current wording, not a suggestion); you can still change
any single outcome afterwards. Nothing is approved by this page: copy the decisions and send them to Claude. Reload starts again, so copy before closing.</p>
<p class=m>New words and sentences are counted where they first appear in the course. CEFR coverage comes only from the grammar a
level teaches. It is unavailable for: @@UNAVAILABLE@@.</p>
@@BODY@@
<div id=bar><div><p class=g style="align-items:center;margin:0 0 8px">Approve Levels <input id=from type=number min=1 aria-label="From level">
to <input id=to type=number min=1 aria-label="To level"> <button id=range>Approve range</button></p>
<button id=copy>Copy decisions</button> <span id=n role=status>0 decided</span>
<textarea id=out readonly aria-label="Decisions"></textarea></div></div>
<script>
const out=document.getElementById('out'),n=document.getElementById('n');
function render(){const l=[];document.querySelectorAll('fieldset').forEach(f=>{const r=f.querySelector('input:checked');
if(r&&r.value){const t=f.querySelector('.n').value.trim();l.push(r.value+(r.value.startsWith('change')&&t?'  | '+t:''))}});
out.value=l.join('\\n');n.textContent=l.length+' decided'}
document.addEventListener('input',render);
// set every undecided-or-not outcome in a group: approve = first "approve" choice (current wording), reset = Decide later
function setAll(root,how){root.querySelectorAll('fieldset').forEach(f=>{const r=how==='approve'?f.querySelector('input[value^="approve"]'):f.querySelector('input[value=""]');if(r)r.checked=true});render()}
function tools(root,where,label){const k=root.querySelectorAll('fieldset').length;if(!k)return;const d=document.createElement('p');d.className='g';
[['approve','Approve all '+k+' in this '+label],['reset','Reset this '+label]].forEach(([how,t])=>{const b=document.createElement('button');b.type='button';
b.textContent=t;if(how==='reset')b.className='r';b.onclick=()=>setAll(root,how);d.append(b)});where.after(d)}
document.querySelectorAll('section').forEach(s=>tools(s,s.querySelector('h2 + .m'),'level'));
document.querySelectorAll('.u').forEach(u=>tools(u,u.querySelector('.m'),'unit'));
document.getElementById('range').onclick=()=>{const a=+document.getElementById('from').value,b=+document.getElementById('to').value||a;
document.querySelectorAll('section').forEach(s=>{const l=+s.dataset.l;if(a&&l>=a&&l<=b)setAll(s,'approve')})};
document.getElementById('copy').onclick=()=>{out.select();
if(navigator.clipboard)navigator.clipboard.writeText(out.value).catch(()=>document.execCommand('copy'));else document.execCommand('copy');
n.textContent='Copied'};render();
</script></body></html>
"""


def main(argv: list[str]) -> int:
    if argv == ["page"]:
        rep, loaded = cc.Report(), []
        cc.compile_all(cc.REPO / "content", None, rep, loaded=loaded)
        if rep.errors:
            print("\n".join(rep.errors), file=sys.stderr)
            return 1
        out = cc.REPO / "docs" / "outcome-review.html"
        out.write_text(page(loaded), encoding="utf-8", newline="\n")
        print(f"wrote {out}")
        return 0
    if len(argv) < 2 or argv[0] not in ("approve", "publish", "withdraw"):
        print(__doc__, file=sys.stderr)
        return 2
    try:
        print("\n".join(apply(cc.REPO / "content", argv[0], argv[1:])))
    except ValueError as err:
        print(f"error: {err} (nothing was changed)", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
