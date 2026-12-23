# Next Take

A portrait Android camera and scene-by-scene teleprompter for talking-head videos. The script stays still until you advance it. The camera writes video and optional microphone audio to Movies/NextTake. Prompts, the grid and controls stay off the video.

- [Install the signed APK](dist/NextTake.apk) on Android 10 or newer with OpenGL ES 3.0.
- [Download the desktop editor](desktop/NextTake.html) and open it locally in a browser. No server is needed.
- [Try the sample script](desktop/First%20take.txt) or use the four scenes included at first launch.

## Shoot a video

1. Allow camera and microphone access. A muted recording requires a separate confirmation.
2. Tap the script icon to import a file, type a script or paste text. You can also share plain text to Next Take from Android. Tap the scene heading to jump to a cue.
3. Tap **Aa** to set text size, alignment, background opacity and visible lines. Swipe within long cues to read more. Hide the prompt for a clear check of the shot.
4. Tap the red circle to start and the square to stop. A second recording creates a new take of that scene. Use **Next** when ready. Tap **Review** in the top bar to watch or manage takes. The Next button also becomes Review on the final scene.
5. For a single continuous clip, use **Pause**, **Next**, then **Resume**. The file keeps the starting scene number. Leaving the camera ends the take.

Volume up starts and stops. Volume down advances the cue. Use the sliders icon to set a countdown, select a camera or resolution, and control stabilization or the torch where available.

## Review and export

1. Open **Review**. Each card shows a scene in script order. Tap its thumbnail to play the current take, or tap the take count to play, select, share or delete an alternative. A new recording becomes the current choice. Choices persist between launches, including for recordings from 1.0.1.
2. **Retake** returns to that cue without deleting the earlier clip. **Skip** leaves the scene out of the cut and keeps its takes. **Delete** asks before permanently removing a specific original from the phone. If another take remains, the newest remaining one replaces a deleted selection.
3. **Preview all** plays the same selected sequence that will be exported. **Export full video** opens the 720p, 1080p and 4K options. Unrecorded scenes are called out and omitted. Each take counts as one clip even if multiple prompts were read during a continuous recording.
4. Keep Review open until saving finishes. Export uses AndroidX Media3 to create a portrait H.264/AAC MP4. Allow space for the render and a Gallery copy. After it finishes tap **Play** or **Share**, or find it later in **Exports** or **Movies/NextTake/Exports**. You can export again without overwriting the originals.

## Move scripts between desktop and phone

Save the editor's text file to a shared folder, such as a Google Drive folder available on both devices. On Android, tap **Scripts → Import from files**, choose that file and tap **Save script**. If the document provider allows a persistent link, **Refresh from linked file** reads the latest text for review. Confirm with **Save script**. Editing after recording creates a new version so previous clips stay associated with their original scenes. Phone edits stay local unless exported. If you replace the file with a new one or your provider doesn't retain links, import the new file.

Plain UTF-8 text works. Blank lines separate scenes. For named scenes, use the format below. Blank lines within named scenes are preserved. A line containing only three hyphens also separates scenes. Limits are 500 scenes and 200,000 characters.

```text
# My video

## Hook
Here’s the thing I wish I’d known earlier.

## Story
Let me show you what happened.
```

## Camera controls

- The portrait viewfinder preserves a 9:16 frame. Front preview is mirrored. The encoder uses the unmirrored image. Android's camera texture transform is checked before applying orientation.
- Tap zoom stops for quick framing. Tap **Lens** above the zoom stops or long-press a stop to select a physical lens where exposed. Android may switch optics or crop digitally in auto lens mode.
- Choosing ISO or shutter sets both manually. EV returns to automatic exposure. White balance presets, auto lock, temperature, tint, focus distance, continuous AF, stabilization and flash depend on the selected device and sensor.
- Tap the format readout between Lens and Assist to change resolution, frame rate, H.264 or HEVC, target bitrate, microphone mode, recording white balance lock, selfie mirroring and anti-flicker options. The default is 1080p when available. 720p and 4K are listed when reported by the camera. Recording defaults to a 30 fps target, H.264 and AAC in MP4. The level meter during recording shows the peak microphone amplitude. Actual frame rate and supported encoder sizes depend on hardware, light and temperature. If a combination fails, try the automatic lens and a lower resolution.
- The LUT panel offers four original creative looks plus Clean. Adjust strength or load a UTF-8 3D .cube LUT with 2–64 samples per axis, RGB values in red-fastest order and optional DOMAIN_MIN / DOMAIN_MAX. A custom LUT stays in memory for this session. The LUT panel switches between baking a look into video and applying it only to the preview. The [same five tables](looks/) are provided under CC0 for desktop use.

- Tap a subject in the preview to prioritize focus and metering for 3.5 seconds on supported cameras. Manual focus supports saving two distances and pulling focus to either over 0.8 seconds. Auto ISO and shutter display measured values prefixed by A. Shutter angle follows frame rate.
- **Assist** provides zebra stripes, false color, green focus peaking, a histogram, a thirds grid and a vertical social safe area. The histogram samples the displayed preview, including any active look or exposure aid. All guides stay out of the recording.
- The camera is designed for a single phone recording vertical SDR video. Features such as Blackmagic Cloud, multicamera control, vendor-specific log/HDR formats, external timecode and off-speed capture are outside this build.

## Development

Open this directory in Android Studio with SDK 36 and Build Tools 36.0.0. Build with the Gradle wrapper. The APK has no network permission. The desktop editor stores one local draft where browser storage is available.

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
.\release.ps1
```

The Windows release script creates the local Android signing key under `%USERPROFILE%\.android\cueframe-signing` on first use. The password is protected by Windows for the current user. Keep the original key and credential safe and outside Git. Use the original Windows account and key for compatible updates. A fresh key or a debug build cannot update an existing release in place.

Run `gradlew.bat connectedDebugAndroidTest` on an attached Android device to join synthetic scenes, validate portrait dimensions, duration, audio presence and decoded scene order, and remove the temporary output. Debug builds use a separate .dev application ID.

Android tests use Robolectric for navigation, saved scripts, simulated take controls and a rendered layout. Pure Java tests exercise cue parsing, camera transforms and LUTs. Run `node tests/editor.cjs` with Playwright installed for the offline editor. On Windows with ANDROID_HOME set, `python tests/shaders.py` and `python tests/shaders.py swiftshader` compile and link the actual camera shaders with the SDK emulator's two GLES drivers. Compile tests/ExportLooks.java alongside Look.java to regenerate and round-trip the tables.

For a hardware check, use both cameras with an upright subject. Record a short clip of a non-sensitive scene with sound, pause, resume, stop, and play it back. Check orientation, proportions, audio sync, color and absence of prompt text. Repeat at the intended resolution before an important shoot.
