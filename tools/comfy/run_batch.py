"""Runs a ComfyUI batch from a manifest and stores every output with a reproducibility sidecar.

    server/.venv/Scripts/python tools/comfy/run_batch.py tools/comfy/manifests/<name>.yaml [--only id1,id2]

Manifest format (YAML):
    workflow: txt2img_klein.json          # file in tools/comfy/workflows
    style: style/direction_a.yaml         # optional: prefix/suffix/negative merged into every prompt
    defaults: {width: 1024, height: 1024, steps: 15, seeds: [1, 2]}
    items:
      - id: kami_front
        prompt: "..."
        seeds: [11, 12, 13]               # optional override; one image per seed

Outputs: assets-src/<manifest name>/<item id>/<seed>.png + <seed>.json (prompt, seed, workflow sha256,
models, ComfyUI version, timestamp). Existing outputs are skipped, so a batch can be resumed.
Only local workflows are used; nothing here calls a paid API.
"""
from __future__ import annotations

import argparse
import copy
import hashlib
import json
import sys
import time
import urllib.parse
import urllib.request
import uuid
from datetime import datetime, timezone
from pathlib import Path

import yaml

REPO = Path(__file__).resolve().parents[2]
COMFY = "http://127.0.0.1:8188"
HERE = Path(__file__).resolve().parent


def _http(path: str, payload: dict | None = None, timeout: float = 30):
    data = json.dumps(payload).encode() if payload is not None else None
    req = urllib.request.Request(COMFY + path, data=data, headers={"Content-Type": "application/json"} if data else {})
    with urllib.request.urlopen(req, timeout=timeout) as r:
        return r.read()


def fill(workflow: dict, values: dict) -> dict:
    """Replaces "$NAME" string placeholders with values (keeping numbers numeric)."""
    wf = copy.deepcopy({k: v for k, v in workflow.items() if not k.startswith("_")})

    def sub(x):
        if isinstance(x, str) and x.startswith("$") and x[1:] in values:
            return values[x[1:]]
        if isinstance(x, dict):
            return {k: sub(v) for k, v in x.items()}
        if isinstance(x, list):
            return [sub(v) for v in x]
        return x

    return sub(wf)


def run_one(workflow: dict, values: dict, timeout_s: int = 900) -> bytes:
    client_id = str(uuid.uuid4())
    resp = json.loads(_http("/prompt", {"prompt": fill(workflow, values), "client_id": client_id}))
    prompt_id = resp["prompt_id"]
    deadline = time.time() + timeout_s
    while time.time() < deadline:
        hist = json.loads(_http(f"/history/{prompt_id}"))
        if prompt_id in hist:
            entry = hist[prompt_id]
            status = entry.get("status", {})
            if status.get("status_str") == "error":
                raise RuntimeError(f"ComfyUI error: {json.dumps(status.get('messages', []))[:500]}")
            for out in entry.get("outputs", {}).values():
                for img in out.get("images", []):
                    q = urllib.parse.urlencode({"filename": img["filename"], "subfolder": img.get("subfolder", ""), "type": img["type"]})
                    return _http(f"/view?{q}", timeout=60)
            if status.get("completed"):
                raise RuntimeError("Finished without an image output")
        time.sleep(1.0)
    raise TimeoutError(f"No result after {timeout_s}s")


def main(argv=None) -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("manifest", type=Path)
    ap.add_argument("--only", default="", help="comma-separated item ids")
    ap.add_argument("--out", type=Path, default=REPO / "assets-src")
    args = ap.parse_args(argv)

    m = yaml.safe_load(args.manifest.read_text(encoding="utf-8"))
    wf_path = HERE / "workflows" / m["workflow"]
    wf_bytes = wf_path.read_bytes()
    workflow = json.loads(wf_bytes)
    style = yaml.safe_load((HERE / m["style"]).read_text(encoding="utf-8")) if m.get("style") else {}
    defaults = {"width": 1024, "height": 1024, "steps": 15, "seeds": [1], **(m.get("defaults") or {})}
    stats = json.loads(_http("/system_stats"))
    only = {s for s in args.only.split(",") if s}

    out_root = args.out / args.manifest.stem
    done = 0
    for item in m["items"]:
        if only and item["id"] not in only:
            continue
        prompt = " ".join(p for p in (style.get("prefix", ""), item["prompt"], style.get("suffix", "")) if p).strip()
        negative = item.get("negative", style.get("negative", ""))
        for seed in item.get("seeds", defaults["seeds"]):
            target = out_root / item["id"] / f"{seed}.png"
            if target.exists():
                continue
            target.parent.mkdir(parents=True, exist_ok=True)
            values = {"PROMPT": prompt, "NEGATIVE": negative, "SEED": int(seed),
                      "WIDTH": int(item.get("width", defaults["width"])), "HEIGHT": int(item.get("height", defaults["height"])),
                      "STEPS": int(item.get("steps", defaults["steps"])), "PREFIX": f"multilingo/{args.manifest.stem}/{item['id']}"}
            t0 = time.time()
            png = run_one(workflow, values)
            target.write_bytes(png)
            sidecar = {**values, "item": item["id"], "workflow": wf_path.name,
                       "workflow_sha256": hashlib.sha256(wf_bytes).hexdigest(), "models": workflow.get("_meta", {}).get("models"),
                       "comfyui_version": stats["system"].get("comfyui_version"), "seconds": round(time.time() - t0, 1),
                       "created_at": datetime.now(timezone.utc).isoformat()}
            target.with_suffix(".json").write_text(json.dumps(sidecar, indent=2, ensure_ascii=False), encoding="utf-8")
            done += 1
            print(f"{item['id']} seed {seed}: {sidecar['seconds']}s -> {target.relative_to(REPO)}")
    print(f"{done} new image(s)")
    return 0


if __name__ == "__main__":
    sys.exit(main())
