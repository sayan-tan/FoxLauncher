# PixelHome

<img width="200" src="/res/drawable-nodpi/ic_launcher_foreground_img.png"/>

## About

A lightweight FOSS Android launcher built on AOSP's Launcher3.

It offers minimalistic, modern, clean looks and essential customization options without bloat.

## Compatibility

PixelHome currently supports Android 8 (API 26) and above (`withoutQuickstep`), or Android 13 (API 33) and above (`withQuickstep`).

Blur effects are supported on Android 12 and above.<br/>
Some OEM/ROMs may hide or disable window-level blurs; if that's your case try checking for an &quot;Allow window-level blurs&quot; option in Display Options or Developer Options.<br/>
Alternatively, try enabling <a href="https://github.com/Magisk-Modules-Alt-Repo/enable-blurs">this Magisk module</a> on rooted devices.

## Building

### Prerequisites
- **JDK 21**
- **Android SDK** with platform **37.2** (`COMPILE_SDK=37.2`) and `ANDROID_HOME` set
- **Gradle** (e.g. `gradle` installed via Homebrew, or generate `./gradlew` via `gradle wrapper`)

### Compile APK

```bash
# Default debug APK (aosp + withoutQuickstep, minSdk 26)
gradle assembleAospWithoutQuickstepDebug

# With Quickstep recents (minSdk 33)
gradle assembleAospWithQuickstepDebug
```

The compiled APK is output to `build/outputs/apk/<flavor>/<buildType>/` (for example, `build/outputs/apk/aospWithoutQuickstep/debug/PixelHome-aosp-withoutQuickstep-debug.apk`).

## Credits

- Forked from [Murine Launcher](https://github.com/alesimula/Murine-launcher) by [alesimula](https://github.com/alesimula)
- Based on AOSP Launcher3 via [yuchuangu85/Launcher3](https://github.com/yuchuangu85/Launcher3)
- [Preview art by Miikrowelle](https://miikrowelle.straw.page)
- [Contains some icons from Lets Icons by sadik sajid](https://www.figma.com/community/plugin/1551156216287797438)