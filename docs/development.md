# Development

Open this directory in Android Studio with SDK 36 and Build Tools 36.0.0. Build with the Gradle wrapper. The APK has no internet permission. The desktop editor stores one local draft where browser storage is available.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
.\release.ps1
```

The Windows release script creates the local Android signing key under `%USERPROFILE%\.android\cueframe-signing` on first use. The password is protected by Windows for the current user. Keep the original key and credential safe and outside Git. Use the original Windows account and key for compatible updates. A fresh key or a debug build cannot update an existing release in place.

Run `gradlew.bat connectedDebugAndroidTest` on an attached Android device to decode a synthetic waveform, render both the original scenes and a trimmed sequence with audio mixing, check portrait dimensions, duration, audio presence and decoded scene order, and remove the temporary outputs. The tests also check the temperature scale for each available camera and feed synthetic gray frames through the preview and recording surfaces to verify warm, cool and Auto output. The project reset test creates three temporary, unpublished MediaStore items from a synthetic fixture. It checks that the default reset preserves files and that an explicit deletion leaves the other project and the export intact. Debug builds use a separate .dev application ID.

Android tests use Robolectric for navigation, saved scripts, simulated take controls and a rendered layout. Pure Java tests exercise cue parsing, camera transforms and LUTs. Run `node tests/editor.cjs` with Playwright installed for the offline editor. On Windows with ANDROID_HOME set, `python tests/shaders.py` and `python tests/shaders.py swiftshader` compile and link the actual camera shaders with the SDK emulator's two GLES drivers. The desktop test also saves a screenshot to `build/previews/desktop.png`.

For a hardware check, use both cameras with an upright subject. Record a short clip of a non-sensitive scene with sound, pause, resume, stop, and play it back. Check orientation, proportions, audio sync, color and absence of prompt text. Repeat at the intended resolution before an important shoot.

## Rebuild the LUT pack

Run these commands in PowerShell from the repository root with JDK 17 or newer.

```powershell
$src = "app/src/main/java/studio/nexttake"
New-Item -ItemType Directory -Force build/looktools | Out-Null
javac -encoding UTF-8 -d build/looktools "$src/Look.java" "$src/GradeBook.java" tests/ExportLooks.java
java -cp build/looktools studio.nexttake.ExportLooks
```

This exports 105 tables to `build/NextTake-LUTs`, reads each back and verifies the RGB bytes. It also rebuilds `app/src/main/res/drawable-nodpi/look_grid.jpg` and the labeled charts in `docs/grades` from the sample portrait. Run the unit tests afterward to check the menu, favorites and table differences.

## Reproduce the screenshots

`StudioTest` draws the Android layouts in Robolectric at 1080 × 2250 with a fictional presenter and simulated takes. See `app/build/previews/` for the camera, projects, reset, white balance, looks, review and editor PNGs. The sample portrait in `app/src/test/resources` was generated with OpenAI image generation. The camera uses the resulting sample thumbnails, not the full test image. These fixtures do not access a camera, microphone or personal recordings.

## Components

- Camera2 drives the camera and OpenGL ES applies the chosen LUT. Hardware support comes from camera characteristics.
- AndroidX Media3 powers the editor preview, playback and H.264/AAC export.
- The [desktop editor](../desktop/NextTake.html) is a single HTML file. It runs without a server.
- The [LUT pack](../looks/README.txt) is dedicated to the public domain under CC0 1.0. That dedication applies to the color tables only.
