# Progress

## Milestones
- [x] M0 Foundation (2026-12-05)
- [x] M1 Data layer (2026-12-05)
- [x] M2 Feed UI with local data (2026-12-05)
- [x] M3 Desktop server + pairing backend (2026-12-05)
- [x] M4 Android pairing + connection (2026-12-05)
- [x] M5 Text/link sync E2E (2026-12-05)
- [x] M6 Share menu + background service (2026-12-05)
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
All four pass at the end of M0 to M6 with no compiler warnings. At the end of M6: 289 JVM tests and 139 Android host tests pass.

Android lint (not a required check, run in M6): `.\gradlew.bat :androidApp:lintDebug`. No errors. Remaining warnings: `InsecureBaseConfiguration` (intentional cleartext, see M4), `DataExtractionRules` hint for pre-12 `fullBackupContent` (moot: `allowBackup="false"`), template launcher icon (`MonochromeLauncherIcon`, `ObsoleteSdkInt` for `drawable-v24`, M14) and newer-version notices.

Merged Android manifest (checked after `:androidApp:assembleDebug`): `androidApp\build\intermediates\merged_manifest\debug\processDebugMainManifest\AndroidManifest.xml`.

Smoke run of the desktop app (allowed from M3 on, time-boxed, always killed): `Start-Process .\gradlew.bat :desktopApp:run` hidden, poll `http://127.0.0.1:48721/api/v1/health` for up to 60 s, then stop the `com.vishruth.linq.MainKt` java process and the Gradle wrapper.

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
- M3: AGENTS.md amendment from the human (M3 on): a time-boxed background smoke run of the desktop app is allowed (start, exercise with `Invoke-RestMethod`, always kill, confirm it is gone).
- M3: PRD 3.2, 3.3 and 3.5 were updated as instructed: the sync cursor is a server-assigned `syncSeq`, not `createdAt`; deletes are tombstones (`deletedAt`); `GET /items?afterSeq=` returns tombstones too; WS events carry `syncSeq`. Details are in `docs/PROTOCOL.md`.
- M3: Room schema v2 uses `AutoMigration(from = 1, to = 2)`. It works on KMP with Room 2.8.5 because both versions only add nullable columns, a new index and a new table. `MigrationTest` creates a real v1 file with the v1 SQL (copied from `schemas/.../1.json`), opens it with the v2 database and checks rows survive. Desktop numbering of old rows is a separate `backfillSeq()` that runs at startup (`SeqBackfillService`) in `createdAt` order, because an AutoMigration cannot run custom SQL and the phone must not number its rows. Schema `2.json` is committed.
- M3: `nextSeq` atomicity: `syncSeq` is assigned inside the same SQL statement as the write (`INSERT ... VALUES (..., (SELECT COALESCE(MAX(syncSeq),0)+1 FROM items), ...)` and the matching `UPDATE` for tombstones). SQLite serializes writers, so concurrent writes cannot get the same number. `nextSeq()` itself is a read for callers that only need to know the next value. A concurrency test runs 50 parallel inserts and 10 parallel deletes on `Dispatchers.Default`.
- M3: `RoomItemRepository(assignsSeq = true)` on the desktop, `false` on the phone. The desktop numbers local creates and deletes, and also remote items and remote tombstones it applies (it is the authority). The phone only stores numbers that come from the server.
- M3: `applyRemote` rules: unknown id: insert as `SYNCED`. Existing tombstone: unchanged, except the phone accepts a server tombstone's `syncSeq` and marks its pending deletion `SYNCED`. Live row plus incoming tombstone: tombstone wins (file deleted). Live row plus live copy: on the phone this is the server acknowledging the item (store `syncSeq`, mark `SYNCED`); otherwise unchanged. Tombstones never keep content.
- M3: Removed `ItemRepository.itemsSince(createdAt)`, `removeRow` and `purgeFile` (replaced by `itemsAfterSeq` and soft delete). `deleteAll` now tombstones every live item (debug "Clear all").
- M3: Undo: the ViewModel hides the item for 5 s; only then does it call `repository.delete` (tombstone and file). Undo cancels the timer. If the ViewModel is cleared inside the window, pending deletes run at once on the container scope.
- M3: Cleanup: `deleteOlderThan(days)` purges live items by `createdAt` and tombstones by `deletedAt` (so a recent deletion of an old item still propagates for 7 days).
- M3: New table `paired_devices` (`deviceId` PK, `deviceName`, `tokenHash` = SHA-256 hex, `pairedAt`, `lastSeenAt`). `PairedDeviceRepository.pair` upserts by device id, so re-pairing replaces the token hash.
- M3: Ktor plugins added to the catalog: `ktor-server-auth` (bearer provider) and `ktor-server-status-pages`. No other new libraries. Rate limiting on `/pair` is a small in-house fixed-window `RateLimiter` (20 requests/minute per source IP) instead of the `ktor-server-rate-limit` plugin, so it uses the injected `Clock` and is testable.
- M3: The 1 MB JSON limit is enforced by `receiveLimitedJson`: it checks `Content-Length` and also stops reading after 1 MB + 1 byte, so a body without a length header cannot exceed it either.
- M3: HTTP statuses: `wrong_pin` 403, `pin_expired` 410, `locked_out` 429 (+ `Retry-After`), `rate_limited` 429, `unauthorized` 401, `forbidden_network` 403, `payload_too_large` 413, `bad_request` 400. Extra codes `not_found`, `internal_error` and `rate_limited` were added for completeness. `StatusPages` maps every exception to `internal_error` and logs only the exception class.
- M3: "No active PIN" is reported as `pin_expired` (the phone shows "PIN expired, start pairing again" either way). An expired PIN does not count as a failed attempt.
- M3: Lockout is global (not per IP) as specified. When it starts, the shown PIN is discarded, so the desktop must start pairing again after 60 s.
- M3: Token check: the presented token is hashed and compared with every stored hash using `MessageDigest.isEqual` (no early exit, no lookup by hash). Tokens over 512 characters are rejected before hashing. `lastSeenAt` is written at most once a minute per device (in-memory throttle).
- M3: `isPrivateAddress` parses IPv4 by hand and IPv6 with `InetAddress.getByName` only for literals containing `:` (never a DNS lookup). IPv6 private = `::1`, `fe80::/10`, `fc00::/7`; IPv4-mapped IPv6 is checked as IPv4. `NetworkGuard` is an application plugin that runs before routing, so it also covers unknown routes.
- M3: `ServerController` tries the saved port, then 48721..48741, and saves the bound port. Ktor `start(wait = false)` is called on a separate thread: calling it from a coroutine made the engine's coroutines children of the caller, which hung `runBlocking` tests and would tie the server to the caller's scope.
- M3: Startup: `AppContainer.start()` runs `services` in order on the container scope (`SeqBackfillService`, then `ServerController`); `close()` stops them. `main()` calls `start()` before showing the window and `close()` on window close.
- M3: `PairingController` (commonMain, `net`) is implemented by `DesktopPairingController` (jvmMain). Android passes no controller and Settings then shows "Pairing is done from Linq on your computer" (M4 replaces this with the phone pairing screen).
- M3: Address list: IPv4 of interfaces that are up, non-loopback, non-virtual and whose name/description does not contain a VPN/VM hint (Hyper-V, vEthernet, WSL, Docker, VirtualBox, VMware, Tailscale, ZeroTier, WireGuard, OpenVPN, TAP, ...). Sorted 192.168.* first, then 10.*, then 172.16/12. Settings also shows the emulator hint `10.0.2.2:<port>`.
- M3: `Constants.APP_VERSION = "0.1.0"` is reported by `/health` (single place to bump; M14 can wire it to the Gradle version).
- M4: Cleartext HTTP on Android: `androidApp/src/main/res/xml/network_security_config.xml` sets `<base-config cleartextTrafficPermitted="true">` for the whole app. Android can only allow cleartext per domain name, not per IP range, and the laptop is reached by an IP the user types. The app only talks to the paired laptop on the LAN, every request carries the pairing token, and the server rejects non-private sources. TLS with certificate pinning is stretch goal S1. Verified in the merged manifest (`android:networkSecurityConfig`).
- M4: Permissions: `INTERNET` (used now) and `ACCESS_NETWORK_STATE` (requested by the human for M4; it is first used by the network-change callback in M10).
- M4: `android:allowBackup` changed to `false`: the DataStore file holds the pairing token, and Android auto-backup would copy it to the user's cloud backup (AGENTS: nothing leaves the LAN, no secrets in backups).
- M4: `AppError` changed from a `data class` to an `open class` (with value `equals`) so that `net.client.ApiError` can extend it. Results stay `AppResult<T>`; `AppResult.apiErrorOrNull()` gives the typed `ApiError`. `ApiError` messages are fixed codes, safe to log.
- M4: `ApiError` has the requested cases; `RateLimited` also carries `retryAfterSeconds?`. Mapping: protocol codes as in `docs/PROTOCOL.md`; other known codes (`forbidden_network`, `payload_too_large`, `bad_request`, `internal_error`, ...) become `Server(code)`; an error status without a JSON body is `NotLinq` (except a bare 401, which is `Unauthorized`); a 2xx with a body that does not parse is `Unknown` (`NotLinq` for `/health`). Timeouts (`HttpRequestTimeoutException`, `ConnectTimeoutException`, `SocketTimeoutException`) map to `Timeout`, other `IOException`s to `Unreachable`.
- M4: `LinqApiClient(address, httpClient, tokenProvider)` encodes and decodes JSON itself (with `ApiJson`), so it works with any `HttpClient` (MockEngine, the `testApplication` client, the real one). The real client comes from `linqHttpClient(engine)`: `expectSuccess = false`, no redirects, `HttpTimeout` connect 4 s / request 8 s. `expect fun platformHttpEngine()`: OkHttp on Android, CIO on JVM. Added `ktor-client-mock` (commonTest only).
- M4: Address parsing (`ServerAddressParser`) accepts IPv4 and host names, an optional `http://`, an optional `:port` (wins over the port field) and a trailing `/`. It rejects `https://` (the server is plain HTTP), paths, user info, IPv6 literals and IPv4 with leading zeros. Host names are lowercased.
- M4: `PairingRepository` (commonMain, `data`) with `DefaultPairingRepository`. `unpair()` calls `DELETE /pair` and ignores the result, then always clears. `onRevoked(token)` only clears if the stored token is still the one that got the 401 (so an old check cannot wipe a new pairing) and raises an in-memory `revokedNotice`.
- M4: `ConnectionStatus` interface (`net`) on `AppContainer.connection`. Phone: `ConnectionMonitor` (commonMain, `net.client`, also an `AppService`) runs `GET /me` while foreground and paired: immediately, then every 15 s when connected, every 5 s when offline; 401 means revoked. Foreground is reported by `App()` through `LifecycleResumeEffect` (resume = check now, pause = stop). Desktop: `ServerConnectionStatus` maps the server state (Running = Connected, Starting = Searching, Stopped/Failed = Offline), because the laptop is the server.
- M4: `AppRole { PHONE, LAPTOP }` replaces `AppContainer.localSource` as the constructor input (`localSource` is now derived from the role). `AppViewModel(role, pairingState)` gates the phone: `Starting` (blank, until the pairing state is read) then `Pairing` when unpaired; the laptop never sees `Pairing`. Successful pairing goes to Today with a one-time `notice` snackbar "Paired with <laptop>".
- M4: Pairing screen: the emulator chip shows when `debugTools` (debuggable build) or `AndroidEmulatorDetector` says emulator (`Build.FINGERPRINT`/`PRODUCT`/`HARDWARE` checks). The PIN field stores digits only and shows them as `123 456` with a `VisualTransformation`. Last host and port are saved (`SettingsStore.lastServerInput`) when Test connection or Pair is pressed, never the PIN.
- M4: Phone Settings: paired laptop name, address, live connection chip, "Unpair this phone" (confirmation dialog), device name (non-blank, max 40, saved with a Save button). The name is sent to the laptop the next time the phone pairs (there is no rename endpoint).
- M5: The PRD and `docs/PROTOCOL.md` describe the sync design given by the human: the phone cursor only moves on received data (pull pages, events), never on its own POST ack; connect order is WS open, pull pages, push pending, live events.
- M5: Room schema v3 adds `localOnly` (`@ColumnInfo(defaultValue = "0")`, `AutoMigration(2, 3)`). Local-only rows are excluded from sequence numbering, backfill, `itemsAfterSeq`, the pending list and therefore the event stream. Debug samples set it (instead of only `SYNCED`). `MigrationTest` now migrates v1 through v3.
- M5: Routes: `POST /items` validates type (TEXT/LINK, else `unsupported_type`), UUID id, non-blank text <= 1 MB (`payload_too_large`), `createdAt >= 0` (more than 1 day in the future is clamped to now). The server re-detects links and forces `source = PHONE` (only phones POST). Body limit for this route is 2 MB + 64 KB (`Constants.MAX_ITEM_JSON_BYTES`) so a full 1 MB text fits after JSON escaping. Ids are stored lowercased. `DELETE` and `POST` both answer `PostItemResponse {id, syncSeq}`.
- M5: WS: Ktor server WebSockets (ping 15 s, timeout 30 s, max frame 2 MB). Each session sends from a per-session coroutine driven by `observeLatestSeq()` (Room flow, conflated), paging `itemsAfterSeq` in order. A send that takes over 10 s closes the session (slow client). `WsEvent`/`WsClientMessage` are sealed `@Serializable` types tagged by `"type"`.
- M5: Unpairing (desktop "Unpair" or the phone's `DELETE /pair`) also closes that phone's open sockets through `ConnectedPhones.revoke`, so a revoked phone notices at once (reconnect, then `401`).
- M5: `X-Linq-Device-Name` on the upgrade renames the paired device (1 to 40 characters, no control characters). This closes the M4 follow-up.
- M5: `SyncEngine` (commonMain `net.client`) replaces `ConnectionMonitor` (deleted with its tests). It implements `ConnectionStatus` (now with `kick()`) and `AppService`, and watches the pairing state itself, so it runs only while paired and stops on unpair. It takes a `SyncSettings` interface (implemented by `SettingsStore`) for the cursor and device name. No clock is needed: all timing is coroutine `delay`, tested with virtual time.
- M5: The engine pulls before it reads live events; events that arrive during the pull wait in the socket. This keeps the persisted cursor gap-free (an event cannot push the cursor past items that are still being pulled).
- M5: Deviation from the brief, on purpose: a pending tombstone without a `syncSeq` is **not purged**. It is marked SYNCED and kept as a tombstone, so if the server turns out to have the item after all (POST reached the server but the answer was lost), a later echo cannot resurrect it. Instead `applyRemote` gives that tombstone the server's sequence and marks it PENDING, so the DELETE is sent. It is still never sent while the server does not know the item (test: "created and deleted offline is never sent"). The 7-day cleanup purges it.
- M5: `ItemRepository.acknowledge(id, syncSeq)` stores the POST ack: a live item becomes SYNCED; if it was deleted locally in the meantime the tombstone stays PENDING, so the DELETE still goes out. `markPending` backs the Retry action. `observePending`/`observeLatestSeq` are new Room flows.
- M5: The phone applies only TEXT and LINK items (and all tombstones) from the laptop for now; other types are ignored until M8/M9. The laptop cannot create images or files yet, so nothing is lost.
- M5: Desktop quick input stores items as SYNCED (the laptop is the authority; they reach phones through the event stream). Sync markers (clock = pending, error + Retry = failed) are shown only on the phone.
- M5: Desktop chip: Connected when at least one phone has the event socket open, "Waiting for phone" (the `SEARCHING` state with a laptop string) while the server runs without phones, Offline if the server is down. Phone chip strings: Connected, Connecting, Offline, Queued. Settings lists "Online now" for connected phones.
- M5: Android: `AndroidAppContainer` builds the `SyncEngine` and an `AndroidNetworkWatcher` (`registerDefaultNetworkCallback`, calls `kick()` on network available; uses `ACCESS_NETWORK_STATE`). Activity resume calls `setForeground(true)`, which kicks. The engine keeps syncing while the process is alive, including in the background (the foreground service is M6).
- M5: Client WebSockets: `ktor-client-websockets` with a 15 s ping (`pingIntervalMillis`) and 2 MB frames in `linqHttpClient`. A refused upgrade is classified with a `/me` call (401 = revoked).
- M5: Scenario 10 (backoff sequence and reset) is tested in `SyncEngineTest` with the fake API and virtual time (exact delays 1, 2, 4, 8, 16, 30, 30 s and reset to 1 s after a successful connect), not in the end-to-end test, which uses real time with a 20 ms to 200 ms backoff.
- M6: Android docs checked (developer.android.com, at the time of M6):
  - Foreground service types: `specialUse` needs `FOREGROUND_SERVICE_SPECIAL_USE`, has no runtime prerequisites, and must declare `<property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE">` (reviewed by Play). Chosen over `dataSync`, which since Android 15 may run only 6 h per 24 h (`onTimeout`) and may not be started from BOOT_COMPLETED.
  - Boot: Android 15 forbids BOOT_COMPLETED receivers to start `dataSync`, `camera`, `mediaPlayback`, `phoneCall`, `mediaProjection` and `microphone` services. `specialUse` is not on the list, and BOOT_COMPLETED is a listed exemption from the background-start restriction, so the boot receiver may start `SyncService`.
  - Background starts (Android 12+): `startForegroundService` from the background throws `ForegroundServiceStartNotAllowedException` (a subclass of `IllegalStateException`) unless an exemption applies (visible activity, notification action, boot, battery optimization off, ...).
  - Notification trampolines (Android 12+): activities may not be started from a service or receiver launched by a notification tap or action. Copy and Open use `PendingIntent.getActivity` directly.
  - POST_NOTIFICATIONS (Android 13+): ask in context after a user action; only show a rationale when `shouldShowRequestPermissionRationale`. Foreground services keep running without the permission (their notification is then only in the task manager).
  - Android 17 (target 37) behavior changes list nothing new for foreground services or notifications (only background audio hardening, which Linq does not use).
- M6: Permissions added: `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`. The battery screen (`ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS`) needs no permission; the exemption is never requested by the app.
- M6: Android shell code lives in `:androidApp` (`share/ShareReceiverActivity`, `CopyActivity`, `sync/SyncService`, `sync/SyncServiceController`, `sync/BootReceiver`, `notify/*`, `AppVisibility`). Pure logic is in `:shared` commonMain so JVM tests cover it: `platform/share/ShareIntentParser`, `platform/notify/NotificationPlanner`. `AndroidAppContainer.create` now returns `AndroidAppGraph(container, sync)` because the shell needs the `SyncEngine` itself (`incoming`, `start`).
- M6: Service start policy (`SyncServiceController`): the service runs only while paired. It is started when a Linq activity becomes visible (`AppVisibility`, a started-activity counter), when the pairing becomes Paired while an activity is visible, and from the boot receiver. It is never started just because the process started (for example for a boot broadcast with "Start when phone boots" off). A refused start is logged without details and retried on the next visible activity. Unpair stops it; the service also stops itself when it sees the pairing disappear. The engine stays owned by the container and idles by itself when unpaired. `START_STICKY`; if Android restarts the service in the background and refuses `startForeground`, the service stops itself.
- M6: Share target: a translucent activity (`Theme.Translucent.NoTitleBar`, not `NoDisplay`, because the insert is asynchronous and `NoDisplay` must finish synchronously) with `excludeFromRecents`, `noHistory` and an empty `taskAffinity`. Cold start works because `LinqApplication.onCreate` builds the graph synchronously before any component runs; the activity reads the pairing state with a suspend call. Inserts run on the IO dispatcher. Items in one `SEND_MULTIPLE` get `createdAt` +1 ms each so their order is kept.
- M6: Share parsing rules: any `EXTRA_STREAM` or a non-`text/*` type is "Images and files are coming soon" (nothing stored); blank entries of a multiple share are dropped; if any entry is over 1 MB nothing is saved.
- M6: `SyncEngine.incoming` (a `SharedFlow<IncomingBatch>`): only items for which `applyRemote` returned the new `ApplyResult.INSERTED`, live, TEXT/LINK and `source == LAPTOP`; one batch per pull page or live event. The first pull from cursor 0 (fresh pairing, or after a laptop data reset) emits nothing, so pairing does not notify about the whole history.
- M6: Notification channels: "Sync status" is LOW, silent, no badge. "Incoming items" is DEFAULT: it makes the normal sound and shows in the status bar but does not pop up over the current app. HIGH (heads-up) would interrupt the user every time the laptop sends something, which is too much for a clipboard tool. Users can raise it in system settings.
- M6: Notification rules (`NotificationPlanner`): nothing while a Linq activity is visible; 1 to 3 items get one notification each (newest first), more than 3 one summary "N new items from your laptop"; at most 5 item notifications stay (older ones are cancelled); a group summary is posted when 2 or more remain so they bundle. Preview: one line, 100 characters; BigText: 500. Ids: `1000 + (itemId.hashCode() and MAX) % 1e9` (stable, never clash with the fixed ids 1 to 3). `VISIBILITY_PRIVATE` with a public version "New item from your laptop".
- M6: Copy: `CopyActivity` (translucent, no history, own task) gets only the item id and notification id. It reads the text from Room, so large texts never go through a PendingIntent (binder size limit). It shows the "Copied" toast as specified (on Android 13+ the system also shows its own clipboard confirmation).
- M6: Notification permission prompt: on Android 13+, once the phone is paired and the prompt was never shown, a dialog explains why, then "Allow" launches the system request. The answer (including "don't ask again" or "Not now") sets `notificationPromptDone`, so it is never shown again. Settings shows "Notifications are off" with "Turn on", which opens the app's notification settings (works in every case, including "don't ask again").
- M6: New phone settings: "Start when phone boots" (`SettingsStore.startOnBoot`, default on), "Battery optimization" (opens the system list), "Notifications are off" (only when blocked). The state is re-read on every resume of the Settings screen (`SettingsEvent.Refresh`).
- M6: `allowBackup="false"` is now paired with `dataExtractionRules` excluding every domain, because Android 12+ may ignore `allowBackup` for device-to-device transfers (the settings file holds the pairing token).
- M6: `androidx.core:core-ktx` (already in the catalog) is now used by `:shared` androidMain and `:androidApp` (NotificationCompat, ServiceCompat, ContextCompat). `:androidApp` also depends on `compose-material3` and `lifecycle-runtime-compose` directly for the permission dialog.
- M6: No lint suppressions: notification posts go through `notifyIfAllowed`, which checks the permission and catches `SecurityException`.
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
M3 smoke run result (done by the agent): the desktop app started in the background, `GET http://127.0.0.1:48721/api/v1/health` returned `{"app":"linq","version":"0.1.0","deviceName":"LAPTOP-0K77NHP5"}`, `/me` without a token returned `401 {"error":"unauthorized"}`, `POST /pair` with no active PIN returned `410 {"error":"pin_expired"}`. The app process was then killed; no `com.vishruth.linq.MainKt` java process remained and port 48721 stopped answering.

M3 (Desktop):
1. Run `.\gradlew.bat :desktopApp:run`. Windows Firewall may ask whether to allow "OpenJDK Platform binary" (or "Java(TM) Platform SE binary") to communicate. Allow it on **Private networks** only (leave Public unticked). If you clicked Cancel earlier: Windows Security, Firewall & network protection, "Allow an app through firewall", find the Java/OpenJDK entry used by Gradle (path under `C:\Users\Vishruth\.gradle\jdks\...\bin\java.exe`) and tick Private.
2. Open Settings (gear icon). You should see "Pair a phone", a "Start pairing" button and "Server running on port 48721" below it, and "No phones paired yet."
3. Click "Start pairing": a 6-digit PIN appears as "123 456" in large type, "Expires in 2:00" counts down every second, your Wi-Fi address shows as `192.168.x.y:48721` (and the line "Android emulator on this computer: use 10.0.2.2:48721"). "Copy PIN and address" shows "Copied"; paste it somewhere to check. "Cancel" hides the PIN. If you wait 2 minutes, the PIN disappears with "The PIN expired. Start pairing again."
4. With a PIN shown, in a second PowerShell window run `.\scripts\dev-pair.ps1 -Pin <the PIN without the space>`. It prints health, "Paired with ...", and the `/me` result. The Settings screen closes the PIN with "Paired with Dev script" and the device appears under "Paired phones" with "Last seen just now".
5. Click "Unpair" on that device, confirm in the dialog: it disappears. Running `.\scripts\dev-pair.ps1` again with the old PIN fails with `pin_expired`.
6. Try 5 wrong PINs with the script (any 6 digits): the 6th attempt answers `locked_out` with `retryAfterSeconds`.
7. Existing items from M2 are still in the feed after the upgrade (database migrated to version 2).

M3 (Android emulator, desktop app running on the host):
1. In the emulator, open Chrome and go to `http://10.0.2.2:48721/api/v1/health`. You should see `{"app":"linq","version":"0.1.0","deviceName":"<your PC name>"}`. If it does not load, check the firewall rule from step 1 above (the emulator's traffic arrives through the host, so normally it already works even without a firewall rule).
2. The Linq app on the emulator still works as in M2. Its Settings screen now says "Pairing is done from Linq on your computer." (phone pairing UI is M4).
M4 smoke run result (done by the agent): desktop app started in the background, `/health` returned `{"app":"linq","version":"0.1.0","deviceName":"LAPTOP-0K77NHP5"}`, `/me` with a bogus token returned `401 {"error":"unauthorized"}`, the process was killed and port 48721 closed.

M4 (desktop + Android emulator). Before you start: if Linq was installed on the emulator before M4, the old install is fine (the database migrates), but you may uninstall it for a clean start.
1. Run `.\gradlew.bat :desktopApp:run`. Open Settings, click "Start pairing". Note the 6-digit PIN.
2. Run `androidApp` on the emulator from Android Studio. The "Connect to your laptop" screen shows. Tap "Use emulator address" (fills `10.0.2.2`, port `48721`). Tap "Test connection": expect "Found Linq on LAPTOP-0K77NHP5" in blue. Type the PIN (it shows as `123 456`, numeric keyboard). Tap "Pair": a small spinner shows, then Today opens with a snackbar "Paired with LAPTOP-..." and the chip "Connected". On the desktop the PIN closes with "Paired with <emulator model>" and the phone appears under "Paired phones".
3. Swipe the app away from recents and open it again: Today shows directly (no pairing screen), the chip goes from "Searching" to "Connected" within a few seconds.
4. Close the desktop window (quits the app). Within about 15 s the emulator chip turns "Offline". Start the desktop app again: within about 5 s the chip is "Connected" again.
5. On the desktop, Settings, "Unpair" the emulator and confirm. Within about 15 s the emulator shows the pairing screen with a red banner "This phone was unpaired from the laptop" (OK dismisses it). The address and port are still filled in.
6. Pair again (Start pairing on the desktop, enter the new PIN). On the emulator open Settings (gear): it shows "Paired laptop" with the name, `10.0.2.2:48721` and the chip; tap "Unpair this phone", confirm. The emulator returns to the pairing screen, and the desktop "Paired phones" list no longer shows it.
7. Start pairing on the desktop, enter a wrong PIN on the emulator 5 times (each shows "Wrong PIN..."). The 6th try shows "Too many wrong PINs. Try again in 60 s." counting down, and Pair stays disabled until it reaches 0. On the desktop the PIN disappeared (start pairing again after the minute).
8. Rotate the emulator while on the pairing screen with values typed, and again with the keyboard open: the address, port and PIN stay, and the form scrolls so the buttons can be reached above the keyboard.
9. Other errors: type `10.0.2.3` and Test connection: after about 4 to 8 s "Cannot reach the laptop..." or "did not answer in time". Type `https://10.0.2.2`: "Use the plain address, without https://". Wait 2 minutes after Start pairing, then Pair: "The PIN has expired. Tap Start pairing again on the laptop."
10. Settings on the emulator: change "Device name", Save shows "Name saved". Blank or over 40 characters shows an error and Save is disabled.
M5 smoke run result (done by the agent): the desktop app started (its real `%APPDATA%\Linq` database migrated from schema v2 to v3 without errors), `/health` returned `{"app":"linq","version":"0.1.0","deviceName":"LAPTOP-0K77NHP5"}`, `GET /items` without a token returned `401 {"error":"unauthorized"}`. The process was killed, nothing was left running and port 48721 closed.

M5 (desktop + emulator). Install the new Android build over the old one (the database migrates).
1. Run `.\gradlew.bat :desktopApp:run` and the emulator app; pair if needed (M4 steps). Desktop chip: "Connected" (it said "Waiting for phone" before the emulator connected). Emulator chip: "Connected". Desktop Settings lists the emulator as "Online now".
2. Type a text on the emulator and send: it appears on the desktop within about 1 s with a Phone badge; on the emulator the small clock icon disappears. Type on the desktop (Enter): it appears on the emulator with a Laptop badge.
3. Paste `https://example.com` on each side: the other side shows a link card with Open.
4. Delete a card on each side (wait the 5 s undo window): it disappears on the other side.
5. Quit the desktop app. Within about 30 s the emulator chip shows "Offline". Type 3 notes on the emulator: the chip shows "Queued" and each card has a clock icon. Start the desktop app: within a few seconds (backoff is at most 30 s; switching to the app also retries) all 3 appear on the desktop in the order typed and the clock icons clear.
6. Turn on airplane mode on the emulator (the chip goes Offline/Connecting). Type 2 notes on the desktop. Turn airplane mode off: the notes arrive on the emulator.
7. Restart both apps: no duplicates, deleted items stay deleted.
8. On the emulator, Settings, change "Device name" and Save. Then force a reconnect (quit and restart the desktop app, or toggle airplane mode): the desktop Settings shows the new name.
9. Optional: debug "Add sample items" on the desktop: the samples stay on the desktop only.
M6 (emulator + desktop). Only manual checks cover the Android parts (activities, service, receiver, notifications, permissions); JVM tests cover the share parsing, the notification plan, the engine hook and the settings logic. Use an emulator with Android 13 or newer so the permission dialog appears. The share activity class is `com.vishruth.linq.share.ShareReceiverActivity`.
1. Install the new build, open Linq (pair if needed). After pairing (or on first launch if already paired) a dialog "Get notified" appears: tap Allow, then Allow in the system dialog. Both chips show Connected. Pull down the shade: a silent "Linq / Connected to <laptop>" notification is there. Swipe Linq away from Recents: the notification stays (the service keeps running). On Android 14+ this notification can be swiped away; the service keeps running.
2. In Chrome on the emulator open any page, tap the menu, Share..., choose Linq (or run `adb shell am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT "hello from adb" -n com.vishruth.linq/.share.ShareReceiverActivity`). Expect the toast "Sent to Linq", no Linq screen, and the text on the desktop within about 1 s. Do it once with Linq swiped away from Recents, and once after `adb shell am force-stop com.vishruth.linq` (cold start).
3. Share a URL the same way (`--es android.intent.extra.TEXT "https://example.com"`): the desktop shows a link card.
4. Quit the desktop app, share again: the toast says "Saved, will send when your laptop is reachable" and the shade shows "Offline, 1 item waiting". Start the desktop app: the item arrives and the notification returns to "Connected to <laptop>".
5. Press Home on the emulator, type a text on the desktop: a notification "From <laptop>" appears with Copy (and Open for a link). Tap Copy: toast "Copied" and the notification disappears; long-press any text field and Paste to confirm. Tap the body of another one: Linq opens on Today.
6. With the app in the background, send 6 items quickly from the desktop (type and Enter 6 times within about a second). Usually one summary "N new items from your laptop" appears; if they arrive as separate live events you see individual notifications grouped under Linq, at most 5.
7. Lock the emulator (set a PIN in Settings > Security first): the lock screen shows "New item from your laptop", not the text.
8. Settings > Apps > Linq > Notifications: turn them off. Sync still works (send from the desktop, open Linq: the item is there). In Linq Settings a red "Notifications are off" row shows with "Turn on", which opens the notification settings.
9. In Linq Settings tap "Unpair this phone" and confirm: the "Connected to" notification disappears and the service stops (`adb shell dumpsys activity services com.vishruth.linq` shows no SyncService).
10. Pair again. Restart the emulator (Cold Boot or `adb reboot`): after boot, without opening Linq, the "Connected to <laptop>" notification returns within a minute (BOOT_COMPLETED can be delayed on emulators). Turn "Start when phone boots" off and reboot: no notification until you open Linq. If it does not return with the toggle on, please report it; the likely reasons are a delayed boot broadcast or an OEM/emulator battery restriction (then try with "Battery optimization" set to unrestricted).
11. Settings: "Battery optimization" opens the system list of apps.
## Known issues
- M0: `desktopApp` `targetFormats` still lists Dmg/Msi/Deb from the template. Trim to Windows formats in M14.
- M1: Android createThumbnail and AndroidData are not covered by automated tests (no instrumented tests yet). First real use is in M2/M8.
- M1: Stale files in <root>/.tmp after a crash are not cleaned at startup. Planned for M13 (crash-safe writes).
- M1: Path validation is lexical (no symlink resolution). Symlinks cannot be created through the app, so this is accepted. Revisit in M13.
- M2: I could not look at the UI. The only runtime check was a 60 s desktop start with no exception. Visual details (spacing, hand-drawn icon shapes, `TextOverflow.MiddleEllipsis`, IME insets on Android) need the manual checks above. Report anything that looks off.
- M2 (updated in M3): If the process is killed inside the 5 s undo window, the item is simply not deleted (the delete only happens after the window). No orphan files are left by undo any more.
- M2: Escape on desktop works while the History/Settings screen has keyboard focus (focus is requested when the screen opens). Clicking on a non-focusable area may drop focus until the next Tab or click on the back button.
- M2: `ThumbnailLoader` keeps 64 decoded thumbnails in memory and regenerates them from the file otherwise. Thumbnails are not written to disk (M8 may add that).
- M2: The connection chip is static ("Offline"). Real state arrives in M4/M5. The `ConnectionState` enum (`CONNECTED`, `SEARCHING`, `OFFLINE`, `QUEUED`) is ready.
- M2: Running the desktop app creates `%APPDATA%\Linq` (the app's data directory) on the dev machine.
- M3: Pairing state (PIN, failed-attempt counter, lockout) is in memory. Restarting the desktop app clears a lockout. Acceptable for a LAN app; revisit in M13 if needed.
- M3: The `/pair` rate limiter and the `lastSeenAt` throttle are in memory and per process, same as above.
- M3: The server reports its version from `Constants.APP_VERSION` ("0.1.0"), not from Gradle. Wire it up in M14.
- M3: Tokens are compared against every stored hash (linear scan). Fine for one or a few phones (PRD non-goal: multiple phones).
- M3: Address detection uses name/description hints to skip VPN/VM adapters. An unusual adapter name could slip through or a real adapter could be hidden. The emulator hint is always shown.
- M4: I could not run the Android app. Everything Android-specific (OkHttp engine, cleartext config, emulator detection, IME/rotation behaviour, `LifecycleResumeEffect` wiring) is only compile-checked and must be confirmed with the manual checks above.
- M4: The revoked notice is kept in memory: if the app process dies between the 401 and the pairing screen, the phone still shows the pairing screen but without the banner.
- M4 (updated in M6): the foreground service keeps the process alive while paired. Aggressive OEM battery savers may still stop it; the Settings "Battery optimization" row helps.
- M4 (resolved in M5): a new device name now reaches the laptop on the next WebSocket connect (`X-Linq-Device-Name`).
- M4: `Queued` is never shown yet. It needs the M5 offline queue.
- M5: A FAILED item is not retried automatically (only by the Retry button), by design: 400/413 do not go away by themselves.
- M5: Image and file items created on the phone (M6 share menu) will stay PENDING (clock icon) until M8/M9 adds their transfer.
- M5: The reconnect backoff keeps growing up to 30 s while the laptop is off; the first retry after the laptop comes back can take up to 30 s unless the app is resumed or the network changes (both retry at once).
- M5: The desktop clock is used to clamp `createdAt`; phone and laptop clocks are not otherwise compared. Items keep the creating device's `createdAt` for display and ordering in the feed.
- M5: Android end-to-end behaviour (OkHttp WebSocket, network callback) is only compile-checked by the agent; please run the manual checks above.
- M6: Everything Android-specific in M6 is verified only by the manual checks (no instrumented tests by design): share activity, service start/stop, boot receiver, notifications and their actions, permission dialog.
- M6: On Android 14+ users can dismiss the foreground-service notification; the service keeps running, but the status is then not visible until the next update re-posts it.
- M6: If the system restarts the sticky service in the background and Android refuses `startForeground`, the service stops; it is started again the next time Linq is opened (or after boot).
- M6: Notifications are suppressed while any Linq activity is visible, including the brief share and copy activities.
- M6: The count summary (more than 3 items) replaces the previous summary instead of adding up across batches.
- M6: Image and file shares show "Images and files are coming soon" and store nothing until M8/M9.
