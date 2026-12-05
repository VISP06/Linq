package com.vishruth.linq.app

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.DebugClock
import com.vishruth.linq.core.DefaultAppDispatchers
import com.vishruth.linq.core.SystemClock
import com.vishruth.linq.data.DesktopData
import com.vishruth.linq.data.RoomItemRepository
import com.vishruth.linq.data.RoomPairedDeviceRepository
import com.vishruth.linq.data.SettingsStore
import com.vishruth.linq.net.client.LinqApiClient
import com.vishruth.linq.net.client.ServerAddress
import com.vishruth.linq.net.client.TransferTracker
import com.vishruth.linq.net.client.linqHttpClient
import com.vishruth.linq.net.server.ConnectedPhones
import com.vishruth.linq.net.server.DesktopPairingController
import com.vishruth.linq.net.server.PairingManager
import com.vishruth.linq.net.server.PhoneItemEvents
import com.vishruth.linq.net.server.SeqBackfillService
import com.vishruth.linq.net.server.ServerConnectionStatus
import com.vishruth.linq.net.server.ServerController
import com.vishruth.linq.net.server.ServerDependencies
import com.vishruth.linq.platform.AwtOpenFilesDialog
import com.vishruth.linq.platform.AwtPasteSource
import com.vishruth.linq.platform.AwtSaveDialog
import com.vishruth.linq.platform.DesktopFileImporter
import com.vishruth.linq.platform.DesktopFileOpener
import com.vishruth.linq.platform.DesktopFileSaver
import com.vishruth.linq.platform.DesktopUriOpener
import com.vishruth.linq.platform.ResumeHandler
import com.vishruth.linq.platform.SystemResumeDetector
import com.vishruth.linq.platform.UnfinishedImportCleanup
import com.vishruth.linq.platform.autostart.PowerShellShortcutWriter
import com.vishruth.linq.platform.autostart.StartupShortcutAutostart
import com.vishruth.linq.platform.clipboard.AwtClipboard
import com.vishruth.linq.platform.clipboard.ClipboardWatcher
import com.vishruth.linq.platform.clipboard.DesktopImageClipboard
import com.vishruth.linq.platform.clipboard.IncomingClipboardApplier
import com.vishruth.linq.platform.clipboard.OwnWriteRegistry
import com.vishruth.linq.platform.clipboard.RegistryClipboardManager
import com.vishruth.linq.platform.clipboard.WindowsPrivateClipboardDetector
import com.vishruth.linq.platform.defaultDeviceName
import com.vishruth.linq.platform.discovery.AddressMonitor
import com.vishruth.linq.platform.discovery.JmdnsRegistrar
import com.vishruth.linq.platform.discovery.MdnsAdvertiser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

object DesktopAppContainer {
    /**
     * Builds the container with the default `%APPDATA%\Linq` data directory. Call [AppContainer.start] to start
     * the server and [AppContainer.close] when the app exits. Set [DesktopAppGraph.window] once the window exists.
     */
    private const val NANOS_PER_MILLI = 1_000_000L
    private const val RESUME_HEALTH_TIMEOUT_MILLIS = 2_000L
    private const val LOOPBACK = "127.0.0.1"

