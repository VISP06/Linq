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
