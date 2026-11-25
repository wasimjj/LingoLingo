# Asset pipeline (ComfyUI)

## 1. Environment (verified 2026-11-25)

- ComfyUI 0.46.0 at `http://127.0.0.1:8188`, started by `start-comfyui.bat`.
- GPU: RTX 3080 Laptop, 8 GB VRAM. RAM: 64 GB.
- Models:
  - diffusion: `flux3-image-klein-int8-convrot.safetensors`
  - text encoders: `qwen3vl_4b_int8_convrot.safetensors`, `qwen3.5_9b_flux3_prompt_upsampler_int8_convrot.safetensors`
  - VAE: `flux2-vae.safetensors`
- Missing:
  - LoRAs. Character-consistency LoRAs will be trained later.
  - Upscalers.
  - A verified background-removal model. The `background_removal` model folder exists but is empty.
- Data lives in `.tools/comfy-data/` (`--base-directory`, moved in M1 and verified by a real render). It is git-ignored. Project workflows and manifests in `tools/comfy/` are tracked.
- Measured: one 768×768 render of FLUX 3 Klein (distilled int8, 15 steps) takes about 17 s.
- Only local workflows are used. The `api_*` ComfyUI templates call paid cloud nodes and are not used.

## 2. Folder layout

```
tools/comfy/
  workflows/                # API-format JSON exported from ComfyUI, with placeholders
    txt2img_klein.json      # done (M1)
    ref_edit_klein.json     # reference-conditioned variation (character consistency)
    expression_sheet.json
    bg_remove.json
  manifests/                # YAML batch jobs: what to generate
    directions.yaml         # step 1: 2–3 art directions
    mascot_kami.yaml
    personas.yaml
    vocab_fr_stage01.yaml
    scenes_scenarios.yaml
  style/                    # locked style prompts, palette, negative prompts per direction
  run_batch.py              # done (M1): POSTs /prompt, polls /history, downloads outputs, writes sidecars
  optimize_assets.py        # trims, removes background, resizes, encodes WebP, writes variants
assets-src/                 # raw PNG outputs + sidecar JSON (prompt, seed, workflow hash). Git-ignored or LFS.
  <manifest>/<item_id>/<seed>.png
app/src/main/res/drawable-*/      # core UI art only (mascot poses, badges) as WebP
content-packs/<lang>/stageNN/img/ # per-pack illustrations (downloaded with packs)
```

Every output has a sidecar recording the workflow file hash, prompt, seed, model names and date, so any asset can be regenerated exactly. The `asset` DB table (DATABASE_DESIGN.md) stores the same data.

## 3. Process

1. **Art direction (gate).** Generate 3 directions × (mascot, 1 tutor, 1 scene, 3 vocab cards, 2 badges):
   - **A. Paper-craft:** layered cut paper, soft shadows, warm palette.
   - **B. Soft clay 3D:** rounded forms, matte material, pastel and saturated accents.
   - **C. Ink & watercolour storybook:** confident line, textured washes.

   The owner picks one before anything else is generated, then the palette and style prompt are locked in `style/`.
   **Note:** the M1 probe render (a chameleon) came out green. The directions will use a non-green signature palette (for example teal, coral or violet, with colour shifts per language), so the mascot is not confused with other brands.
