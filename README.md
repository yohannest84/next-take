# Next Take

**Record one scene at a time.** Next Take is a portrait Android camera, teleprompter and video editor for short talking-head videos. Read a stationary cue, record a take, then move on when you're ready. Fix one scene without repeating the others.

[**Download the signed APK**](https://github.com/yohannest84/next-take/releases/download/v1.5/NextTake-1.5.apk) · [All downloads](https://github.com/yohannest84/next-take/releases/latest) · [User guide](docs/guide.md) · [Changelog](CHANGELOG.md)

Android 10 or later · OpenGL ES 3.0 · No account or internet permission

## See the workflow

| Shoot | Choose a look | Review takes | Edit and export |
|:---:|:---:|:---:|:---:|
| ![Camera with two takes and a stationary prompt](docs/screenshots/camera.png) | ![Portrait LUT thumbnails, categories and strength](docs/screenshots/looks.png) | ![Review screen showing takes by scene](docs/screenshots/review.png) | ![Editor with split clips, waveform and trim handles](docs/screenshots/editor.png) |

These Android UI screenshots use an AI-generated sample portrait, simulated takes and a sample waveform. Tap a screenshot to enlarge it.

## Download version 1.5

| File | What to do |
| --- | --- |
| [Android APK](https://github.com/yohannest84/next-take/releases/download/v1.5/NextTake-1.5.apk) | Open on your phone and install. To upgrade, install over the existing signed app. |
| [Desktop script editor](https://github.com/yohannest84/next-take/releases/download/v1.5/NextTake.html) | Save the HTML file, then open it locally in a browser. |
| [Four-scene sample](https://github.com/yohannest84/next-take/releases/download/v1.5/First-take.txt) | Choose **Scripts → Import from files** on Android. |
| [105 LUTs for desktop](https://github.com/yohannest84/next-take/releases/download/v1.5/NextTake-LUTs-1.5.zip) | Unzip and choose a 3D `.cube` file in your grading software. |
| [SHA-256 checksums](https://github.com/yohannest84/next-take/releases/download/v1.5/SHA256SUMS.txt) | Compare the downloaded files with the published hashes. |

If Android asks, allow installation from the app you used to open the APK. You can switch this permission off again afterward. Keep your existing installation when upgrading. Uninstalling clears local scripts, selections and edit drafts.

## Make your first video

1. Open the sample project or tap the **document** icon to paste or import a script. Use a blank line between scenes. Keep each cue to about 10–15 words.
2. Tap **Record**, read the cue and stop. Record again to add another take. The prompt shows how many takes you have for each scene.
3. Tap **Next** when ready. Use **Review** to pick a take, retake a scene, skip it or edit just that scene.
4. Open **Edit full video** to drag trim handles, cut pauses using the waveform, add captions and mix music. Edits leave the originals in place.
5. Tap **Export full video** in Review to save a vertical MP4 in `Movies/NextTake/Exports`. Choose 720p, 1080p or 4K, subject to device support.

## What's new in 1.5

**Each new script starts a separate project.** Import a file or save a pasted script to open scene 1 with zero takes. Tap the script title to see your saved projects and resume at the last scene, complete with earlier takes and edits.

**Clear all takes** resets the current shoot. Use the trash icon beside a project to remove its script as well. Both actions ask for confirmation and keep original videos by default. [See the project manager and reset controls](docs/guide.md#manage-projects).

## White balance

**Drag WB up or down** to change white balance in 10 K steps. Swipe sideways for tint, tap for sliders or hold for Auto. On cameras without native Kelvin control, the app applies an approximate adjustment to both the preview and recording. [See the white balance controls](docs/guide.md#white-balance).

## Looks and interface

The **Zinc** palette changes the interface colors. Zinc does not tint your footage. The camera now includes **100 new LUTs** in ten categories alongside the original five. Hold a thumbnail to favorite it. Drag sideways on the LUT readout to adjust strength. [See the full LUT catalog](docs/looks.md).

## Write on desktop

[![Offline editor with script on the left and cue preview on the right](docs/screenshots/desktop.png)](desktop/NextTake.html)

Export a UTF-8 text file, transfer it to your phone or open it from a shared folder. Use **Refresh from linked file** to reread changes if the provider supports a persistent link. [Script format and transfer guide](docs/guide.md#move-scripts-between-desktop-and-phone)

## Privacy and support

The app requests camera and microphone access for recording. The Android app has no internet permission. Its media libraries also declare network-state and wake-lock permissions. Original recordings are saved under `Movies/NextTake`. Scripts, drafts and favorite selections stay in app storage. Back up the original videos separately. Files you share or save through a cloud provider follow that provider's settings.

[Camera controls and editing](docs/guide.md) · [Build and test](docs/development.md) · [Report a problem](https://github.com/yohannest84/next-take/issues/new)

When reporting a problem, include the phone model, Android version, app version, selected lens and recording settings. Leave out private clips and scripts.
