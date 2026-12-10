# IsoWorld

An Android isometric movement prototype using OpenGL ES 2.0.

## Visual style

The scene uses a fixed-elevation orthographic camera (2.5D/isometric presentation): objects retain depth and occlusion, but there is no perspective convergence. Rotate the view in 45-degree increments to inspect the four sides of the demonstration building.

## Build APK

GitHub Actions builds a debug APK on every push to `main` and can also be started manually from **Actions → Build Android APK → Run workflow**.

After a successful run, download the `IsoWorld-debug-apk` artifact from the run page.

## Controls

- Hold **ВПЕРЁД** to move in the character's facing direction.
- Tap **НАЗАД** to toggle the character's facing-camera mode; movement direction is inverted in this mode.
- **◀ 45°** and **45° ▶** rotate the camera and character by 45 degrees.
- **180°** rotates the camera and character by 180 degrees.
- Six houses use different proportions, rotations and roof profiles. All four facades have architectural details; the same oriented footprint drives rendering, collision and shadows.
- Buildings, tree trunks and street-lamp posts block player movement. Movement is swept in small steps and resolves axes separately, allowing the character to slide along walls.
- Two street lamps use warm point/spot lighting with distance attenuation. Opaque building surfaces are not faded by the view-cone or lighting calculation.

## Technical details

- Package: `com.example.isoworld`
- Min Android: 6.0 (API 23)
- Target / compile SDK: 35
- Java 17, Gradle 8.9, Android Gradle Plugin 8.7.3
- The grass field is rendered as a single ground surface; visibility-memory ray tests are distributed across frames to reduce CPU spikes.