2. **Character bible.** For Kami and each persona, generate a front/¾/side turnaround from a fixed seed. Pick the canonical image and write a text spec (proportions, colours as hex, outfit).
3. **Consistency.** Make expressions and poses with the reference-edit workflow (Klein's reference image conditioning; supported mode to be confirmed in the first spike). If drift stays too high, train a small character LoRA (about 20 curated images) with a separate training tool.
4. **Rig parts.** For animated characters, generate a neutral pose with a closed mouth, then separate the layers: head, body, arms, eyes, brows, and a **mouth viseme set (12)**. Parts are cleaned by hand or with a semi-automatic step. This is the slowest step and is budgeted as manual work.
5. **Bulk illustrations.** Vocabulary cards and scenario backgrounds are produced in batches from the manifests, but only after the direction is approved. Each batch is reviewed in a contact sheet (`run_batch.py --contact-sheet`), rejects are regenerated with a new seed, and nothing ships without review.
6. **Optimize.** Trim, convert to WebP (quality 85, or lossless for flat art), and export the Android density buckets (mdpi through xxxhdpi) for UI art. Pack illustrations go out at 512 and 1024 px. Size budget: ≤ 60 KB per vocabulary card.

## 4. Animation choice

| Option | Verdict |
|---|---|
| **Layered cut-out rig in Compose** | **Chosen.** No dependency, small WebP parts, transforms and viseme swaps in code, and it respects reduce-motion. |
| Sprite sheets | Used only for short effects (confetti, sparkles). Too heavy for full character animation. |
| Rive | Good runtime and state machines, but needs the Rive editor and an animator. A future adapter. |
| Spine / Live2D | Commercial licences and editor-bound. Not chosen. |

Rig format: `rig.json` (parts, pivots, z-order, bones) + `clips.json` (keyframed transforms per state: idle, talk, listen, happy, sad, think, celebrate, explain, point, question, surprise, walk) + viseme map.

## 5. Guardrails

- No prompts referencing other brands, mascots or artists' names.
- Do not mass-generate before direction approval (the brief and this doc both require it).
- Licence check of each model's terms for commercial use before shipping (recorded in `asset.license`).
- Keep the source (`assets-src`) separate from production (`res/`, packs).

## 6. M2 · WP7: three art directions (awaiting the owner's choice)

Contact sheets (small previews committed for review; full-size originals with sidecars are in git-ignored `assets-src/`):
- [Direction A: 3D cartoon learning world](art-directions/direction_a.jpg)
- [Direction B: expressive 2D animation, painted environments](art-directions/direction_b.jpg)
- [Direction C: colourful adventure game, maps and collectibles](art-directions/direction_c.jpg)

Each set has:
- the mascot "Kami" (2 seeds);
- an expression sheet (happy, thinking, surprised, encouraging);
- a pose sheet (pointing, celebrating, listening);
- a Paris café environment;
- a lesson-screen concept.

| Criterion | A · 3D cartoon | B · 2D animated | C · adventure game |
|---|---|---|---|
| Visual quality | High: polished feature-film look | High: warm, storybook, premium | Medium: lively but cluttered |
| Consistency across sheets | Medium: body colours drift to plain teal | Medium-high: shape and scarf stay consistent | Low: extra characters, colours change |
| Mascot recognisability | High | High: violet and teal with a scarf; not a green-bird look | Medium: drifted to mostly green |
| Animation potential | Low for our Compose cut-out rig (3D renders don't split into layers); needs Rive, Spine or pre-rendered frames | **High**: flat shapes split cleanly into layers (head, eyes, mouth visemes, arms, tail) | Medium: sprite frames |
| Asset reuse | Medium | High: painted backgrounds fit all 30 scenarios | High for maps |
| Production feasibility (8 GB GPU, solo review) | Medium | **High** | Medium |

**Recommendation: B**, borrowing C's isometric layout for a future level-map screen, drawn in B's style.

Lesson-screen concepts only show mood. Diffusion models produce gibberish "UI text", so the real screens are built in Compose.

### Technical record

- **Workflow:** `tools/comfy/workflows/txt2img_klein.json`, built from ComfyUI's `image_flux3_klein_distilled_t2i` template with the prompt upsampler removed for reproducibility.
- **Nodes:** core ComfyUI nodes only, no custom nodes: UNETLoader → CLIPLoader (type `flux3`) → CLIPTextEncode ×2 → EmptyFlux2LatentImage → KSampler → VAEDecode → SaveImage.
- **Model files:**
  - `diffusion_models/flux3-image-klein-int8-convrot.safetensors`
  - `text_encoders/qwen3vl_4b_int8_convrot.safetensors`
  - `vae/flux2-vae.safetensors`
  - **LoRAs:** none yet. A character LoRA (about 20 curated images of the chosen mascot) is the next consistency step.
- **Settings:** sampler `er_sde`, scheduler `simple`, 15 steps, cfg 1.0. Sizes: 768² (mascot), 1024×576 (sheets, environments), 704×1216 (screen concepts). Seeds 101 and 202.
- **Speed:** about 10 s per 768² image on an RTX 3080 Laptop (8 GB). 21 images took about 4 minutes.
- **Style presets:** `tools/comfy/style/direction_{a,b,c}.yaml` (prefix, suffix and negative prompt merged into every item).
- **Batches:** `server\.venv\Scripts\python tools\comfyun_batch.py tools\comfy\manifests\direction_b.yaml`. Each image gets a JSON sidecar (prompt, seed, workflow hash, models, ComfyUI version, time). Existing outputs are skipped, so batches resume.
- **Export:** `.tools\comfy_env\.venv\Scripts\python tools\comfy\optimize_assets.py <src.png> <name> --dp 120 --trim` writes `res/drawable-{mdpi…xxxhdpi}/<name>.webp` (quality 85, lossless with transparency). It never upscales. `--sheet <dir> <out.jpg>` builds review contact sheets.
- **Not done until a direction is chosen** (as the brief requires):
  - background removal and layer separation for the rig;
  - the character LoRA;
  - the full asset library (achievements, vocabulary cards, 30 scenario backgrounds).
