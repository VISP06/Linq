# Progress

## Milestones
- [x] M0 Foundation (2026-12-05)
- [x] M1 Data layer (2026-12-05)
- [x] M2 Feed UI with local data (2026-12-05)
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
All four pass at the end of M0, M1 and M2 with no compiler warnings. At the end of M2: 90 JVM tests pass (`:shared:allTests` also runs the `commonTest` ones on the Android host).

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

- M2: Icons: `material-icons-extended` is frozen at 1.7.3 for Compose Multiplatform and `material-icons-core` lacks Laptop/History/Copy/File. So the 15 icons Linq needs are drawn as `ImageVector`s from Material path data in `ui/icons/LinqIcons.kt`. No icon dependency.
- M2: Re-added `compose-components-resources` (removed in M0) only for `decodeToImageBitmap`, which turns thumbnail PNG bytes into an `ImageBitmap` on both platforms. No Compose resources are defined.
- M2: `ItemRepository` is now an interface (for fakes in ViewModel tests). `RoomItemRepository` is the implementation. New methods: `removeRow` (row only, returns the item), `purgeFile`, `deleteAll`. They back undo-delete and the debug "Clear all".
- M2: `observeToday()` takes no argument: the `Clock` is injected into the repository constructor, as in M1.
- M2: `ClipboardManager` and `UriOpener` are interfaces in `platform/` with Android and desktop implementations injected by the app shell (allowed by AGENTS section 4). `SystemBackHandler` is `expect/actual` (Android `BackHandler`, desktop no-op).
- M2: `AppContainer` (package `app`) is built by `AndroidAppContainer.create(context, debugTools)` from `LinqApplication.onCreate` and by `DesktopAppContainer.create(debugTools)` from `main()`. It has `debugTools`, `sendOnEnter` and `localSource` flags set by the shell. It is passed to `App(container)`. No statics.
- M2: Debug tools flag: Android uses `FLAG_DEBUGGABLE` of the installed app (no BuildConfig needed). Desktop uses the `linq.debug` system property, which `desktopApp/build.gradle.kts` sets for Gradle `JavaExec` tasks (so `:desktopApp:run` only). Packaged apps never have it.
- M2: ViewModels use `androidx.lifecycle.ViewModel` with `viewModelScope` (KMP), created with `viewModel { }`. Tests use `Dispatchers.setMain`. `TodayUiState` is a `MutableStateFlow` updated synchronously (not `combine`/`stateIn`), so the text field cursor does not jump. The item list is a separate collector on `observeToday()` filtered by the selected `FeedFilter`.
- M2: Delete: the row is removed at once, the file is purged after a 5 s undo window (`UNDO_WINDOW_MILLIS`). Undo re-inserts the same item (same id and `createdAt`). If the ViewModel is cleared inside the window, pending files are purged at once via the container scope.
- M2: Navigation: `AppViewModel` holds a sealed `Screen` (Today, History, Settings). Any other screen goes back to Today. Android back uses `SystemBackHandler`. Escape on desktop is handled by a focusable root `Box` with `onPreviewKeyEvent`. No navigation library.
- M2: The 720 dp max content width is applied on every platform (it only matters on wide windows and tablets), not just desktop.
- M2: Theme: added the missing M3 tokens (`secondaryContainer`, `tertiary*`, `surfaceVariant`, `surfaceContainer*`, `outline*`) to both color schemes so cards do not fall back to default purple tones. Phone badge uses `secondaryContainer`, Laptop badge uses `tertiaryContainer`.
- M2: Relative time (`formatRelativeTime`) and file size (`formatFileSize`, 1024-based, one decimal) are pure functions in `ui/format`. Relative time shows days after 24 h, which History (M11) can reuse.
- M2: Sample items are saved with `SyncStatus.SYNCED` so M5 sync never sends them. The sample PNG is generated by a small pure-Kotlin encoder (`debug/PngEncoder`, uncompressed deflate).
- M2: "Coming in M8/M9" is shown as a caption next to disabled buttons (no tooltip API dependency).
## Manual checks for the human
M0:
1. `.\gradlew.bat :desktopApp:run` shows a window titled "Linq" with centered "Linq" text.
2. Switch Windows between light and dark mode and relaunch. The background and text colors should follow.
3. Run `androidApp` on the emulator from Android Studio. It shows the same centered "Linq" text, themed light/dark with the system.

