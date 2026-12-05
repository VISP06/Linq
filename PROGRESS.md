# Progress

## Milestones
- [x] M0 Foundation (2026-12-05)
- [x] M1 Data layer (2026-12-05)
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
All four pass at the end of M0 and M1 with no compiler warnings. At the end of M1: 55 JVM tests and 23 Android host tests (the `commonTest` ones) pass.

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

- M1: Room 2.8.5 with KSP 2.3.15 works with Kotlin 2.4.21. KSP is wired as `kspJvm` and `kspAndroid` only. `kspCommonMainMetadata` was not needed, since the generated `LinqDatabaseConstructor` actuals compile on both targets. Schema `shared/schemas/com.vishruth.linq.data.LinqDatabase/1.json` is committed.
- M1: Added the compiler flag `-Xexpect-actual-classes` in `shared/build.gradle.kts`. Room's `expect object LinqDatabaseConstructor` and its generated actual otherwise raise the Beta warning. This is the documented fix, not a lint suppression.
- M1: Added `kotlinx-io-core` 0.9.3 (no stable 1.0 exists; Ktor already depends on it). It provides a multiplatform `Source`, `SystemFileSystem` and `atomicMove`, so `LocalFileStore` is written once in `commonMain`. Only thumbnail decoding is expect/actual (`createThumbnail`: ImageIO on JVM, BitmapFactory with `inSampleSize` on Android).
- M1: `FileStore` is an interface in `commonMain` with one implementation, `LocalFileStore(rootDir, dispatchers, maxFileBytes)`. The platform roots come from `DesktopData` (jvmMain: `%APPDATA%\Linq\files`) and `AndroidData` (androidMain: `filesDir/linq`). Fakes are easy to write for tests.
- M1: Files are stored as `<id>/<sanitized name>`. `id` must match `[A-Za-z0-9_-]{1,64}`. Temp files go in `<root>/.tmp` (same volume, so the move is atomic) and are excluded from `totalSize()`.
- M1: `thumbnailFor` returns PNG bytes (max 512 px by default) and does not cache them. Caching or generating on write is left to M8.
- M1: Time zones: kotlinx-datetime would need core library desugaring on Android (minSdk 24), so day boundaries use `expect fun startOfDayMillis(epochMillis, zoneId, dayOffset)` with `java.util.Calendar` on both platforms. `ItemRepository` takes a `zoneId` provider (default: system zone, re-read on every call) and a `Clock`.
- M1: `ItemRepository.observeToday()` uses the injected `Clock` from the constructor and computes the day range when called. Midnight rollover without restart is M11. `observeByDay(anyTimeOfDayMillis)` takes any instant in the wanted local day.
- M1: `itemsSince(cursor)` means `createdAt > cursor`, because `Item` has no `updatedAt` in PRD 3.2. `deleteOlderThan(days)` uses `createdAt < now - days * 24h`.
- M1: Enums are stored as their names (strings) in `ItemEntity`, with explicit mappers, so the schema does not depend on Room enum conversion.
- M1: `Dispatchers.IO` is used for `AppDispatchers.io` and Room `setQueryCoroutineContext`. This replaces the `Dispatchers.Default` placeholder from M0.
- M1: DataStore uses `datastore-preferences-core` with `createWithPath` (okio comes in transitively). Files: `settings.preferences_pb` in `%APPDATA%\Linq` and in Android `filesDir`. `PairingInfo.toString()` omits the token.
- M1: Device name defaults: `COMPUTERNAME` on desktop, `Build.MODEL` on Android (`platform/DeviceInfo`).

## Manual checks for the human
M0:
1. `.\gradlew.bat :desktopApp:run` shows a window titled "Linq" with centered "Linq" text.
2. Switch Windows between light and dark mode and relaunch. The background and text colors should follow.
3. Run `androidApp` on the emulator from Android Studio. It shows the same centered "Linq" text, themed light/dark with the system.

M1: There is no UI or app wiring yet, so nothing new is visible. Optional: run `.\gradlew.bat :shared:jvmTest` and open `shared\build\reports\tests\jvmTest\index.html`. The Android `AndroidData` factories and `createThumbnail` for Android compile but have no automated test. They are exercised from M2 on the emulator.

## Known issues
- M0: `desktopApp` `targetFormats` still lists Dmg/Msi/Deb from the template. Trim to Windows formats in M14.
- M1: Android createThumbnail and AndroidData are not covered by automated tests (no instrumented tests yet). First real use is in M2/M8.
- M1: Stale files in <root>/.tmp after a crash are not cleaned at startup. Planned for M13 (crash-safe writes).
- M1: Path validation is lexical (no symlink resolution). Symlinks cannot be created through the app, so this is accepted. Revisit in M13.

