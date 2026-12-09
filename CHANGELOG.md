# Changelog

## [Unreleased] — physical visibility and lighting engine rewrite

- Replaced fragment-by-fragment tests against hard-coded building AABBs with a geometry-rendered player-view depth map and line-of-sight comparison.
- Replaced fabricated building-shadow hulls and ellipses with a sun-space depth map and 3×3 percentage-closer filtering.
- Separated player visibility from sunlight illumination: facing direction and eye-ray occlusion control visibility; Lambert diffuse lighting and sun-ray occlusion control illumination.
- Unified opaque occluder dimensions for the main building, test buildings, and trees across the visibility and sunlight depth passes.
- Removed the old post-process blur that softened the entire rendered frame and contributed to visual smearing.
- Replaced more than two thousand per-frame ground-tile draw calls with a small number of large ground meshes to reduce movement stutter.
- Kept the existing isometric camera, movement, turn controls, character, and demonstration buildings.
- Added this changelog because the baseline revision did not contain one.
- Android CI build completed successfully for the rewrite commit; runtime shader behavior, visual quality and frame time still require testing on the target Android device.
