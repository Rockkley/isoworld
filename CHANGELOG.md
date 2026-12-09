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

## 2026-12-09 — Animated visibility fog

- Replaced the black visibility mask with a cool gray fog blend, preserving scene geometry instead of multiplying hidden colors toward black.
- Added slow, layered world-space cloud motion so fog subtly drifts and changes density over time while following the player's moving visibility boundary.
- Kept the fog boundary soft through the existing visibility and occlusion falloffs; explicitly keep the player fully clear of fog.
- Preserved the distance-based blur control and its existing 0–100% behavior.
- Physical-device visual and performance testing is still required.

## 2026-12-08 — Softer fog boundary and visible shadows

- Widened the visibility transition and distance fade to remove the hard-looking edge around the fogged area.
- Softened shadow silhouettes and kept object-cast shadows perceptible inside the gray fog by blending them toward the fog color rather than allowing the fog to erase them.
- Preserved animated fog motion and the distance-blur slider.
- Android device visual/performance testing is still required.

## 2026-12-09 — Smoke-shaped visibility boundary

- Replaced the uniformly softened visibility contour with animated, multi-scale procedural smoke noise and domain warping.
- Added irregular billowing wisps to the forward-cone and distance boundaries, plus subtle breakup around occlusion edges; fog remains filled behind the edge rather than becoming transparent holes.
- Applied the same drifting boundary field to shadow visibility so silhouettes remain coherent inside the fog.
- Preserved the gray fog interior, object shadows, and distance-blur slider. Shader cost and visual quality require Android-device testing.
