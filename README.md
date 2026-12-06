# Linq

Linq moves text, links, screenshots and small files between your Android phone and your Windows PC over your
local Wi-Fi. It replaces "sending things to yourself" in a chat app: no cloud, no account, no internet needed.
Everything stays on your two devices.

The Windows app is the server; the phone connects to it. Built with Kotlin Multiplatform and Compose Multiplatform.

> Screenshots: _to be added_ (Today feed on the phone, desktop window with the tray menu, Settings).

## Download

Linq sends text, links, screenshots and files up to 25 MB between your Android phone and your Windows PC over your
own Wi-Fi, in both directions, in about a second. Copy something on the PC and it is on the phone; share something
on the phone and it is on the PC's clipboard. There is no cloud and no account: the two devices talk to each other
directly, and nothing leaves your network.

**[Download the latest release](https://github.com/VISP06/Linq/releases/latest)**. Each release has:
| File | For |
|---|---|
| `Linq-<version>-windows.exe` | Windows 10/11 installer (recommended) |
| `Linq-<version>-windows.msi` | Windows installer in MSI format (same app) |
| `Linq-<version>-android.apk` | Android 7.0 or newer |
| `SHA256SUMS.txt` | Checksums to verify the downloads |

**System requirements**

- **Windows:** Windows 10 or 11, 64-bit (x64). About 150 MB for the program (the Java runtime is included,
  nothing else to install), plus space for your items, which are kept for 7 days. No admin rights needed.
- **Android:** Android 7.0 (API 24) or newer.
- **Network:** both devices on the same Wi-Fi (or the PC on the phone's hotspot), on a network that lets devices
  reach each other. No internet connection is needed.
### Install on Windows

Free code signing provided by SignPath.io, certificate by SignPath Foundation. Status: **applying**, so the current
installers are still unsigned; see the [code signing policy](docs/CODE_SIGNING_POLICY.md).
1. Run `Linq-<version>-windows.exe`. It installs for your user only (no admin rights) and adds Start menu and desktop
   shortcuts.
2. Until code signing is live, the installer is **not signed**, so Windows warns about it:
   - **SmartScreen** ("Windows protected your PC"): click **More info**, then **Run anyway**.
   - **Smart App Control** blocks unsigned apps completely when it is **On**, and there is no "Run anyway". Check
     Windows Security > App & browser control > Smart App Control. In **Evaluation** mode it may let Linq run; in **On**
     mode you would have to turn it off (Windows does not let you turn it back on without a reset), so only do that if
     you are comfortable with it. Company PCs can block unsigned apps by policy too.
3. Start Linq. When Windows Firewall asks, allow it on **Private networks** (see "Firewall" below). Closing the window
   keeps Linq in the tray.

### Install on Android

1. Open `Linq-<version>-android.apk` on the phone (download it there, or copy it over).
2. Android asks to **allow installs from this source** (your browser or file manager): allow it, go back and install.
3. **Play Protect** may warn because the app is not from the Play Store. Choose **Install anyway** (or "More details >
   Install anyway"). Linq has no internet features, analytics or ads.
4. Open Linq and allow **notifications** (Android 13+) so items from the PC show up with a Copy button, and
   **Nearby devices** (Android 17+) so Linq may reach the PC on your Wi-Fi.

### Uninstall

- **Windows:** first turn off Settings > **Start with Windows** in Linq if you turned it on (the uninstaller does not
  remove that startup shortcut; otherwise delete `Linq.lnk` from `shell:startup` afterwards). Quit Linq from the tray
  icon. Then open Windows **Settings > Apps > Installed apps**, find **Linq**, click **...** > **Uninstall**. This
  removes the program from `%LOCALAPPDATA%\Linq`. Your items, files, settings and logs in `%APPDATA%\Linq` are kept
  so a reinstall picks them up; delete that folder to remove them too.
- **Android:** long-press the Linq icon > **Uninstall** (or Settings > Apps > Linq > Uninstall). This removes the app
  and all its items. To also remove the phone from the PC's list, tap **Unpair this phone** in Linq first, or Unpair
  it later in the PC's Settings.

### Pair the phone with the PC
1. On the PC, open Linq > **Settings** (gear icon) > **Start pairing**. A 6-digit PIN and the PC's address
   (for example `192.168.1.5:48721`) appear. The PIN is valid for 2 minutes and works once.
2. On the phone, tap your PC under "Laptops on this network", or type the **address** and **port** shown on the PC.
3. Enter the **PIN** and tap **Pair**.
4. Both apps show **Connected**. Type something on one side; it appears on the other within about a second.

Both devices must be on the same Wi-Fi, and Windows must treat that Wi-Fi as a **Private network**: if the phone
cannot find or reach the PC, open Settings > Network & internet > Wi-Fi > your network and set **Network profile
type** to **Private** (more under "Firewall"). On hostel, hotel or guest Wi-Fi use the phone's hotspot instead (see
"Hostel, hotel and guest Wi-Fi").

You pair once. To remove a pairing use **Unpair** on either side; five wrong PINs lock pairing for 60 seconds.

### Verify the download (optional)

`SHA256SUMS.txt` lists the SHA-256 hash of each file. Download it next to the files and compare.

Windows (PowerShell, in the download folder):

```powershell
Get-Content SHA256SUMS.txt | ForEach-Object {
    $hash, $name = $_ -split '  '
    if (Test-Path $name) {
        $ok = (Get-FileHash $name -Algorithm SHA256).Hash -eq $hash
        "$name : $(if ($ok) { 'OK' } else { 'MISMATCH - do not install' })"
    }
}
```

Linux, macOS or Git Bash: `sha256sum -c --ignore-missing SHA256SUMS.txt`.
On the phone you can compare the APK's hash with a file manager or checksum app that shows SHA-256.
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

See **System requirements** under Download above.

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
| Windows blocks the installer ("Application Control policy" or SmartScreen) | The installer is not code-signed. SmartScreen: More info > Run anyway (see "Install on Windows"). Smart App Control or a company policy blocks unsigned apps entirely; run from source instead (`.\gradlew.bat :desktopApp:run`). |
| "Start with Windows" is greyed out | It only works in the installed app, not in a development run. |
| Android says "App not installed" when updating | The installed APK was signed with a different key (for example a debug build). Uninstall Linq from the phone, then install the new APK (items on the phone are lost). |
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

The release build is minified with R8 (`androidApp/proguard-rules.pro`). It is signed with the release key from`nkeystore.properties` or the `LINQ_KEYSTORE_*` environment variables (see `docs/RELEASING.md`); without either it is`nsigned with the debug key and the build prints a warning, so local builds always work.

**Icons** are generated by `tools\generate-icons.ps1` (Android legacy PNGs, `desktopApp\icons\linq.ico`, the tray
and window PNGs). The Android adaptive icon is a vector in `androidApp\src\main\res\drawable`.

## Releasing

Releases are built by GitHub Actions (`.github/workflows/release.yml`) when a version tag is pushed:

1. Set `linq.version=X.Y.Z` in `gradle.properties` and `APP_VERSION` in `core/Constants.kt` (a test checks they match).
   The Android versionCode becomes X*10000 + Y*100 + Z.
2. Commit: `git commit -am "Release X.Y.Z"` and push it to `main`.
3. Tag the commit: `git tag vX.Y.Z`.
4. Push the tag: `git push origin vX.Y.Z`.

The workflow refuses a tag that does not match `linq.version`, runs the tests, builds the signed APK and both Windows
installers, and publishes them with `SHA256SUMS.txt` and generated release notes. One-time setup (signing secrets)
and the full checklist: `docs/RELEASING.md`. Pull requests and pushes to `main` run `.github/workflows/ci.yml`
(tests and debug builds).

## Tests
```powershell
.\gradlew.bat :shared:jvmTest        # JVM tests (desktop and shared logic)
.\gradlew.bat :shared:allTests       # plus the Android host tests
.\gradlew.bat :desktopApp:build
.\gradlew.bat :androidApp:lintDebug
```

Opt-in real-multicast test: `.\gradlew.bat :shared:jvmTest --tests *JmdnsLoopbackTest "-Plinq.mdns.tests=true"` (in PowerShell, quote `-P` arguments that contain a dot).
The manual end-to-end checklist is `docs/QA.md`.

## Project layout

- `:shared`: shared code (`commonMain`), Android code (`androidMain`) and desktop code (`jvmMain`: Ktor server,
  clipboard watcher, tray helpers, mDNS, autostart).
- `:androidApp`: the Android app shell (activities, foreground service, share target, notifications).
- `:desktopApp`: the Windows app shell (window, tray, packaging).
- `PRD.md` is the product spec, `PROGRESS.md` the milestone log with decisions and known issues.

## Code signing and security

- [Code signing policy](docs/CODE_SIGNING_POLICY.md): what is signed, by whom, and how to verify a download.
- [Security policy](SECURITY.md): how to report a vulnerability privately.

## Privacy

Linq has no analytics, no crash reporting and no cloud service. It talks only to your paired device on the local
network (plain HTTP on the LAN with a per-phone token; see `PRD.md` for the security model).
