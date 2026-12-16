# VEXORA AI Character — Shared Live2D + Spine Plan

This folder defines one character identity and one shared expression/parameter contract for two possible runtimes.

## Source of truth
Use the user-provided character blueprint as the visual reference. Replace all temporary LABEL marks with VEXORA branding. Preserve the silver-white hair, violet eyes, halo, black-purple bows, and black/white techwear with restrained violet accents.

## Shared expression states
- neutral
- happy
- sad
- surprised
- angry
- teasing
- thinking
- caring
- sleepy

## Shared motion states
- idle breathing
- hair sway
- halo float
- blink
- head turn
- talking
- happy
- thinking
- caring

## Export targets
**Live2D:** layered PSD/CLIP source -> Cubism Editor rig -> model3/moc3/physics/expressions/motions.

**Spine:** layered PSD/PNG source -> Spine skeleton and mesh rig -> skeleton JSON/binary, atlas, texture pages.

Both exports must implement the same parameter and expression names from `vexora_character_rig.json`. They are two runtime exports of the same artwork, not two different character designs.

## Personality engine
`VexoraPersonalityEngine.kt` provides the stable English persona prompt, welcome greeting, and deterministic expression cue mapping. The online AI provider remains a separate integration; no API key or provider endpoint is embedded here.

## Important asset status
The supplied blueprint and generated character profile are visual references, not layered source art. A true Live2D/Spine model still requires separately prepared transparent layers and manual mesh/rig work. This commit does not pretend that binary model exports or launcher rendering are complete.
