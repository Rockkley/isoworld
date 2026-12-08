# IsoWorld

A standalone Android OpenGL ES 2.0 isometric movement prototype.

## Build APK

GitHub Actions builds a debug APK on every push to `main` and can also be started manually from **Actions → Build Android APK → Run workflow**.

After a successful run, download the `IsoWorld-debug-apk` artifact from the run page.

## Controls

- Hold **ВПЕРЁД** or **НАЗАД** to move.
- **◀ 45°** and **45° ▶** rotate the camera and character by 45 degrees.
- **ЛИЦОМ К КАМЕРЕ** toggles the facing-camera mode and reverses movement input.
- **180°** rotates the camera and character by 180 degrees.

## Technical details

- Package: `com.example.isoworld`
- Min Android: 6.0 (API 23)
- Target / compile SDK: 35
- Java 17, Gradle 8.9, Android Gradle Plugin 8.7.3
