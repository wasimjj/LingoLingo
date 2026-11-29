"""Plays the currently open MultiLingo lesson on the EMULATOR by reading the UI (uiautomator) and
answering from the compiled pack. QA tool only.

    python tools/qa/autoplay.py content-packs/build/fr-en-s01.json [max_steps]

Isolation rule: run only after `scripts/qa-emulator.ps1 -Reset` and, if a sign-in is needed, with an
account from `-NewAccount`. Never point it at a person's device or account.
Listening/speaking exercises are skipped with the app's own skip buttons (the emulator has no audio input).
"""
import json
import os
import re
import subprocess
import sys
import time
import unicodedata

os.environ["MSYS_NO_PATHCONV"] = "1"
sys.stdout.reconfigure(encoding="utf-8")
XML = os.path.join(os.environ.get("TEMP", "."), "multilingo-ui.xml")


def adb(*a):
    return subprocess.run(["adb", *a], capture_output=True)


def dump():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    data = adb("exec-out", "cat", "/sdcard/ui.xml").stdout.decode("utf-8", "replace")
    nodes = []
    for n in re.findall(r"<node [^>]*>", data):
        t = re.search(r' text="([^"]*)"', n).group(1)
        d = re.search(r'content-desc="([^"]*)"', n).group(1)
        b = tuple(map(int, re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n).groups()))
        unesc = lambda s: s.replace("&amp;", "&").replace("&quot;", '"').replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">")
        nodes.append({"text": unesc(t), "desc": unesc(d), "b": b, "edit": "EditText" in n})
    return nodes


def tap(node):
    x1, y1, x2, y2 = node["b"]
    adb("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
    time.sleep(0.35)


def find(nodes, text, exact=True):
    # Case-insensitive: M2 buttons were upper case ("CONTINUE"); the M3 design system uses sentence case.
    t = text.casefold()
    for n in nodes:
        nt = n["text"].casefold()
        if (nt == t if exact else t in nt) or n["desc"].casefold() == t:
            return n
    return None


def norm(s):
    return re.sub(r"\s+", " ", re.sub(r"[^\w' ]+", " ", s.lower().replace("’", "'"))).strip()


def main(check_devices=True):
    devices = adb("devices").stdout.decode() if check_devices else "emulator-\tdevice"
    if not any(line.startswith("emulator-") and line.endswith("device") for line in devices.splitlines()):
        sys.exit("Refusing: no emulator connected (QA automation runs only on the emulator).")
    pack = json.load(open(sys.argv[1], encoding="utf-8"))
    max_steps = int(sys.argv[2]) if len(sys.argv) > 2 else 60
    vocab = pack["vocab"].values()
    sents = pack["sentences"].values()
    gl = {norm(v["text"]): [norm(g) for g in v["gloss"]] for v in vocab}  # target -> glosses
    main_gloss = {norm(v["text"]): norm(v["gloss"][0]) for v in vocab if v["gloss"]}  # what match pairs show
    tr = {norm(s["text"]): s for s in sents}
    by_native = {}
    for s in sents:
        for t in [s["tr"]] + s.get("tr_alt", []):
            by_native[norm(t)] = s
    for step in range(max_steps):
        nodes = dump()
        texts = [n["text"] for n in nodes if n["text"]]
        joined = " | ".join(texts)
        if any(k in joined for k in ("complete!", "test passed", "Not quite yet")) or re.search(r"Part \d+ of \d+ complete", joined):
            print("RESULT:", joined[:300])
            return
        if (c := find(nodes, "CONTINUE")):
            tap(c)
            continue
        if (sk := find(nodes, "Can't listen now") or find(nodes, "Can't speak now")):
            print("skip:", sk["text"])
            tap(sk)
            continue
        instr = next((t for t in texts if t.startswith(("Which one is", "What does", "How do you", "Tap the matching", "Translate this",
                                                       "Write the translation", "Fill in the blank"))), None)
        print(step, instr, "|", joined[:160])
        if instr is None:
            time.sleep(1)
            continue
        if instr.startswith("Which one is"):
            want = norm(re.search(r"“(.+)”", instr).group(1))
            opt = next(n for n in nodes if norm(n["text"]) in gl and want in gl[norm(n["text"])])
            tap(opt)
        elif instr.startswith(("What does", "How do you")):
            i = texts.index(instr)
            prompt = texts[i + 1]
            if instr.startswith("What does"):
                good = gl.get(norm(prompt), [])
                opt = next(n for n in nodes[::-1] if norm(n["text"]) in good)
            else:
                opt = next(n for n in nodes[::-1] if norm(n["text"]) in gl and norm(prompt) in gl[norm(n["text"])])
            tap(opt)
        elif instr.startswith("Tap the matching"):
            pending = [n for n in nodes if norm(n["text"]) in main_gloss]
            for n in pending:
                tap(n)
                fresh = dump()
                g = main_gloss[norm(n["text"])]
                tgt = next((m for m in fresh if norm(m["text"]) == g and m["b"] != n["b"]), None)
                if tgt:
                    tap(tgt)
            continue
        elif instr.startswith("Translate this"):
            i = texts.index(instr)
            prompt = texts[i + 1]
            s = tr.get(norm(prompt))
            answer = s["tr"] if s else by_native[norm(prompt)]["text"]
            for tok in answer.split():
                tok = tok.strip(".,!?¿¡;:\"“”«»()…")
                if not tok:
                    continue
                cur = dump()
                tile = next((m for m in cur if m["text"] == tok and m["b"][1] > find(cur, prompt)["b"][3]), None)
                if tile:
                    tap(tile)
        elif instr.startswith("Write the translation"):
            i = texts.index(instr)
            prompt = texts[i + 1]
            s = tr.get(norm(prompt))
            answer = s["tr"] if s else (pack["vocab"].get(next((k for k, v in pack["vocab"].items() if norm(v["text"]) == norm(prompt)), ""), {}).get("gloss") or ["?"])[0]
            field = next(n for n in nodes if n["edit"])
            tap(field)
            answer = unicodedata.normalize("NFKD", answer.replace("’", "'")).encode("ascii", "ignore").decode()  # adb types ASCII only
            adb("shell", "input", "text", answer.replace(" ", "%s").replace("'", "\\'"))
            adb("shell", "input", "keyevent", "111")
        elif instr.startswith("Fill in the blank"):
            i = texts.index(instr)
            prompt = texts[i + 1]
            pat = re.compile("^" + re.escape(norm(prompt)).replace("_+", ".+").replace(r"\_\_\_\_", "(.+)").replace("____", "(.+)") + "$")
            options = [n for n in nodes[i:] if n["text"] and n["text"] not in (prompt, "CHECK")]
            for o in options:
                cand = norm(re.sub(r"_{2,}", o["text"], prompt))
                if cand in tr:
                    tap(o)
                    break
        chk = find(dump(), "CHECK")
        if chk:
            tap(chk)
    print("stopped after", max_steps, "steps")


if __name__ == "__main__":
    main()
