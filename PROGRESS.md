# Progress

## Milestones
- [x] M0 Foundation (2026-12-05)
- [ ] M1 Data layer
- [ ] M2 Feed UI with local data
- [ ] M3 Desktop server + pairing backend
- [ ] M4 Android pairing + connection
- [ ] M5 Text/link sync E2E
- [ ] M6 Share menu + background service
- [ ] M7 Desktop clipboard + tray
- [ ] M8 Images/screenshots
- [ ] M9 Files/PDFs
- [ ] M10 mDNS discovery + resilience
- [ ] M11 History + rollover + cleanup
- [ ] M12 Autostart, settings, QR
- [ ] M13 Hardening
- [ ] M14 Packaging/release

## Verified commands
```powershell
.\gradlew.bat :shared:jvmTest
.\gradlew.bat :shared:allTests          # includes jvmTest and the Android host test
.\gradlew.bat :desktopApp:build
.\gradlew.bat :androidApp:assembleDebug
```
All four pass at the end of M0 with no compiler warnings.

## Decisions
- M0: Directory was not a git repository, so ran `git init` locally (needed for the per-milestone commit).
- M0: Dependency versions (latest stable at the time): Ktor 3.6.2, kotlinx-serialization 1.13.0, Room 2.8.5, KSP 2.3.15, DataStore 1.3.0, sqlite-bundled 2.7.1, JmDNS 3.6.5, ZXing core 3.5.4, play-services-code-scanner 16.1.0. `sqlite-bundled` 2.8.0 is alpha only, so 2.7.1 is used.
- M0: Existing `material3 = 1.12.0-alpha03` from the template is kept (no downgrade).
- M0: `play-services-code-scanner` and `kotlinx-coroutines-test` are in the catalog. The scanner is not wired yet, because it belongs in `:androidApp` and is first used in M12.
- M0: Ktor client uses OkHttp in `androidMain` and CIO in `jvmMain`. Ktor server, JmDNS and ZXing are in `jvmMain` only.
- M0: Room plugin schema directory is `shared/schemas`. KSP runs for `kspJvm` and `kspAndroid`. No `@Database` exists until M1.
- M0: Removed `compose-components-resources` and the template `composeResources`. Strings live in `ui/Strings.kt` instead.
- M0: Dynamic color (Android 12+) is deferred to M2/M12. M0 theme is static Material 3 light/dark following the system.
- M0: `core/` contains `AppResult`, `AppDispatchers`, `Clock`, `Logger` and `Constants`. Empty layout packages are kept with `.gitkeep`.
- M0: Template placeholder tests in `jvmTest` and `androidHostTest` are kept so those tasks run. Added `AppResultTest` and `ClockTest` in `commonTest`.

## Manual checks for the human
M0:
1. `.\gradlew.bat :desktopApp:run` shows a window titled "Linq" with centered "Linq" text.
2. Switch Windows between light and dark mode and relaunch. The background and text colors should follow.
3. Run `androidApp` on the emulator from Android Studio. It shows the same centered "Linq" text, themed light/dark with the system.

## Known issues
- M0: `desktopApp` `targetFormats` still lists Dmg/Msi/Deb from the template. Trim to Windows formats in M14.

