package com.vishruth.linq.app

import android.content.Context
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.DefaultAppDispatchers
import com.vishruth.linq.core.SystemClock
import com.vishruth.linq.data.AndroidData
import com.vishruth.linq.data.DefaultPairingRepository
import com.vishruth.linq.data.RoomItemRepository
import com.vishruth.linq.data.SettingsStore
import com.vishruth.linq.net.client.LinqApiClient
import com.vishruth.linq.net.client.LinqApiFactory
import com.vishruth.linq.net.client.SyncEngine
import com.vishruth.linq.net.client.TransferTracker
import com.vishruth.linq.net.client.linqHttpClient
import com.vishruth.linq.platform.AndroidClipboardManager
import com.vishruth.linq.platform.AndroidEmulatorDetector
import com.vishruth.linq.platform.AndroidNetworkWatcher
import com.vishruth.linq.platform.AndroidPhoneSystemSettings
import com.vishruth.linq.platform.AndroidUriOpener
import com.vishruth.linq.platform.defaultDeviceName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob

/** The phone's object graph: the shared [container] plus the [sync] engine the Android shell drives directly. */
class AndroidAppGraph(val container: AppContainer, val sync: SyncEngine)

object AndroidAppContainer {
    /**
     * Builds the container. Call from `Application.onCreate` with the application context, then call
     * [AppContainer.start] to start syncing (the engine itself waits until the phone is paired).
     */
    fun create(context: Context, debugTools: Boolean): AndroidAppGraph {
        val dispatchers = DefaultAppDispatchers
        val clock = SystemClock
        val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
        val appContext = context.applicationContext
        val database = AndroidData.createDatabase(appContext)
        val fileStore = AndroidData.createFileStore(appContext, dispatchers)
        val settings = SettingsStore(AndroidData.createSettingsDataStore(appContext, scope), defaultDeviceName())

        val httpClient = linqHttpClient()
        val apiFactory = LinqApiFactory { address, token ->
            LinqApiClient(address, httpClient, token?.let { value -> { value } })
        }
        val pairing = DefaultPairingRepository(settings, apiFactory, ConsoleLogger)
        val repository = RoomItemRepository(database.itemDao(), fileStore, clock)
        val transfers = TransferTracker(clock)
        val sync = SyncEngine(pairing, apiFactory, repository, settings, fileStore, transfers, scope, ConsoleLogger)
        val container = AppContainer(
            database = database,
            fileStore = fileStore,
            repository = repository,
            settings = settings,
            clipboard = AndroidClipboardManager(appContext),
            uriOpener = AndroidUriOpener(appContext),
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
            showEmulatorShortcut = debugTools || AndroidEmulatorDetector().isEmulator(),
            services = listOf(sync, AndroidNetworkWatcher(appContext, sync::kick)),
        )
        return AndroidAppGraph(container, sync)
    }
}
