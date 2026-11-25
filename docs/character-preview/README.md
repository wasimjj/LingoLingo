# M3 · WP5 character preview (for approval)

`m3_preview.jpg` is a contact sheet of the first Style B renders: the full cast line-up in 4 seeds, two portraits per
character, and Kami in 2 seeds. These images are a **direction preview only**. The full expression and pose library is not
generated until this direction is approved.

- **Generated locally and for free:**
  - ComfyUI with FLUX 3 Klein (int8), on this machine, with no paid services.
  - Manifest: [tools/comfy/manifests/m3_character_preview.yaml](../../tools/comfy/manifests/m3_character_preview.yaml).
  - Style preset: `tools/comfy/style/direction_b.yaml`.
  - Each image's prompt and seed are stored next to it in `assets-src/` (git-ignored).
- **Reproduce:** `server/.venv/Scripts/python tools/comfy/run_batch.py tools/comfy/manifests/m3_character_preview.yaml`.

| Character | Look (generic: no profession or personality yet) |
|---|---|
| Tina | Twenties; warm brown skin; curly black hair in a high puff; round glasses; mustard sweater |
| James | Thirties; light skin; ginger hair; trimmed beard; light blue shirt |
| Lucas | Child (about 9); olive skin; messy dark hair; green hoodie |
| Sarah | Forties; fair skin; blonde bob; coral cardigan |
| David | Fifties; deep brown skin; short grey hair; teal polo |
| Kami | Mascot: violet and teal chameleon, big eyes, curled tail, apricot scarf |

**Observations from review:**

- Identity holds across seeds: the same hair, skin, clothing and glasses recur.
- Line-up seeds 33 and 44 have the cleanest proportions.
- James's portraits drift from a collared shirt to a tee. The full library will pin his outfit with a reference image.
- Final assets will have transparent backgrounds. The watercolour wash shown here is the render background, not part of the
  characters.
