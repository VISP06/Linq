package com.vishruth.linq.app

import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.DefaultAppDispatchers
import com.vishruth.linq.core.SystemClock
import com.vishruth.linq.data.DesktopData
import com.vishruth.linq.data.RoomItemRepository
import com.vishruth.linq.data.RoomPairedDeviceRepository
import com.vishruth.linq.data.SettingsStore
import com.vishruth.linq.net.server.ConnectedPhones
import com.vishruth.linq.net.server.DesktopPairingController
import com.vishruth.linq.net.server.PairingManager
import com.vishruth.linq.net.server.SeqBackfillService
import com.vishruth.linq.net.server.ServerConnectionStatus
import com.vishruth.linq.net.server.ServerController
import com.vishruth.linq.net.server.ServerDependencies
import com.vishruth.linq.platform.DesktopClipboardManager
import com.vishruth.linq.platform.DesktopUriOpener
import com.vishruth.linq.platform.defaultDeviceName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first

object DesktopAppContainer {
    /**
     * Builds the container with the default `%APPDATA%\Linq` data directory. Call [AppContainer.start] to start
     * the server and [AppContainer.close] when the app exits.
     */
    fun create(debugTools: Boolean): AppContainer {
        val dispatchers = DefaultAppDispatchers
        val clock = SystemClock
        val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
        val database = DesktopData.createDatabase()
        val fileStore = DesktopData.createFileStore(dispatchers)
        val settings = SettingsStore(DesktopData.createSettingsDataStore(scope), defaultDeviceName())
        val repository = RoomItemRepository(database.itemDao(), fileStore, clock, assignsSeq = true)
        val devices = RoomPairedDeviceRepository(database.pairedDeviceDao())

        val pairingManager = PairingManager(clock, devices, ConsoleLogger)
        val connectedPhones = ConnectedPhones()
        val dependencies = ServerDependencies(
            deviceName = { settings.deviceName.first() },
            pairing = pairingManager,
            devices = devices,
            items = repository,
            connectedPhones = connectedPhones,
            clock = clock,
            logger = ConsoleLogger,
        )
        val server = ServerController(settings, dependencies, ConsoleLogger)
        return AppContainer(
            database = database,
            fileStore = fileStore,
            repository = repository,
            settings = settings,
            clipboard = DesktopClipboardManager(),
            uriOpener = DesktopUriOpener(),
            clock = clock,
            dispatchers = dispatchers,
            scope = scope,
            role = AppRole.LAPTOP,
            debugTools = debugTools,
            sendOnEnter = true,
            connection = ServerConnectionStatus(server.state, connectedPhones.ids, scope),
            pairing = DesktopPairingController(server, pairingManager, devices, connectedPhones, scope, dispatchers),
            services = listOf(SeqBackfillService(repository), server),
        )
    }
}
