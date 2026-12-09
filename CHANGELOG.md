# Changelog

## 2026-12-09 — Distance-based blur control

- Refined the blur falloff: the area close to the character stays sharp, while blur ramps up smoothly over distance.
- Increased the maximum blur radius from 3 to 12 screen pixels and adjusted the multi-direction sampling to make the distant scene visibly softer.
- The 0–100% slider now scales both blur radius and blend amount; 0% disables blur and 100% gives the strongest distant blur.
- Runtime testing on a physical Android device is still required.

- Added a post-processing blur whose radius and blend amount increase with the per-fragment distance mask from the player.
- Added a 0–100% blur strength slider to the existing bottom settings panel; default is 65%.
- Routed the slider value through GameView to the renderer and post-process shader.
- Kept the stable baseline commit unchanged; this work is isolated on feature/distance-blur-v2.
- Build/runtime verification is pending.

- Triggered a fresh Android CI build for the refined distance-blur implementation.
