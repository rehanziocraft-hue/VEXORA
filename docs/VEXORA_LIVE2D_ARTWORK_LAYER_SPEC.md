# VEXORA Live2D Artwork Layer Specification

This document defines the source-art requirements for the original VEXORA companion. It is an artwork preparation guide, not a Live2D model and not a substitute for Cubism rigging.

## Locked character direction

- Original VEXORA character; do not use Label's original model, artwork, or extracted assets.
- Very long silver-white hair with pale lavender tips and soft gray shadows.
- Violet eyes; tilted elliptical dark-purple halo.
- Large ordinary black-purple bows on the left and right sides, each with long hanging ribbon tails. No butterflies or butterfly motifs.
- No cross symbols anywhere.
- Oversized black/deep-purple techwear jacket with pale lavender/gray lining, straps, hood, dark inner outfit, lower panel, and black boots with violet accents.
- Calm, reserved expression.

## Required PSD layer groups

Keep each moving part on its own transparent layer. Preserve the original canvas size and alignment; do not crop individual parts.

1. `00_reference` — locked original reference, hidden in export.
2. `01_back_hair` — rear hair mass and rear strands.
3. `02_body` — neck, torso, arms, hands, and lower-body silhouette.
4. `03_outfit` — jacket base, inner outfit, straps, lining, and separate sleeves.
5. `04_neck_and_face_base` — neck, ears, face base, nose, and face shading.
6. `05_face_parts` — left/right eye whites, irises, pupils, highlights, upper/lower lids, brows, and mouth parts separately.
7. `06_front_hair` — bangs and front locks; separate locks that need to sway.
8. `07_ribbons` — left bow, right bow, and each long tail separately.
9. `08_halo` — halo and glow on separate layers.
10. `09_fx` — optional subtle glow accents, kept separate from the character art.

## Deformation preparation

- Extend hair, neck, shoulders, sleeves, and ribbon artwork behind overlaps so gaps do not appear during movement.
- Keep left and right eye components separate for blinking and gaze.
- Prepare mouth shapes for closed, open, and intermediate speech states.
- Avoid merging highlights, shadows, and line art when they need independent deformation.
- Keep all parts aligned to the same canvas and export with transparency.

## Planned Cubism parameters

- Head angle X/Y/Z
- Body angle X/Y
- Eye open left/right and eye ball X/Y
- Brow angle left/right
- Mouth open and mouth form
- Hair sway and ribbon sway
- Breath
- Optional calm / curious / happy expression toggles

## Runtime handoff

After the PSD is prepared and rigged in Live2D Cubism, place the exported model bundle under:

`ZalithLauncher/src/main/assets/vexora/live2d/`

The bundle should include the model JSON, Cubism motion/physics files as exported, textures, and the required model data. The Android Cubism runtime integration must use an SDK version and distribution permitted by its license.

## Current implementation status

The app currently has lightweight Compose idle movement and a model-asset preflight check. It does not yet parse or render Cubism model data. Do not label the current artwork panel as a working Live2D model until a real Cubism model is loaded and rendered.
