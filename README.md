# Linq

Local-Wi-Fi clipboard and file bridge between an Android phone and a Windows laptop.
Built with Kotlin Multiplatform and Compose Multiplatform. See `PRD.md` for the roadmap.

## Modules
- `:shared` holds shared code (`commonMain`), Android code (`androidMain`) and desktop JVM code (`jvmMain`).
- `:androidApp` is the Android app shell.
- `:desktopApp` is the Windows desktop app shell.

## Requirements
- Windows, JDK 17+ (Android Studio's bundled JBR works), Android SDK (set in `local.properties`).

## Build and run (PowerShell)
```powershell
.\gradlew.bat :androidApp:assembleDebug   # Android debug APK
.\gradlew.bat :desktopApp:run             # run the desktop app
```
Run the Android app from Android Studio on an emulator.

## Tests
```powershell
.\gradlew.bat :shared:jvmTest
.\gradlew.bat :shared:allTests
.\gradlew.bat :desktopApp:build
```

## Notes
- The Android emulator reaches the host PC at `10.0.2.2`. The desktop server uses port `48721`.
- Windows Firewall may prompt the first time the desktop server binds a port. Allow private networks.
- Desktop: closing the window keeps Linq running in the system tray (right-click the tray icon for Open, Pause capture, Quit). Start with `--minimized` to show only the tray icon (`.\gradlew.bat :desktopApp:run --args="--minimized"`). Only one desktop Linq runs at a time; a second start brings the first window to the front (it uses port `48730` on `127.0.0.1`).
- Clipboard capture (desktop) sends text and links you copy to your phone. It skips content that password managers mark as private (the Windows clipboard formats `ExcludeClipboardContentFromMonitorProcessing` and `CanIncludeInClipboardHistory = 0`). This is best effort: it has not been tested against every password manager, and a manager that does not set these formats will be captured. Pause capture from the tray, or turn it off in Settings, before copying secrets from other tools.
