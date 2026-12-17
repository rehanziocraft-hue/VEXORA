# VEXORA AI Character — Rive Integration Contract

## Status

- Android runtime dependency: added as `app.rive:rive-android:11.17.2`.
- Runtime license: MIT (retain the upstream license notice in redistributed source/binaries).
- Character artwork: not yet supplied as separated/layered parts.
- Rive rig, state machine, and exported `.riv` file: not yet created.
- UI playback integration and device verification: pending.
- This work stays on `feature/vexora-online-personality-integration`; do not merge into `main` until CI and device checks pass.

## Character requirements

Use the approved original VEXORA character design: angel/techwear theme, very long silver-white hair with only subtle pale-lavender tips, black-purple ordinary bows above both ears, and no butterfly motifs or cross symbols. Keep the companion in the launcher side panel beside the chat.

## Required art source

The rig needs editable, separated artwork (for example layered PSD/CLIP or individually exported transparent PNG parts). A flattened reference image is not enough to create a proper deformable rig. Preserve the original design proportions and keep hair, face, eyes, mouth, bows, torso, arms, sleeves, and long hair sections separable where deformation is needed.

## Rive file contract

Expected asset path after authoring:

`ZalithLauncher/src/main/assets/vexora/character/vexora_character.riv`

Recommended artboard: `VexoraCompanion`

Recommended state machine: `VexoraPersonality`

Required animation/state names:
- `idle`
- `blink`
- `talk`
- `happy`
- `sad`
- `surprised`
- `angry`
- `teasing`
- `thinking`
- `caring`
- `sleepy`

Recommended state machine inputs:
- `mood` (number or enum mapping owned by the app)
- `is_talking` (boolean)
- `is_thinking` (boolean)

The app should map the existing personality engine output to these states. Do not add local/offline AI; VEXORA AI remains online-only and English-text-only. TTS remains English text spoken with a Japanese-style voice where the device/provider supports it.

## Android integration requirements

- Load the bundled `.riv` asset locally; do not download character art at runtime.
- Keep the character view lifecycle-bound to the launcher screen.
- Stop/pause rendering when the screen is not visible.
- Keep the companion panel lightweight for low-memory devices (including Android API 27 / 4 GB RAM).
- Provide a static fallback if the asset is missing or fails to load.
- Do not claim the character is animated until a real exported `.riv` file is bundled and tested.

## Verification checklist

- [ ] Gradle resolves the Rive Android dependency.
- [ ] Debug build passes for arm64-v8a.
- [ ] A real `.riv` file loads from app assets.
- [ ] All required animation states are present and can be selected.
- [ ] Talk state follows TTS playback start/stop.
- [ ] Rendering pauses when launcher screen is hidden.
- [ ] Vivo Y93 / Android 8.1 smoke test passes without excessive memory or frame-time cost.
- [ ] GitHub Actions is green before merge.