    fun create(debugTools: Boolean): DesktopAppGraph {
        val dispatchers = DefaultAppDispatchers
        val debugClock = if (debugTools) DebugClock(SystemClock) else null
        val clock: Clock = debugClock ?: SystemClock
        val dataDir = DesktopData.resolveDataDir()
        val scope = CoroutineScope(SupervisorJob() + dispatchers.default)
        val database = DesktopData.createDatabase()
        val fileStore = DesktopData.createFileStore(dispatchers)
        val settings = SettingsStore(DesktopData.createSettingsDataStore(scope), defaultDeviceName())
        val repository = RoomItemRepository(database.itemDao(), fileStore, clock, assignsSeq = true)
        val devices = RoomPairedDeviceRepository(database.pairedDeviceDao())

        val pairingManager = PairingManager(clock, devices, ConsoleLogger)
        val connectedPhones = ConnectedPhones()
        val phoneItems = PhoneItemEvents()
        val dependencies = ServerDependencies(
            deviceName = { settings.deviceName.first() },
            pairing = pairingManager,
            devices = devices,
            items = repository,
            files = fileStore,
            connectedPhones = connectedPhones,
            phoneItems = phoneItems,
            clock = clock,
            logger = ConsoleLogger,
            serverId = { settings.serverId.first() },
        )
        val server = ServerController(settings, dependencies, ConsoleLogger)

        val ownWrites = OwnWriteRegistry(clock)
        val windowsClipboard = WindowsPrivateClipboardDetector()
        val awtClipboard = AwtClipboard(windowsClipboard)
        val watcher = ClipboardWatcher(
            source = awtClipboard,
            sequence = windowsClipboard,
            ownWrites = ownWrites,
            repository = repository,
            fileStore = fileStore,
            captureEnabled = settings.captureClipboard,
            clock = clock,
            scope = scope,
            readDispatcher = dispatchers.io,
            logger = ConsoleLogger,
        )
        val applier = IncomingClipboardApplier(
            incoming = phoneItems.incomingFromPhone,
            autoCopy = settings.autoCopyIncoming,
            sink = awtClipboard,
            ownWrites = ownWrites,
            fileStore = fileStore,
            clock = clock,
            scope = scope,
            writeDispatcher = dispatchers.io,
            logger = ConsoleLogger,
        )
        val window = DesktopWindowRef()
        val transfers = TransferTracker(clock)
        val importer = DesktopFileImporter(
            fileStore = fileStore,
            repository = repository,
            tracker = transfers,
            clock = clock,
            scope = scope,
            ioDispatcher = dispatchers.io,
            logger = ConsoleLogger,
            picker = AwtOpenFilesDialog { window.frame },
            paste = AwtPasteSource(),
            alreadyCaptured = watcher::hasCapturedImage,
        )
        val opener = DesktopFileOpener(fileStore, DesktopFileOpener.defaultOpenRoot(), dispatchers.io, ConsoleLogger)
        val addressMonitor = AddressMonitor(scope, dispatchers.io)
        val advertiser = MdnsAdvertiser(
            enabled = settings.discoverable,
            serverState = server.state,
            addresses = addressMonitor.addresses,
            laptopName = settings.deviceName,
            serverId = settings.serverId,
            registrar = JmdnsRegistrar(),
            scope = scope,
            dispatcher = dispatchers.io,
            logger = ConsoleLogger,
        )
        val resumeDetector = SystemResumeDetector(clock, { System.nanoTime() / NANOS_PER_MILLI }, scope)
        val healthClient = linqHttpClient()
        val resumeHandler = ResumeHandler(
            resumes = resumeDetector.resumes,
            serverState = server.state,
            serverAnswers = { port ->
                val answer = withTimeoutOrNull(RESUME_HEALTH_TIMEOUT_MILLIS) { LinqApiClient(ServerAddress(LOOPBACK, port), healthClient).health() }
                answer is AppResult.Success
            },
            restartServer = server::restart,
            reannounce = {
                advertiser.refresh()
                scope.launch { addressMonitor.refresh() }
            },
            rebaselineClipboard = watcher::retakeBaseline,
            scope = scope,
            logger = ConsoleLogger,
        )
        val cleanup = CleanupService(repository, fileStore, clock, scope, ConsoleLogger)
        val container = AppContainer(
            database = database,
            fileStore = fileStore,
            repository = repository,
            settings = settings,
            clipboard = RegistryClipboardManager(awtClipboard, ownWrites),
            uriOpener = DesktopUriOpener(),
            clock = clock,
            dispatchers = dispatchers,
            scope = scope,
            role = AppRole.LAPTOP,
            debugTools = debugTools,
            sendOnEnter = true,
            connection = ServerConnectionStatus(server.state, connectedPhones.ids, scope),
            pairing = DesktopPairingController(
                server, pairingManager, devices, connectedPhones, scope, dispatchers, liveAddresses = addressMonitor.addresses,
            ),
            clipboardCapture = watcher,
            imageClipboard = DesktopImageClipboard(fileStore, awtClipboard, ownWrites, dispatchers.io),
            fileSaver = DesktopFileSaver(fileStore, AwtSaveDialog({ window.frame }), dispatchers.io, ConsoleLogger),
            fileOpener = opener,
            fileImporter = importer,
            transfers = transfers,
            advertiser = advertiser,
            autostart = StartupShortcutAutostart(
                StartupShortcutAutostart.defaultStartupDir(),
                StartupShortcutAutostart.packagedExecutable(),
                PowerShellShortcutWriter(),
                dispatchers.io,
                ConsoleLogger,
            ),
            debugClock = debugClock,
            cleanup = cleanup,
            databaseBytes = { databaseFilesSize(dataDir) },
            services = listOf(
                SeqBackfillService(repository),
                UnfinishedImportCleanup(repository, ConsoleLogger),
                cleanup,
                opener,
                server,
                addressMonitor,
                advertiser,
                applier,
                watcher,
                resumeDetector,
                resumeHandler,
            ),
        )
        return DesktopAppGraph(container, window, importer)
    }

    private fun databaseFilesSize(dataDir: File): Long =
        dataDir.listFiles { file -> file.isFile && file.name.startsWith(DesktopData.DATABASE_FILE_NAME) }
            ?.sumOf { it.length() } ?: 0L
}
