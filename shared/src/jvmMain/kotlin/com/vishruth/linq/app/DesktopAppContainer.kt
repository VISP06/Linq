package com.vishruth.linq.app

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.Logger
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
import com.vishruth.linq.platform.AwtPasteSource
import com.vishruth.linq.platform.DesktopFileImporter
import com.vishruth.linq.platform.DesktopFileOpener
import com.vishruth.linq.platform.DesktopFileSaver
import com.vishruth.linq.platform.DesktopUriOpener
import com.vishruth.linq.platform.ResumeHandler
import com.vishruth.linq.platform.SystemResumeDetector
import com.vishruth.linq.platform.UnfinishedImportCleanup
import com.vishruth.linq.platform.autostart.PowerShellShortcutWriter
import com.vishruth.linq.platform.autostart.StartupShortcutAutostart
import com.vishruth.linq.platform.windows.WindowsOpenFilesDialog
import com.vishruth.linq.platform.windows.WindowsSaveDialog
import com.vishruth.linq.platform.windows.isWindows
import com.vishruth.linq.update.GitHubReleaseUpdateChecker
import com.vishruth.linq.update.UpdateController
import com.vishruth.linq.update.UpdatePlatform
import com.vishruth.linq.update.updateHttpClient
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

    fun create(debugTools: Boolean, logger: Logger = ConsoleLogger): DesktopAppGraph {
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

        val pairingManager = PairingManager(clock, devices, logger)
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
            logger = logger,
            serverId = { settings.serverId.first() },
        )
        val server = ServerController(settings, dependencies, logger)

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
            logger = logger,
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
            logger = logger,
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
            logger = logger,
            picker = WindowsOpenFilesDialog({ window.frame }, logger),
            paste = AwtPasteSource(),
            alreadyCaptured = watcher::hasCapturedImage,
        )
        val opener = DesktopFileOpener(fileStore, DesktopFileOpener.defaultOpenRoot(), dispatchers.io, logger)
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
            logger = logger,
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
            logger = logger,
        )
        val cleanup = CleanupService(repository, fileStore, clock, scope, logger)
        val uriOpener = DesktopUriOpener()
        val updatePlatform = if (isWindows) UpdatePlatform.WINDOWS else UpdatePlatform.OTHER
        // The optional update check uses its own client: never the server, the laptop's clients or any token.
        val updates = UpdateController(
            checker = GitHubReleaseUpdateChecker(updateHttpClient(), Constants.APP_VERSION, updatePlatform, logger),
            settings = settings,
            clock = clock,
            scope = scope,
            uriOpener = uriOpener,
            platform = updatePlatform,
            currentVersion = Constants.APP_VERSION,
        )
        val container = AppContainer(
            database = database,
            fileStore = fileStore,
            repository = repository,
            settings = settings,
            clipboard = RegistryClipboardManager(awtClipboard, ownWrites),
            uriOpener = uriOpener,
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
            fileSaver = DesktopFileSaver(fileStore, WindowsSaveDialog({ window.frame }, logger), dispatchers.io, logger),
            fileOpener = opener,
            fileImporter = importer,
            transfers = transfers,
            advertiser = advertiser,
            autostart = StartupShortcutAutostart(
                StartupShortcutAutostart.defaultStartupDir(),
                StartupShortcutAutostart.packagedExecutable(),
                PowerShellShortcutWriter(),
                dispatchers.io,
                logger,
            ),
            debugClock = debugClock,
            cleanup = cleanup,
            updates = updates,
            databaseBytes = { databaseFilesSize(dataDir) },
            services = listOf(
                SeqBackfillService(repository),
                UnfinishedImportCleanup(repository, logger),
                cleanup,
                updates,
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
