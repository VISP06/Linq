# Linq

**Send text, links, screenshots and files between your Android phone and your Windows PC over your own Wi-Fi.**

[![Latest release](https://img.shields.io/github/v/release/VISP06/Linq)](https://github.com/VISP06/Linq/releases/latest)
[![License: MIT](https://img.shields.io/github/license/VISP06/Linq)](LICENSE)
[![CI](https://img.shields.io/github/actions/workflow/status/VISP06/Linq/ci.yml?branch=main&label=CI)](https://github.com/VISP06/Linq/actions/workflows/ci.yml)
![Platform: Android | Windows](https://img.shields.io/badge/platform-Android%20%7C%20Windows-blue)

## Why Linq

Sending things to yourself on WhatsApp or a similar chat app works, but it needs an internet connection, it
compresses your screenshots, and it fills your chats with notes to yourself.

Linq connects your phone and your PC directly over the local network. There is no cloud and no account, and
screenshots arrive exactly as they were taken. Copy something on the PC and it shows up on the phone; share something
on the phone and it is ready to paste on the PC.

## Screenshots

<table>
  <tr>
    <td valign="top"><img src="docs/screenshots/Linq_Desktop.png" width="560" alt="Linq on Windows in dark theme: the Today feed with a Connected status chip, All, Phone and Laptop filters, a PDF file card (CN assignment solutions.pdf, 6.4 MB) with Open and Save, a screenshot card with Copy image and Save, and the input bar with a paperclip and a send button"></td>
    <td valign="top"><img src="docs/screenshots/Linq_Phone.jpeg" width="220" alt="Linq on Android in dark theme: the feed filtered to Phone with a Connected status chip, showing two text cards, 'Select text -> Share -> Select Linq to send it to your desktop' and 'Hello World', each with a Copy button"></td>
  </tr>
  <tr>
    <td>Windows: a PDF and a screenshot sent from the laptop.</td>
    <td>Android: notes sent from the phone.</td>
  </tr>
</table>

## Features

**What you can send**
- Text and links (links get an Open button), up to 1 MB of text.
- Screenshots and images (PNG, JPEG, WebP, GIF), uncompressed, with thumbnails, Copy image and Save.
- Files and PDFs up to 25 MB, with Open and Save. Files that can run code (`.exe`, `.bat`, ...) are never opened
  directly and ask before saving.

**How it syncs**
- Both directions, usually within about a second.
- Items made while the other device is away are queued and sent in order when it is back.
- The phone finds the PC again after its address changes (mDNS discovery and a port scan) and after the PC sleeps.
- A Today feed with Phone/Laptop filters, and a History grouped by day. Items older than 7 days are removed
  automatically on each device.

**On Windows**
- Clipboard capture: what you copy (text, links, screenshots) goes to the phone. Content that password managers mark
  as private is skipped.
- Items from the phone can go straight onto the clipboard.
- Tray icon with Open, Pause capture and Quit; closing the window keeps Linq running.
- Drag and drop, the paperclip button, or Ctrl+V to add files.
- Start with Windows (installed app), storage usage and "Clear all items" in Settings.

**On Android**
- Share from any app to Linq; the item is saved at once and sent when the PC is reachable.
- Notifications for items from the PC, with a Copy button.
- Background sync through a foreground service, optionally started when the phone boots.

**Privacy**
- No cloud servers, accounts, analytics or telemetry. Your items go only to your own paired device on your local network.
- An optional **Check for updates** in Settings (manual; automatic once a day only if you turn it on) asks the GitHub API for the latest release and opens it in your browser. It sends no personal data.

## Download

**Step 1: [download the latest release](https://github.com/VISP06/Linq/releases/latest).** Each release has:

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
3. Start Linq. When Windows Firewall asks, allow it on **Private networks** (see [Quick start](#quick-start)).
   Closing the window keeps Linq in the tray.

### Install on Android

1. Open `Linq-<version>-android.apk` on the phone (download it there, or copy it over).
2. Android asks to **allow installs from this source** (your browser or file manager): allow it, go back and install.
3. **Play Protect** may warn because the app is not from the Play Store. Choose **Install anyway** (or "More details >
   Install anyway"). Linq has no analytics or ads; its only internet use is the optional update check.
4. Open Linq and allow **notifications** (Android 13+) so items from the PC show up with a Copy button, and
   **Nearby devices** (Android 17+) so Linq may reach the PC on your Wi-Fi.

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

### Uninstall

- **Windows:** first turn off Settings > **Start with Windows** in Linq if you turned it on (the uninstaller does not
  remove that startup shortcut; otherwise delete `Linq.lnk` from `shell:startup` afterwards). Quit Linq from the tray
  icon. Then open Windows **Settings > Apps > Installed apps**, find **Linq**, click **...** > **Uninstall**. This
  removes the program from `%LOCALAPPDATA%\Linq`. Your items, files, settings and logs in `%APPDATA%\Linq` are kept
  so a reinstall picks them up; delete that folder to remove them too.
- **Android:** long-press the Linq icon > **Uninstall** (or Settings > Apps > Linq > Uninstall). This removes the app
  and all its items. To also remove the phone from the PC's list, tap **Unpair this phone** in Linq first, or Unpair
  it later in the PC's Settings.

## Quick start

1. On the PC, open Linq > **Settings** (gear icon) > **Start pairing**. A 6-digit PIN and the PC's address
   (for example `192.168.1.5:48721`) appear. The PIN is valid for 2 minutes and works once.
2. On the phone, tap your PC under "Laptops on this network", or type the **address** and **port** shown on the PC.
3. Enter the **PIN** and tap **Pair**.
4. Both apps show **Connected**. Type something on one side; it appears on the other.

You pair once. To remove a pairing, use **Unpair** on either side. Five wrong PINs lock pairing for 60 seconds.

> **Windows firewall:** Windows must treat your Wi-Fi as a **Private network**, and Linq must be allowed on Private
> networks. If the phone cannot find or reach the PC, open Settings > Network & internet > Wi-Fi > your network and set
> **Network profile type** to **Private**. If you clicked Cancel on the firewall prompt: Windows Security > Firewall &
> network protection > Allow an app through firewall > Change settings, find Linq and tick **Private**. Linq listens on
> TCP port 48721 (or the next free port up to 48741) and uses mDNS (UDP 5353) for discovery.

## How it works

The Windows app is the server: it runs a small Ktor HTTP server on your local network. The phone pairs with it once
using the PIN and receives a token. After that it sends and downloads items over HTTP with that token, and keeps a
WebSocket open for live updates. Each device keeps its own copy of the items in a local Room database, with files
stored next to it. The full protocol is in [docs/PROTOCOL.md](docs/PROTOCOL.md).

```mermaid
flowchart LR
    subgraph Phone["Android phone"]
        PA["Linq app"] --- PDB[("Room database and files")]
    end
    subgraph Laptop["Windows laptop"]
        LS["Ktor server, port 48721"] --- LDB[("Room database and files")]
    end
    PA -->|"HTTP: pair, send, download"| LS
    PA <-.->|"WebSocket: live events"| LS
```

## Limitations

- **Windows and Android only.** No iOS, macOS or Linux apps.
- **Files up to 25 MB**, text up to 1 MB. Transfers are not resumable: a file interrupted near the end is sent again
  from the start.
- **Not encrypted.** Traffic is plain HTTP on the local network. It is protected by one-time PIN pairing, a per-phone
  token and a filter that only accepts private (LAN) addresses, but anyone who can watch your Wi-Fi traffic could read
  the items. TLS is a possible future improvement.
- **Unsigned Windows installer** until code signing is live: SmartScreen warns, and Smart App Control in its On
  state blocks it.
- **Shared Wi-Fi:** hostel, hotel, campus and guest networks often isolate devices from each other, so the phone
  cannot reach the PC. Use the phone's hotspot instead.
- **Battery savers:** phones with aggressive battery management can stop background sync or delay items until Linq
  is opened.

## Troubleshooting

| Symptom | Likely cause | Fix |
|---|---|---|
| Phone says "Cannot reach the laptop" or shows the "does not answer at the saved address" banner | Linq is not running on the PC, the devices are on different networks, or the firewall blocks Linq | Check the tray icon on the PC and that both are on the same Wi-Fi. Tap **Find my laptop again**, or type the address from the PC's Settings. |
| The PC is never found, even with the right address | Windows marks the Wi-Fi as a **Public** network | Set the network to **Private** and allow Linq on Private networks (see [Quick start](#quick-start)). |
| Works at home, not on hostel, hotel or guest Wi-Fi | The network isolates devices from each other (client isolation) | Turn on the phone's hotspot, connect the PC to it, and pair with the address shown on the PC. |
| Items arrive late, or no notifications while the phone sleeps | Battery optimization stops background sync, or notifications are off | In Linq's Settings on the phone, open **Battery optimization** and set Linq to "Unrestricted" or "Not optimized". Allow notifications. |
| "Wrong PIN" or "The PIN has expired" | The PIN was mistyped, is older than 2 minutes, or was already used | Tap **Start pairing** on the PC again and enter the new PIN. After five wrong PINs, wait 60 seconds. |
| Windows says "An Application Control policy has blocked this file" | Smart App Control (On) or a company policy blocks the unsigned installer | See [Install on Windows](#install-on-windows). Otherwise build and run from source. |
| "Server could not start: No free port..." | Ports 48721 to 48741 are all used by other programs | Close the program using them, then restart Linq. |
| Android says "App not installed" when updating | The installed APK was signed with a different key (for example a debug build) | Uninstall Linq from the phone, then install the new APK (items on the phone are lost). |

**Logs:** the PC writes `%APPDATA%\Linq\logs\linq.log` (rotating, at most 5 files of 1 MB). Logs contain ids, types,
sizes and states only, never clipboard contents, PINs or tokens.

## Building from source

**Prerequisites:** Windows, a JDK to launch Gradle (Gradle runs its daemon on JDK 21, Azul Zulu, as set in
`gradle/gradle-daemon-jvm.properties`), and the Android SDK (path in `local.properties`). Android Studio provides the
SDK and a JDK.

```powershell
.\gradlew.bat :shared:jvmTest                    # JVM tests (shared and desktop logic)
.\gradlew.bat :shared:allTests                   # plus the Android host tests
.\gradlew.bat :desktopApp:build
.\gradlew.bat :androidApp:assembleDebug          # debug APK (run it from Android Studio)
.\gradlew.bat :androidApp:lintDebug
.\gradlew.bat :desktopApp:run                    # run the desktop app (debug menu included)
.\gradlew.bat :desktopApp:run --args="--minimized"
```

Release builds:

```powershell
.\gradlew.bat :androidApp:assembleRelease        # minified APK; release key if configured, else debug key with a warning
.\gradlew.bat :androidApp:verifyReleaseKeepRules # checks R8 kept the classes used by reflection and JNI
.\gradlew.bat :desktopApp:packageReleaseExe      # desktopApp\build\compose\binaries\main-release\exe\
.\gradlew.bat :desktopApp:packageReleaseMsi      # desktopApp\build\compose\binaries\main-release\msi\
```

The Windows installers need the WiX Toolset 3, which the Compose Gradle plugin downloads on the first packaging run
(internet needed once). In PowerShell, quote `-P` arguments that contain a dot, for example
`.\gradlew.bat :shared:jvmTest --tests *JmdnsLoopbackTest "-Plinq.mdns.tests=true"`.

**Project layout**

```text
Linq/
├── shared/            Kotlin Multiplatform code
│   └── src/
│       ├── commonMain/    UI (Compose), sync engine, Room database, protocol
│       ├── androidMain/   Android platform code
│       └── jvmMain/       Windows: Ktor server, clipboard watcher, tray helpers, mDNS, autostart
├── androidApp/        Android app shell (activities, foreground service, share target)
├── desktopApp/        Windows app shell (window, tray, installer packaging)
├── docs/              Protocol, QA checklist, releasing, code signing policy
└── .github/workflows/ CI and release workflows
```

Protocol details: [docs/PROTOCOL.md](docs/PROTOCOL.md). Releases are built by GitHub Actions when a version tag is
pushed; see [docs/RELEASING.md](docs/RELEASING.md). The manual test checklist is [docs/QA.md](docs/QA.md).

## Privacy and security

- Linq has no cloud servers, accounts, analytics or telemetry. It sends data only to your own paired device over the
  local network, and only when you copy, share, type or add something.
- The only other network request Linq ever makes is the optional update check: one anonymous request to the public
  GitHub API (`api.github.com/repos/VISP06/Linq/releases/latest`), only when you tap **Check for updates** in Settings,
  or at most once a day at start if you turn on automatic checks (off by default). It sends no personal data: no
  account, device id, pairing token or item, only the app version in the User-Agent. Linq never downloads or installs
  an update itself; **Get latest release** opens the file in your browser.
- What gets code-signed, by whom, and how to verify a download: [code signing policy](docs/CODE_SIGNING_POLICY.md).
- Found a vulnerability? Please report it privately as described in [SECURITY.md](SECURITY.md).

## Contributing

Issues and pull requests are welcome. Please open an issue first for larger changes. For security problems use
[SECURITY.md](SECURITY.md) instead of a public issue.

## License

[MIT](LICENSE). Bundled font (Geist Mono, SIL OFL 1.1) and third-party libraries: [docs/THIRD_PARTY_NOTICES.md](docs/THIRD_PARTY_NOTICES.md).

---

Free code signing provided by SignPath.io, certificate by SignPath Foundation.
