# Linq

Linq moves text, links, screenshots and small files between your Android phone and your Windows PC over your
local Wi-Fi. It replaces "sending things to yourself" in a chat app: no cloud, no account, no internet needed.
Everything stays on your two devices.

The Windows app is the server; the phone connects to it. Built with Kotlin Multiplatform and Compose Multiplatform.

> Screenshots: _to be added_ (Today feed on the phone, desktop window with the tray menu, Settings).

## Features

- **Today feed** on both devices: one list, newest first, with Phone/Laptop badges and All/Phone/Laptop filters.
- **Text and links** in both directions; links get an Open button. Up to 1 MB of text.
- **Images and screenshots**, uncompressed (PNG/JPEG/WebP/GIF), with thumbnails, Copy image and Save.
- **Files and PDFs** up to 25 MB, with Open and Save. Files that can run code (`.exe`, `.bat`, ...) are never opened
  directly and ask before saving.
- **Desktop clipboard capture**: what you copy on the PC (text, links, screenshots) appears on the phone. Items from
  the phone can go straight to the PC clipboard. Password-manager content marked as private is skipped.
- **Share menu on Android**: share from any app to Linq; it is saved at once and sent when the PC is reachable.
- **Background sync with notifications** on the phone (with a Copy button), and a tray icon on Windows
  (Open, Pause capture, Quit). Closing the window keeps Linq in the tray.
- **Offline queue**: items made while the other device is away are sent, in order, when it is back.
- **Finds the PC again** after its address changes (mDNS discovery and a port scan), and after sleep.
- **History** grouped by day; the Today feed rolls over at midnight. Everything older than 7 days is removed
  automatically on each device.
- **Start with Windows** (installed app), storage usage and "Clear all items" in Settings.
- Light and dark theme following the system; Material You colours on Android 12+.

## Requirements

