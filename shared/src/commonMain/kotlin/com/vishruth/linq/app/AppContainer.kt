package com.vishruth.linq.app

import com.vishruth.linq.core.AppDispatchers
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.DebugClock
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.data.LinqDatabase
import com.vishruth.linq.data.PairingRepository
import com.vishruth.linq.data.SettingsStore
import com.vishruth.linq.debug.SampleData
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.net.ConnectionStatus
import com.vishruth.linq.net.PhoneReconnect
import com.vishruth.linq.net.discovery.DiscoveryService
import com.vishruth.linq.net.PairingController
import com.vishruth.linq.net.client.TransferTracker
import com.vishruth.linq.platform.Autostart
import com.vishruth.linq.platform.ClipboardCaptureControl
import com.vishruth.linq.platform.ClipboardManager
import com.vishruth.linq.platform.DiscoveryAdvertiser
import com.vishruth.linq.platform.FileImporter
import com.vishruth.linq.platform.FileOpener
import com.vishruth.linq.platform.FileSaver
import com.vishruth.linq.platform.ImageClipboard
import com.vishruth.linq.platform.PhoneSystemSettings
import com.vishruth.linq.platform.UriOpener
import com.vishruth.linq.update.UpdateController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Holds the app's long-lived dependencies. Each app shell builds one with platform inputs and passes it to `App`.
 *
 * @property role which side this app is (PHONE on Android, LAPTOP on desktop).
 * @property debugTools when true, sample-data actions are available in the UI.
 * @property sendOnEnter when true, Enter in the input field sends (desktop).
 * @property scope application-lifetime scope, cancelled by [close].
 * @property connection the state shown in the connection chip.
 * @property pairing lets this device pair phones. Only the desktop has one, so it is null on Android.
 * @property phonePairing pairs this phone with a laptop. Only the phone has one, so it is null on desktop.
 * @property phoneSystem phone system settings links. Null on desktop.
 * @property clipboardCapture the desktop clipboard watcher control. Null on the phone.
 * @property transfers progress of running file transfers (phone) or file imports (desktop).
 * @property imageClipboard copies image items to the system clipboard.
 * @property fileSaver saves image and file items where the user picks.
 * @property fileOpener opens file items in the default app.
 * @property fileImporter adds local files (desktop only; null on the phone).
 * @property advertiser the desktop's mDNS announcement (null on the phone).
 * @property discovery finds laptops on the network for the pairing screen (phone only).
 * @property autostart "Start with Windows" (desktop only).
 * @property debugClock the shiftable clock of debug builds (it is also [clock]); null in release builds.
 * @property cleanup the 7-day cleanup; [shiftDebugClock] runs it right after a shift.
 * @property updates the optional update check against GitHub (manual, or once a day if the user turned it on).
 * @property databaseBytes size of the database files, for the storage line in Settings.
 * @property reconnect the phone's reconnect status and "Find my laptop again" (phone only).
 * @property showEmulatorShortcut when true, the pairing screen offers to fill in `10.0.2.2`.
 * @property services started in order by [start] and stopped by [close].
 */
class AppContainer(
    val database: LinqDatabase,
    val fileStore: FileStore,
    val repository: ItemRepository,
    val settings: SettingsStore,
    val clipboard: ClipboardManager,
    val uriOpener: UriOpener,
    val clock: Clock,
    val dispatchers: AppDispatchers,
    val scope: CoroutineScope,
    val role: AppRole,
    val debugTools: Boolean,
    val sendOnEnter: Boolean,
    val connection: ConnectionStatus,
    val pairing: PairingController? = null,
    val phonePairing: PairingRepository? = null,
    val phoneSystem: PhoneSystemSettings? = null,
    val clipboardCapture: ClipboardCaptureControl? = null,
    val transfers: TransferTracker? = null,
    val imageClipboard: ImageClipboard? = null,
    val fileSaver: FileSaver? = null,
    val fileOpener: FileOpener? = null,
    val fileImporter: FileImporter? = null,
    val advertiser: DiscoveryAdvertiser? = null,
    val discovery: DiscoveryService? = null,
    val reconnect: PhoneReconnect? = null,
    val autostart: Autostart? = null,
    val debugClock: DebugClock? = null,
    val cleanup: CleanupService? = null,
    val updates: UpdateController? = null,
    val databaseBytes: () -> Long = { 0L },
    val showEmulatorShortcut: Boolean = false,
    val services: List<AppService> = emptyList(),
) {
    val localSource: DeviceSource get() = role.source

    val sampleData: SampleData? = if (debugTools) SampleData(repository, fileStore, clock) else null

    /** Database plus stored files, in bytes. */
    suspend fun storageUsedBytes(): Long = withContext(dispatchers.io) { databaseBytes() } + fileStore.totalSize()

    /** "Clear all items": removes every row and file on this device. Nothing is sent to the other device. */
    suspend fun clearAllLocalData() {
        repository.purgeAll()
        fileStore.clear()
    }

    /** Debug builds: moves [debugClock] one day forward and runs [cleanup] at once, so expiry can be checked by hand. */
    fun shiftDebugClock() {
        val shiftable = debugClock ?: return
        shiftable.shiftDays(1)
        cleanup?.let { scope.launch { it.runNow() } }
    }

    /** Starts the [services] one after another in the background. */
    fun start() {
        scope.launch { services.forEach { it.start() } }
    }

    fun close() {
        services.forEach { it.stop() }
        scope.cancel()
        database.close()
    }
}
