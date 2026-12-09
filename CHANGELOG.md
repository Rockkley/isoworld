# Changelog

## 2026-12-09 — Distance-based blur control

- Added a post-processing blur whose radius and blend amount increase with the per-fragment distance mask from the player.
- Added a 0–100% blur strength slider to the existing bottom settings panel; default is 65%.
- Routed the slider value through GameView to the renderer and post-process shader.
- Kept the stable baseline commit unchanged; this work is isolated on feature/distance-blur-v2.
- Build/runtime verification is pending.
