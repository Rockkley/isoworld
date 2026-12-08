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
- The demonstration building has four facades, entrances and windows. Walk around it; collision prevents walking through its walls.

## Technical details

- Package: `com.example.isoworld`
- Min Android: 6.0 (API 23)
- Target / compile SDK: 35
- Java 17, Gradle 8.9, Android Gradle Plugin 8.7.3
