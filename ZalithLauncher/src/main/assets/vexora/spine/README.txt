VEXORA Spine model export folder

Place the exported Spine runtime bundle here:

  VEXORA.json       Spine skeleton JSON export
  VEXORA.atlas      Texture atlas
  VEXORA.png        Texture page (or the exact page name referenced by atlas)

The skeleton JSON must contain bones and an animations object. The animation
names shared with the VEXORA personality state map are:

  idle, blink, talk, happy, sad, surprised, angry, teasing,
  thinking, caring, sleepy

Recommended setup:
- Use the original VEXORA layered artwork only.
- Keep the same proportions, colors, hair, ribbons, halo and outfit as the
  approved character blueprint.
- Prepare separate deformable meshes for hair locks, ribbon tails, face parts,
  eyes, mouth and body/outfit.
- Export the atlas and skeleton from a Spine Editor version compatible with
  the Android Spine runtime selected by the project.

Important:
- VexoraSpineAssets currently validates bundle files and animation metadata.
- VexoraSpineAnimationMap maps AI moods to animation names.
- These files do NOT render or animate a Spine skeleton by themselves.
- Actual playback requires the matching licensed Spine runtime and Android
  renderer integration. Spine runtime licensing is separate from editor use.
- No binary skeleton or artwork is fabricated in this repository; those must
  come from the layered source artwork and a real rig/export process.
