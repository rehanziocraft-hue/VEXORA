VEXORA Live2D asset drop location

Place the exported Live2D Cubism model bundle in this folder.

Required entry point:
  model3.json

The model3.json FileReferences should point to its .moc3 file and optional
physics3.json / motion3.json files using paths relative to this folder.

Example:
  assets/vexora/live2d/model3.json
  assets/vexora/live2d/Vexora.moc3
  assets/vexora/live2d/Vexora.physics3.json
  assets/vexora/live2d/Vexora.4096/texture_00.png
  assets/vexora/live2d/motions/idle.motion3.json

This folder only prepares and validates the model asset location.
A compatible, properly licensed Live2D Cubism SDK runtime and renderer
must still be added before the model can animate inside the Android app.
Do not copy SDK binaries into this repository unless their license permits it.
