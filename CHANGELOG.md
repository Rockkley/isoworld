# Changelog

## 2026-12-09

### Rendering and environment
- Replaced the oversized blocky house set with six buildings using varied footprints, heights, rotations, roof silhouettes and facade details.
- Added gable, flat/parapet, raised-hip-inspired and mono-pitch roof profiles.
- Added window frames, glazing, mullions, sills, entrance frames, doors and porch details.
- Added two detailed street lamps with warm emissive bulbs and local point/spot lighting.
- Added distance attenuation and a downward-biased beam for lamp illumination.
- Kept building surfaces opaque; lighting and view-cone shading no longer fade house geometry.
- Rotated building shadow footprints with their matching building transforms.

### Collision and performance
- Centralized building dimensions and orientation in shared building specifications used by rendering, collision and shadows.
- Replaced hard-coded axis-aligned building checks with oriented rectangle collision tests.
- Added swept, sub-stepped movement and axis-separated resolution to prevent tunnelling and allow wall sliding.
- Added collision against tree trunks and lamp posts.
- Replaced thousands of grass cube draw calls with a single ground surface and reduced paving to one draw per tile.
- Spread visibility-memory line-of-sight checks over 16 rows per frame to reduce CPU spikes.
- Added inverse-transpose normal transforms for more consistent directional and point-light shading.

### Verification
- Final Android debug APK build completed successfully, including the lighting-normal, rotated-shadow, batched visibility-memory and prop-collision refinements.
- GitHub Actions run: https://github.com/Rockkley/isoworld/actions/runs/48452003905


## 2026-12-10

### Camera and character animation
- Zoomed the orthographic follow camera by reducing the projection half-height and bringing the camera closer while preserving its viewing angle.
- Changed the walking phase to advance from actual distance travelled, preventing the gait from drifting when frame times fluctuate or collision resolution reduces movement.
- Reworked character-part transforms so arm and leg offsets are expressed in the character's local coordinate system and rotate together with the body.
- Added alternating leg and opposite arm swing with a smoother body bob.

### Street environment
- Added a wide paved pedestrian promenade connected to the central square, with a raised curb.
- Added two benches, two raised flower planters, two public bins and two freestanding wayfinding signs.
- Added decorative shopfront fascia to the storefront building.
- Added approximate collision footprints for the street furniture so the player cannot walk through it.