M1: There is no UI or app wiring yet, so nothing new is visible. Optional: run `.\gradlew.bat :shared:jvmTest` and open `shared\build\reports\tests\jvmTest\index.html`. The Android `AndroidData` factories and `createThumbnail` for Android compile but have no automated test. They are exercised from M2 on the emulator.

M2 (Desktop, run `.\gradlew.bat :desktopApp:run`; the debug menu is only on in this mode):
1. Window title is "Linq", opens about 520x760, and cannot be resized below about 420x600. Resize to the minimum: the top bar (title, chip, 3 icons) and input bar must stay fully visible. Widen the window past 720 dp: content stays centered.
2. Top bar shows an "Offline" chip, History and Settings icons, and a three-dot menu. Choose "Add sample items": five cards appear (text, link, long text, image with a gradient thumbnail, "Quarterly report.pdf" with "25 B"). Phone and Laptop badges alternate and times read "just now", "1 min ago", and so on.
3. Filter chips: Phone shows 3 items, Laptop shows 2, All shows 5.
4. Long text card shows 6 lines and "Show more". Click it, then "Show less". Link card has Open (opens the default browser) and Copy. Copy shows a "Copied" snackbar, and Ctrl+V in Notepad pastes the text.
5. Image and file cards have disabled buttons with "Coming in M8" / "Coming in M9".
6. Type text in the bottom field: Enter sends, Shift+Enter adds a new line. A pasted `https://example.com` becomes a link card. Blank input does nothing.
7. Delete a card: it disappears, a "Deleted" snackbar with Undo shows. Undo brings it back in the same position. Delete the file card and wait over 5 s: it cannot be undone any more.
8. Close the window and run it again: all items are still there. History and Settings icons open placeholder screens. The back arrow and the Escape key return to Today.
9. Menu, "Clear all" empties the feed and shows the empty state ("Nothing yet...").
10. Data lives in `%APPDATA%\Linq` (`linq.db`, `files\`, `settings.preferences_pb`).

M2 (Android emulator, run the `androidApp` debug build from Android Studio):
1. Same checks 2 to 9 as above (Enter adds a new line on Android, the send button sends).
2. Edge-to-edge: the top bar sits below the status bar, the input bar above the navigation bar.
3. Tap the input field: the keyboard opens and the input bar stays visible just above it. Type several lines (field grows to 4 lines, then scrolls).
4. Rotate the emulator (landscape and back): the typed text, filter and scroll position survive, the input bar stays visible with the keyboard open.
5. System back on History or Settings returns to Today. Back on Today leaves the app.
6. Kill the app from recents and reopen it: items persist.
7. Open on a link card opens Chrome.
## Known issues
- M0: `desktopApp` `targetFormats` still lists Dmg/Msi/Deb from the template. Trim to Windows formats in M14.
- M1: Android createThumbnail and AndroidData are not covered by automated tests (no instrumented tests yet). First real use is in M2/M8.
- M1: Stale files in <root>/.tmp after a crash are not cleaned at startup. Planned for M13 (crash-safe writes).
- M1: Path validation is lexical (no symlink resolution). Symlinks cannot be created through the app, so this is accepted. Revisit in M13.
- M2: I could not look at the UI. The only runtime check was a 60 s desktop start with no exception. Visual details (spacing, hand-drawn icon shapes, `TextOverflow.MiddleEllipsis`, IME insets on Android) need the manual checks above. Report anything that looks off.
- M2: If the process is killed (not a normal close) inside the 5 s undo window, the deleted item's file stays on disk without a row. Orphan sweep belongs to M11/M13.
- M2: Escape on desktop works while the History/Settings screen has keyboard focus (focus is requested when the screen opens). Clicking on a non-focusable area may drop focus until the next Tab or click on the back button.
- M2: `ThumbnailLoader` keeps 64 decoded thumbnails in memory and regenerates them from the file otherwise. Thumbnails are not written to disk (M8 may add that).
- M2: The connection chip is static ("Offline"). Real state arrives in M4/M5. The `ConnectionState` enum (`CONNECTED`, `SEARCHING`, `OFFLINE`, `QUEUED`) is ready.
- M2: Running the desktop app creates `%APPDATA%\Linq` (the app's data directory) on the dev machine.
