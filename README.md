# Launcher Flair

An LSPosed module for the **HyperOS tablet launcher**. Phones and foldables aren't supported.

HyperOS' launcher for tablets is a different build than phones.
This exists because nobody else makes launcher patches for the tablet build.

## What it does

- Fly-in animation on unlock, even on devices Xiaomi blacklisted (which, why. They run perfectly fine.)
- Dock slides in on unlock and when you close an app
- Spring sliders for the fly-in (damping, response, depth, stagger)
- App open/close and home transition speed
- Full animations on "Lite" builds: apps shrink back into their icon
- Folder and recents blur, plus wallpaper zoom

## Misc stuff

- Tested on: Redmi Pad SE 8.7 (`dizi`), HyperOS 3.0.301, MiuiHome 4.50.0.1183
- Needs: root, plus LSPosed or Vector (JingMatrix's fork). Scope: `com.miui.home` and `com.miui.miwallpaper`
- How it works: forces the launcher's device-level checks (`isMiddleLevelDeviceFromFolme`, `isLowLevelOrLiteDevice`, `DockControllerImpl.isHighLevelDevice`, the unlock-animation blacklist) and the wallpaper app's zoom gate. It also deoptimizes callers that ART inlined, so the hooks stick.
- Settings reach the launcher through a small read-only `ContentProvider`, since Vector doesn't share prefs.
- Build: run `./build.sh` (JDK 11+ and Android SDK build-tools 36, no Gradle). Output is `build/LauncherFlair.apk`.
- Undo: disable the module in LSPosed or Vector, then restart the launcher.
# HyperOS-Tablet-Launcher-Flair
