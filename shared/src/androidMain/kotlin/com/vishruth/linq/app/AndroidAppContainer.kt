package com.vishruth.linq.app

import android.content.Context
import android.provider.Settings
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.DebugClock
import com.vishruth.linq.core.DefaultAppDispatchers
import com.vishruth.linq.core.SystemClock
import com.vishruth.linq.data.AndroidData
import com.vishruth.linq.data.DefaultPairingRepository
import com.vishruth.linq.data.RoomItemRepository
import com.vishruth.linq.data.SettingsStore
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.net.client.LaptopFinder
import com.vishruth.linq.net.client.LinqApiClient
import com.vishruth.linq.net.client.LinqApiFactory
import com.vishruth.linq.net.client.linqHttpClient
import com.vishruth.linq.net.client.PortScanner
import com.vishruth.linq.net.client.SyncEngine
import com.vishruth.linq.net.client.TransferTracker
import com.vishruth.linq.platform.AndroidClipboardManager
import com.vishruth.linq.platform.AndroidEmulatorDetector
import com.vishruth.linq.platform.AndroidFileOpener
import com.vishruth.linq.platform.AndroidFileSaver
import com.vishruth.linq.platform.AndroidImageClipboard
import com.vishruth.linq.platform.AndroidNetworkWatcher
import com.vishruth.linq.platform.AndroidPhoneSystemSettings
import com.vishruth.linq.platform.AndroidUriOpener
import com.vishruth.linq.platform.defaultDeviceName
import com.vishruth.linq.platform.discovery.NsdDiscoveryService
import com.vishruth.linq.platform.LocalNetworkAccess
import com.vishruth.linq.platform.share.SharedFileImporter
import com.vishruth.linq.platform.StoragePermission
import com.vishruth.linq.platform.StoredFiles
import com.vishruth.linq.update.GitHubReleaseUpdateChecker
import com.vishruth.linq.update.UpdateController
import com.vishruth.linq.update.updateHttpClient
import com.vishruth.linq.update.UpdatePlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

/**
 * The phone's object graph: the shared [container] plus the [sync] engine and the [shareImporter] the Android shell
 * drives directly.
 */
class AndroidAppGraph(val container: AppContainer, val sync: SyncEngine, val shareImporter: SharedFileImporter)

/** True when Android's animator duration scale is 0 (Settings > Developer options, or "Remove animations"). */
private fun animationsDisabled(context: Context): Boolean =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

object AndroidAppContainer {
    /**
     * Builds the container. Call from `Application.onCreate` with the application context, then call
     * [AppContainer.start] to start syncing (the engine itself waits until the phone is paired).
     * [storagePermission] is asked before saving to Pictures on Android 7 to 9.
     */
    fun create(context: Context, debugTools: Boolean, storagePermission: StoragePermission): AndroidAppGraph {
        val dispatchers = DefaultAppDispatchers
        val debugClock = if (debugTools) DebugClock(SystemClock) else null
        val clock: Clock = debugClock ?: SystemClock
        val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
        val appContext = context.applicationContext
        val database = AndroidData.createDatabase(appContext)
        val fileStore = AndroidData.createFileStore(appContext, dispatchers)
        val settings = SettingsStore(
            AndroidData.createSettingsDataStore(appContext, scope),
            defaultDeviceName(),
            systemReduceMotion = { animationsDisabled(appContext) },
        )

        val httpClient = linqHttpClient()
        val apiFactory = LinqApiFactory { address, token ->
            LinqApiClient(address, httpClient, token?.let { value -> { value } })
        }
        val pairing = DefaultPairingRepository(settings, apiFactory, ConsoleLogger)
        val repository = RoomItemRepository(database.itemDao(), fileStore, clock)
        val transfers = TransferTracker(clock)
        val discovery = NsdDiscoveryService(appContext, scope, ConsoleLogger, canUse = { LocalNetworkAccess.isGranted(appContext) })
        val sync = SyncEngine(
            pairing, apiFactory, repository, settings, fileStore, transfers, scope, ConsoleLogger,
            finder = LaptopFinder(apiFactory, PortScanner(apiFactory), discovery),
        )
        val storedFiles = StoredFiles(appContext)
        val cleanup = CleanupService(repository, fileStore, clock, scope, ConsoleLogger)
        val uriOpener = AndroidUriOpener(appContext)
        // The optional update check uses its own client: never the laptop's client or the pairing token.
        val updates = UpdateController(
            checker = GitHubReleaseUpdateChecker(updateHttpClient(), Constants.APP_VERSION, UpdatePlatform.ANDROID, ConsoleLogger),
            settings = settings,
            clock = clock,
            scope = scope,
            uriOpener = uriOpener,
            platform = UpdatePlatform.ANDROID,
            currentVersion = Constants.APP_VERSION,
        )
        val container = AppContainer(
            database = database,
            fileStore = fileStore,
            repository = repository,
            settings = settings,
            clipboard = AndroidClipboardManager(appContext),
            uriOpener = uriOpener,
            clock = clock,
            dispatchers = dispatchers,
            scope = scope,
            role = AppRole.PHONE,
            debugTools = debugTools,
            sendOnEnter = false,
            connection = sync,
            phonePairing = pairing,
            phoneSystem = AndroidPhoneSystemSettings(appContext),
            transfers = transfers,
            imageClipboard = AndroidImageClipboard(appContext, storedFiles, dispatchers.io),
            fileSaver = AndroidFileSaver(appContext, fileStore, storagePermission, dispatchers.io, ConsoleLogger),
            fileOpener = AndroidFileOpener(appContext, storedFiles, dispatchers.io, ConsoleLogger),
            showEmulatorShortcut = debugTools || AndroidEmulatorDetector().isEmulator(),
            discovery = discovery,
            reconnect = sync,
            debugClock = debugClock,
            cleanup = cleanup,
            updates = updates,
            databaseBytes = { AndroidData.databaseBytes(appContext) },
            services = listOf(cleanup, updates, sync, AndroidNetworkWatcher(appContext, onAvailable = sync::kick, onChanged = sync::networkChanged, onLost = sync::networkLost)),
        )
        val importer = SharedFileImporter(fileStore, repository, clock, DeviceSource.PHONE, dispatchers.io, ConsoleLogger)
        return AndroidAppGraph(container, sync, importer)
    }
}
