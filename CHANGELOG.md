# Changelog

## 2026-12-09 — Near-black blind-zone fog at night

- Replaced the previous 48% minimum fog brightness with a direct transition from the existing daytime fog colors to a near-black blue-black at full night.
- Kept the same `nightFactor` source and smooth five-minute day/night interpolation; no extra draw calls, texture samples, or per-frame calculations were added.
- Android CI build and physical-device visual verification are required.

## 2026-12-09 — Drive blind-zone fog from the actual night factor

- Removed the indirect daylight reconstruction from the sun-direction vector.
- Added a dedicated shader uniform carrying the exact `nightFactor` calculated by the five-minute day/night cycle.
- The blind-zone fog now interpolates directly between full daytime brightness and the configured night dimming; no extra draw calls, texture samples, or per-frame calculations were added.
- Android CI build and physical-device visual verification are required.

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

## 2026-12-09 — Feathered obstacle-occlusion edges and performance rollback

- Corrected the target: softened the dark occlusion silhouettes cast by buildings and other blockers, not the outer edge of the visibility cone.
- Removed the expensive procedural smoke-noise shader calculations that increased fragment cost and caused additional frame drops.
- Increased spacing between the three existing occlusion rays to widen their coverage transition, then applied a continuous smoothstep to the occlusion coverage for softer darkening boundaries.
- Applied the same feathered occlusion transition to shadow rendering; preserved the regular visibility cone, gray fog, and distance-blur slider.
- Android device performance and visual quality still require on-device testing.

## 2026-12-09 — Distance-based white fog gradient

- Changed the hidden-area fog from a uniform cool gray to a distance-based gradient: gray near the player, gradually becoming near-white farther away.
- Kept the existing visibility/occlusion masks, subtle animated fog movement, obstacle-edge feathering, and distance-blur slider unchanged.
- Used a simple smoothstep color interpolation in the existing fragment shader; no extra texture samples, ray tests, or procedural noise were added.
- Android device visual and performance testing is still required.

## 2026-12-09 — Near-player white fog and complete blind-zone masking

- Reversed the hidden-area gradient: fog is near-white close to the player and transitions to cool gray farther away.
- Removed animated density modulation from fog opacity so hidden geometry cannot leak through as faint outlines; animation remains limited to subtle fog color variation.
- Removed shadow rendering wherever the shadow is outside the live visibility area, preventing cast shadows and shadow silhouettes from showing in the blind zone.
- Preserved the distance-blur slider, visibility masks, obstacle occlusion, and lightweight shader approach.
- Android device visual and performance testing is still required.

## 2026-12-09 — Darker fog and expanded city streets

- Darkened both ends of the distance fog gradient while preserving the brighter near-player to darker distant transition.
- Expanded the environment with eight additional low-rise city blocks, two crossing asphalt avenues, sidewalks, dashed lane markings, street lamps, trees and benches.
- Added collision and line-of-sight blocking for the new buildings so they behave as solid city geometry rather than decorative props.
- Kept the existing visibility cone, blind-zone shadow suppression, softened occlusion boundaries and blur-strength control.
- Android build and physical-device performance/visual testing are required; the expanded scene adds draw calls.

## 2026-12-09 — Distance-synchronized screen-edge fog

- Added a soft fog gradient along the outer screen edges, strongest near the corners and fading smoothly toward the center.
- The edge fog activates progressively with world distance, using the same distance thresholds and fog color gradient as the existing visibility fog so both transitions stay synchronized.
- Kept nearby geometry and the player clear; the effect adds only a few fragment-shader calculations and no extra draw calls or texture samples.
- Android build and physical-device visual/performance testing are required.


## 2026-12-09 — Renderer performance optimization

- Reduced world-ground draw calls from 2,401 to 625 using larger ground tiles; visibility and obstacle occlusion remain evaluated per fragment.
- Removed the redundant second draw layer from each plaza tile, reducing another 169 draw calls.
- Reduced distance-blur post-processing from nine texture samples per pixel to five and lowered its maximum radius to reduce GPU bandwidth and shader work.
- Reduced obstacle-occlusion ray checks from three offset rays to one central ray per fragment; occlusion edges may be less feathered.
- Throttled explored-memory scans and texture uploads while the player is stationary or has moved/turned only slightly.
- Android device performance and visual regression testing are still required.

## 2026-12-09 — Uniform brightening filter and brightness control

- Replaced the distance-dependent gray-to-white fog color gradient with a uniform white overlay inside the existing visibility/fog mask; the mask keeps its soft spatial boundary and distance-based activation.
- Added an independent 0–100% brightness slider (default 35%) for the brightening filter; the distance-blur slider remains unchanged.
- Routed brightness to the fragment shader through one uniform, adding no draw calls or texture samples.
- Android build and physical-device visual/performance testing are required.

## 2026-12-09 — Distance-based darkening that fades near the player

- Replaced the white brightening overlay with a dark blue-gray overlay inside the existing visibility/fog mask.
- Darkening is strongest on distant, hidden and screen-edge areas, then fades smoothly as the player approaches and those areas become visible.
- Renamed the control to “ЗАТЕМНЕНИЕ” and set its default intensity to 65%; the slider remains independent of distance blur.
- Kept the existing shader mask, soft transitions, draw-call count and texture-sample count unchanged.
- Android build and physical-device visual/performance testing are required.

## 2026-12-09 — Restore gradient fog build as current version

- Restored the rendering and settings source files to the gradient-fog implementation from build #119 (commit `a3ee9b9`).
- Removed the later uniform brightening and darkening filter changes from the active game source; retained the distance-based blur and renderer performance optimizations.
- Kept this rollback as a new forward commit on `feature/distance-blur-v2`; the protected `main` branch was not changed.
- Android CI build and physical-device visual/performance testing are required.

## 2026-12-09 — Five-minute day/night cycle, traffic and fixed visual settings

- Removed the sun-angle and blur-strength controls; distant blur is fixed at 100%.
- Added a repeating five-minute day/night cycle that moves the sun and changes daylight intensity and shadow direction/length.
- Increased building-shadow opacity and added moving cars on both crossing avenues.
- Street-lamp heads brighten at night and return to their daytime appearance during daylight.
- Android CI build and physical-device visual, performance and gameplay testing are required.

## 2026-12-09 — Day/night lighting for the blind zone

- Linked the existing distance-based blind-zone fog brightness to the same daylight value used by scene lighting.
- Kept the near-to-far fog color gradient and animated cloud variation; the entire fog transitions smoothly from full daytime brightness to a darker blue-gray tone at night.
- Reused the existing sun-direction uniform, adding no draw calls, texture samples, or new per-frame data transfers.
- Android CI build and physical-device visual/performance testing are required.