- Windows 10 or 11 (64-bit) for the desktop app.
- Android 7.0 (API 24) or newer for the phone app.
- Both on the same Wi-Fi network (or the PC on the phone's hotspot), and the network must let devices talk to each
  other (see "Hostel, hotel and guest Wi-Fi").

## Setup and pairing

1. **Install the desktop app** (`Linq-1.0.0.exe`, see "Build and package") and start Linq. When Windows Firewall
   asks, allow Linq on **Private networks** (see "Firewall").
2. **Install the phone app** (`androidApp-release.apk`) and open it. Allow notifications when asked
   (and "Nearby devices" on Android 17 and newer).
3. On the PC open **Settings > Pair a phone > Start pairing**. A 6-digit PIN and the PC's address appear. The PIN is
   valid for 2 minutes and can be used once.
4. On the phone, pick your PC under "Laptops on this network", or type the address and port shown on the PC
   (on the Android emulator use `10.0.2.2`). Tap **Test connection** if you like, enter the PIN and tap **Pair**.
5. Both devices show **Connected**. Type something on one side; it appears on the other within about a second.

You pair once. To remove a pairing use **Unpair** on either side; five wrong PINs lock pairing for 60 seconds.

## Using Linq

- **Phone to PC:** type in the input bar, or use Android's Share menu and pick Linq. On the PC the item appears in
  the feed and (by default) on the clipboard, ready to paste.
- **PC to phone:** copy anything (Ctrl+C, Win+Shift+S), type in the input bar, drop files on the window, use the
  paperclip, or press Ctrl+V in the Linq window to add copied files. The phone shows a notification.
- **Tray:** right-click the tray icon for Open, Pause capture and Quit. Pause capture before copying secrets from
  tools that do not mark them as private.
- **Keyboard (desktop):** Enter sends, Shift+Enter adds a line, Tab moves between controls, Esc leaves History and
  Settings.

## Firewall

The phone connects to the PC on **TCP port 48721** (or the next free port up to 48741). Discovery uses mDNS
(**UDP 5353**, multicast 224.0.0.251). The installed app listens as `Linq.exe`; a development run listens as the JDK's
`java.exe` ("OpenJDK Platform binary").

- The first time Linq starts, Windows asks whether it may use the network. Allow **Private networks**.
- If you clicked Cancel: Windows Security > Firewall & network protection > Allow an app through firewall >
  Change settings, find Linq (or the Java entry for a development run) and tick **Private**.
- If Windows treats your Wi-Fi as **Public**, the phone can neither find nor reach the PC. Either set the network to
  Private (Settings > Network & internet > Wi-Fi > your network > Network profile type) or also allow Linq on
  Public networks (only do that on networks you trust).
- Linq only accepts connections from private (LAN) addresses and only from paired phones.

## Hostel, hotel and guest Wi-Fi

Many shared networks (hostels, hotels, campus and guest Wi-Fi) use **client isolation**: devices on the network
cannot see each other. Then discovery and connections fail even with the right address. What works:

- Turn on the **phone's hotspot**, connect the PC to it, and pair using the address shown in the PC's Settings
  (discovery may not work on a hotspot; type the address). Linq's traffic stays between the two devices and does not
  use mobile data.
- A home router or a small travel router of your own.

## Troubleshooting

| Problem | What to try |
|---|---|
| Phone shows "Cannot reach the laptop" | Linq runs on the PC (tray icon)? Same Wi-Fi? Firewall allows Linq on this network type? Try the address from the PC's Settings. |
| Phone says "Offline" with "does not answer at the saved address" | Tap **Find my laptop again**. If the PC changed networks, it is found again by discovery or the port scan; on isolated Wi-Fi use the hotspot. |
| "Something answered at this address, but it is not Linq" | Another program uses that port. The PC's Settings shows Linq's actual port. |
| "Server could not start: No free port..." | Ports 48721 to 48741 are all in use. Close the program using them, then restart Linq. |
| Nothing appears when I copy on the PC | Capture may be paused (tray) or off (Settings > Clipboard). Password-manager content is skipped on purpose. |
| Phone gets items late while asleep | Phone Settings > Battery optimization: set Linq to "Unrestricted"/"Not optimized". |
| "Too large (max 25 MB)" | Linq only sends files up to 25 MB and text up to 1 MB. |
| "Not enough storage" | Free space on the receiving device (Linq keeps a 50 MB margin), then tap Retry. |
| Windows blocks the installer ("Application Control policy" or SmartScreen) | The installer is not code-signed yet. SmartScreen: More info > Run anyway. Smart App Control or a company policy blocks unsigned apps entirely; run from source instead (`.\gradlew.bat :desktopApp:run`). |
| "Start with Windows" is greyed out | It only works in the installed app, not in a development run. |
| A second Linq does not start | Only one runs; starting it again brings the existing window to the front. |

**Logs:** the desktop writes `%APPDATA%\Linq\logs\linq.log` (rotating, at most 5 files of 1 MB). Logs contain ids,
types, sizes and states only, never clipboard contents, PINs or tokens. On the phone, use `adb logcat -s System.out`
(same rules: no contents, PINs or tokens).

**Data:** desktop `%APPDATA%\Linq` (database, files, settings, logs); phone: the app's private storage.
Uninstalling the desktop app keeps `%APPDATA%\Linq`; delete it by hand for a clean start.

## Build and package

Requirements: Windows, JDK 17 or newer for Gradle (Android Studio's bundled JBR works), the Android SDK (path in
`local.properties`). Packaging uses `jpackage` from the JDK that runs Gradle, so that JDK must be 17 or newer.

```powershell
.\gradlew.bat :desktopApp:run                        # run the desktop app (with the debug menu)
.\gradlew.bat :desktopApp:run --args="--minimized"   # tray only
.\gradlew.bat :androidApp:assembleDebug              # debug APK (run it from Android Studio)
```

**Windows installer**

```powershell
.\gradlew.bat :desktopApp:packageReleaseExe   # desktopApp\build\compose\binaries\main-release\exe\Linq-1.0.0.exe
.\gradlew.bat :desktopApp:packageReleaseMsi   # desktopApp\build\compose\binaries\main-release\msi\Linq-1.0.0.msi
.\gradlew.bat :desktopApp:createReleaseDistributable  # unpacked app folder, no installer
```

- Both installers need the **WiX Toolset 3**. The Compose Gradle plugin downloads it automatically on the first
  packaging run (internet needed once, about 30 MB from GitHub, kept in `build\wix311`).
- The installer is per user (`%LOCALAPPDATA%\Linq`, no admin rights) with Start menu and desktop shortcuts. A newer
  version upgrades the installed one (fixed upgrade code).
- The bundled Java runtime contains only the modules Linq needs. The installer is **not code-signed**.
- The version comes from `linq.version` in `gradle.properties` (desktop, Android and the server's `/health`; a test
  keeps `Constants.APP_VERSION` in sync).

**Android release APK**

```powershell
.\gradlew.bat :androidApp:assembleRelease          # androidApp\build\outputs\apk\release\androidApp-release.apk
.\gradlew.bat :androidApp:verifyReleaseKeepRules   # checks R8 kept the classes reached by reflection/JNI
```

The release build is minified with R8 (`androidApp/proguard-rules.pro`) and, for now, signed with the debug key so
it installs on the emulator. Publishing needs a real keystore.

**Icons** are generated by `tools\generate-icons.ps1` (Android legacy PNGs, `desktopApp\icons\linq.ico`, the tray
and window PNGs). The Android adaptive icon is a vector in `androidApp\src\main\res\drawable`.

## Tests

```powershell
.\gradlew.bat :shared:jvmTest        # JVM tests (desktop and shared logic)
.\gradlew.bat :shared:allTests       # plus the Android host tests
.\gradlew.bat :desktopApp:build
.\gradlew.bat :androidApp:lintDebug
```

Opt-in real-multicast test: `.\gradlew.bat :shared:jvmTest --tests *JmdnsLoopbackTest -Plinq.mdns.tests=true`.
The manual end-to-end checklist is `docs/QA.md`.

## Project layout

- `:shared`: shared code (`commonMain`), Android code (`androidMain`) and desktop code (`jvmMain`: Ktor server,
  clipboard watcher, tray helpers, mDNS, autostart).
- `:androidApp`: the Android app shell (activities, foreground service, share target, notifications).
- `:desktopApp`: the Windows app shell (window, tray, packaging).
- `PRD.md` is the product spec, `PROGRESS.md` the milestone log with decisions and known issues.

## Privacy

Linq has no analytics, no crash reporting and no cloud service. It talks only to your paired device on the local
network (plain HTTP on the LAN with a per-phone token; see `PRD.md` for the security model).
