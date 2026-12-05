package com.vishruth.linq.net.client

import androidx.room.Room
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.TestDispatchers
import com.vishruth.linq.data.ApplyResult
import com.vishruth.linq.data.DefaultPairingRepository
import com.vishruth.linq.core.DefaultAppDispatchers
import com.vishruth.linq.data.LinqDatabase
import com.vishruth.linq.data.LocalFileStore
import com.vishruth.linq.data.PairingState
import com.vishruth.linq.data.RoomItemRepository
import com.vishruth.linq.data.SettingsStore
import com.vishruth.linq.data.StoredFile
import com.vishruth.linq.data.buildLinqDatabase
import com.vishruth.linq.data.createSettingsDataStore
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.ErrorCodes
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.ItemsPage
import com.vishruth.linq.net.MeResponse
import com.vishruth.linq.net.PairResponse
import com.vishruth.linq.net.PostItemRequest
import com.vishruth.linq.net.PostItemResponse
import com.vishruth.linq.net.server.DesktopPairingController
import com.vishruth.linq.net.server.ServerController
import com.vishruth.linq.net.server.ServerTestFixture
import com.vishruth.linq.net.server.linqModule
import com.vishruth.linq.testing.TestImages
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.server.engine.embeddedServer
import io.ktor.server.testing.testApplication
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.Buffer
import kotlinx.io.Source

/**
 * The real server module (desktop Room) and the real [SyncEngine] (phone Room) talking through `testApplication`.
 * [Network.online] simulates the laptop becoming unreachable: calls fail and open WebSockets are dropped.
 */
class SyncEndToEndTest {
    private class Network {
        @Volatile
        var online = true
        val streams = CopyOnWriteArrayList<EventStream>()
        val pulls = CopyOnWriteArrayList<Long>()
        val posts = CopyOnWriteArrayList<String>()
        val uploads = CopyOnWriteArrayList<String>()
        val downloads = CopyOnWriteArrayList<String>()

        @Volatile
        var dropTransferAfter: Long? = null

        /** Usable bytes the phone's file store reports (null: unknown, always enough). */
        @Volatile
        var phoneFreeBytes: Long? = null

        /** When set, uploads wait for it before sending; downloads wait for it after their first chunk. */
        @Volatile
        var uploadGate: CompletableDeferred<Unit>? = null

        @Volatile
        var downloadGate: CompletableDeferred<Unit>? = null

        suspend fun goOffline() {
            online = false
            streams.forEach { it.close() }
            streams.clear()
        }
    }

    private class SwitchableApi(private val real: LinqApi, private val net: Network) : LinqApi {
        private fun <T> offline(): AppResult<T> = AppResult.Failure(ApiError.Unreachable)

        override suspend fun health(): AppResult<HealthResponse> = if (net.online) real.health() else offline()

        override suspend fun pair(pin: String, deviceId: String, deviceName: String): AppResult<PairResponse> =
            if (net.online) real.pair(pin, deviceId, deviceName) else offline()

        override suspend fun me(): AppResult<MeResponse> = if (net.online) real.me() else offline()

        override suspend fun verifyServer(deviceId: String, token: String): VerifyResult =
            if (net.online) real.verifyServer(deviceId, token) else VerifyResult.Unreachable

        override suspend fun unpair(): AppResult<Unit> = if (net.online) real.unpair() else offline()

        override suspend fun items(afterSeq: Long, limit: Int): AppResult<ItemsPage> {
            if (!net.online) return offline()
            net.pulls += afterSeq
            return real.items(afterSeq, limit)
        }

        override suspend fun postItem(request: PostItemRequest): AppResult<PostItemResponse> {
            if (!net.online) return offline()
            net.posts += request.id
            return real.postItem(request)
        }

        override suspend fun deleteItem(id: String): AppResult<PostItemResponse> =
            if (net.online) real.deleteItem(id) else offline()

        private fun maybeDrop(bytes: Long) {
            val limit = net.dropTransferAfter ?: return
            if (bytes >= limit) {
                net.dropTransferAfter = null
                throw IOException("connection dropped")
            }
        }

        override suspend fun uploadFile(
            id: String,
            size: Long,
            open: suspend () -> Source?,
            onProgress: (bytesSent: Long) -> Unit,
        ): AppResult<PostItemResponse> {
            if (!net.online) return offline()
            net.uploads += id
            net.uploadGate?.await()
            return real.uploadFile(id, size, open) { sent ->
                onProgress(sent)
                maybeDrop(sent)
            }
        }

        override suspend fun downloadFile(
            id: String,
            onProgress: (bytesReceived: Long, totalBytes: Long?) -> Unit,
            write: suspend (bytes: ByteArray, length: Int) -> Unit,
        ): AppResult<DownloadedFile> {
            if (!net.online) return offline()
            net.downloads += id
            var received = 0L
            return real.downloadFile(id, onProgress) { bytes, length ->
                write(bytes, length)
                if (received == 0L) net.downloadGate?.await()
                received += length
                maybeDrop(received)
            }
        }

        override suspend fun openEvents(deviceName: String?): AppResult<EventStream> {
            if (!net.online) return offline()
            val result = real.openEvents(deviceName)
            if (result is AppResult.Success) net.streams += result.value
            return result
        }
    }

    private class Harness(
        val desktop: ServerTestFixture,
        val phone: RoomItemRepository,
        val phoneFiles: LocalFileStore,
        val phoneFilesDir: File,
        val tracker: TransferTracker,
        val settings: SettingsStore,
        val pairing: DefaultPairingRepository,
        val factory: LinqApiFactory,
        val net: Network,
        val scope: CoroutineScope,
        val address: ServerAddress,
    ) {
        var engine = newEngine()

        fun newEngine() = SyncEngine(
            pairing, factory, phone, settings, phoneFiles, tracker, scope, ConsoleLogger,
            backoff = BackoffPolicy(initialMillis = 20, maxMillis = 200, jitterRatio = 0.0),
        )

        private var clock = 1_000L

        fun phoneItem(text: String) = Item(
            id = Uuid.random().toString(),
            createdAt = clock++,
            source = DeviceSource.PHONE,
            type = if (text.startsWith("https://")) ItemType.LINK else ItemType.TEXT,
            text = text,
            syncStatus = SyncStatus.PENDING,
        )

        fun desktopItem(text: String, localOnly: Boolean = false) = Item(
            id = Uuid.random().toString(),
            createdAt = clock++,
            source = DeviceSource.LAPTOP,
            type = ItemType.TEXT,
            text = text,
            syncStatus = SyncStatus.SYNCED,
            localOnly = localOnly,
        )

        suspend fun phoneCreates(text: String): Item = phoneItem(text).also {
            phone.insert(it)
            engine.kick()
        }

        /** A PENDING phone image that declares [size] bytes (its stored bytes are a small PNG). */
        suspend fun phoneItemWithDeclaredSize(size: Long): Item {
            val id = Uuid.random().toString()
            val stored = assertIs<AppResult.Success<StoredFile>>(
                phoneFiles.save(id, "huge.png", "image/png", Buffer().apply { write(TestImages.png()) }),
            ).value
            val item = Item(
                id = id,
                createdAt = clock++,
                source = DeviceSource.PHONE,
                type = ItemType.IMAGE,
                fileName = "huge.png",
                mimeType = "image/png",
                sizeBytes = size,
                localPath = stored.relativePath,
                syncStatus = SyncStatus.PENDING,
                fileStatus = FileStatus.READY,
            )
            phone.insert(item)
            engine.kick()
            return item
        }

        suspend fun desktopCreates(text: String, localOnly: Boolean = false): Item =
            desktopItem(text, localOnly).also { desktop.items.insert(it) }

        suspend fun awaitConnected() = waitUntil { engine.state.value == ConnectionState.CONNECTED }

        /** Stores [bytes] on the phone and queues an IMAGE item for upload. */
        suspend fun phoneImage(bytes: ByteArray, name: String = "shot.png", kick: Boolean = true): Item {
            val id = Uuid.random().toString()
            val stored = assertIs<AppResult.Success<StoredFile>>(phoneFiles.save(id, name, "image/png", Buffer().apply { write(bytes) })).value
            val item = Item(
                id = id,
                createdAt = clock++,
                source = DeviceSource.PHONE,
                type = ItemType.IMAGE,
                fileName = name,
                mimeType = "image/png",
                sizeBytes = stored.sizeBytes,
                localPath = stored.relativePath,
                syncStatus = SyncStatus.PENDING,
                fileStatus = FileStatus.READY,
            )
            phone.insert(item)
            if (kick) engine.kick()
            return item
        }

        /** Stores [bytes] on the desktop as a READY IMAGE item (numbered at insert, like a captured screenshot). */
        suspend fun desktopImage(bytes: ByteArray, name: String = "Screenshot.png"): Item {
            val id = Uuid.random().toString()
            val stored = assertIs<AppResult.Success<StoredFile>>(desktop.files.save(id, name, "image/png", Buffer().apply { write(bytes) })).value
            val item = Item(
                id = id,
                createdAt = clock++,
                source = DeviceSource.LAPTOP,
                type = ItemType.IMAGE,
                fileName = name,
                mimeType = "image/png",
                sizeBytes = stored.sizeBytes,
                localPath = stored.relativePath,
                syncStatus = SyncStatus.SYNCED,
                fileStatus = FileStatus.READY,
            )
            desktop.items.insert(item)
            return item
        }

        /** Stores [bytes] on the phone and queues a FILE (or [type]) item for upload. */
        suspend fun phoneSends(bytes: ByteArray, name: String, mime: String, type: ItemType = ItemType.FILE): Item {
            val id = Uuid.random().toString()
            val stored = assertIs<AppResult.Success<StoredFile>>(phoneFiles.save(id, name, mime, Buffer().apply { write(bytes) })).value
            val item = Item(
                id = id,
                createdAt = clock++,
                source = DeviceSource.PHONE,
                type = type,
                fileName = name,
                mimeType = mime,
                sizeBytes = stored.sizeBytes,
                localPath = stored.relativePath,
                syncStatus = SyncStatus.PENDING,
                fileStatus = FileStatus.READY,
            )
            phone.insert(item)
            engine.kick()
            return item
        }

        /** Stores [bytes] on the desktop as a READY FILE item (numbered at insert, like a dropped file). */
        suspend fun desktopSends(bytes: ByteArray, name: String, mime: String): Item {
            val id = Uuid.random().toString()
            val stored = assertIs<AppResult.Success<StoredFile>>(desktop.files.save(id, name, mime, Buffer().apply { write(bytes) })).value
            val item = Item(
                id = id,
                createdAt = clock++,
                source = DeviceSource.LAPTOP,
                type = ItemType.FILE,
                fileName = name,
                mimeType = mime,
                sizeBytes = stored.sizeBytes,
                localPath = stored.relativePath,
                syncStatus = SyncStatus.SYNCED,
                fileStatus = FileStatus.READY,
            )
            desktop.items.insert(item)
            return item
        }

        fun desktopFile(item: Item?): File? = item?.localPath?.let { desktop.filesDir.resolve(it) }?.takeIf { it.isFile }

        fun phoneFile(item: Item?): File? = item?.localPath?.let { phoneFilesDir.resolve(it) }?.takeIf { it.isFile }

        /** Files under the phone's store. Tolerates folders that vanish while it looks (deletes run concurrently). */
        fun phoneFilesOnDisk(): List<File> = buildList {
            fun visit(dir: File) {
                dir.listFiles()?.forEach { if (it.isFile) add(it) else if (it.isDirectory) visit(it) }
            }
            visit(phoneFilesDir)
        }
    }

    /**
     * IN_MEMORY uses `testApplication`. CIO and OKHTTP run the real server module on a loopback port with the real
     * client engines; they are used where the in-memory engine is not realistic (dropped connections, which break
     * its client for later calls, and streaming through real sockets).
     */
    private enum class Transport { IN_MEMORY, CIO, OKHTTP }

    private fun e2e(transport: Transport = Transport.IN_MEMORY, block: suspend Harness.() -> Unit) {
        val desktop = ServerTestFixture()
        val phoneDb = buildLinqDatabase(Room.inMemoryDatabaseBuilder<LinqDatabase>())
        val dir = Files.createTempDirectory("linq-e2e").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            when (transport) {
                Transport.IN_MEMORY -> testApplication {
                    application { linqModule(desktop.dependencies) }
                    val http = createClient { install(WebSockets) }
                    runHarness(desktop, phoneDb, dir, scope, http, ServerAddress("localhost", 80), block)
                }
                Transport.CIO, Transport.OKHTTP -> runBlocking {
                    val server = embeddedServer(io.ktor.server.cio.CIO, port = 0, host = "127.0.0.1") {
                        linqModule(desktop.dependencies)
                    }.start(wait = false)
                    val port = server.engine.resolvedConnectors().first().port
                    val engine = if (transport == Transport.CIO) io.ktor.client.engine.cio.CIO.create() else OkHttp.create()
                    val http = linqHttpClient(engine)
                    try {
                        runHarness(desktop, phoneDb, dir, scope, http, ServerAddress("127.0.0.1", port), block)
                    } finally {
                        http.close()
                        server.stop(0, 1_000)
                    }
                }
            }
        } finally {
            scope.cancel()
            phoneDb.close()
            desktop.close()
            dir.deleteRecursively()
        }
    }

    private suspend fun runHarness(
        desktop: ServerTestFixture,
        phoneDb: LinqDatabase,
        dir: File,
        scope: CoroutineScope,
        http: HttpClient,
        address: ServerAddress,
        block: suspend Harness.() -> Unit,
    ) {
        val net = Network()
        val factory = LinqApiFactory { target, token ->
            SwitchableApi(LinqApiClient(target, http, token?.let { value -> { value } }), net)
        }
        val settings = SettingsStore(
            createSettingsDataStore(dir.resolve("settings.preferences_pb").absolutePath, scope),
            defaultDeviceName = "Pixel",
        )
        val pairing = DefaultPairingRepository(settings, factory, ConsoleLogger)
        val pin = desktop.pairing.startPairing().pin
        assertIs<AppResult.Success<*>>(pairing.pair(address, pin))
        val phoneFilesDir = dir.resolve("phone-files")
        val phoneFiles = LocalFileStore(phoneFilesDir.absolutePath, DefaultAppDispatchers, freeSpace = { net.phoneFreeBytes })
        val phone = RoomItemRepository(phoneDb.itemDao(), phoneFiles, Clock { 5_000L }, zoneId = { "UTC" })
        val tracker = TransferTracker(Clock { System.currentTimeMillis() })
        val harness = Harness(desktop, phone, phoneFiles, phoneFilesDir, tracker, settings, pairing, factory, net, scope, address)
        harness.engine.start()
        try {
            harness.block()
        } finally {
            harness.engine.stop()
        }
    }

    @Test
    fun phoneItemReachesTheDesktopAndBecomesSynced() = e2e {
        awaitConnected()
        val item = phoneCreates("hello laptop")
        waitUntil { phone.get(item.id)?.syncStatus == SyncStatus.SYNCED }

        val onDesktop = desktop.items.get(item.id)
        assertEquals("hello laptop", onDesktop?.text)
        assertEquals(DeviceSource.PHONE, onDesktop?.source)
        assertEquals(onDesktop?.syncSeq, phone.get(item.id)?.syncSeq)
    }

    @Test
    fun desktopItemReachesThePhoneLiveOverTheWebSocket() = e2e {
        awaitConnected()
        val pullsBefore = net.pulls.size
        val item = desktopCreates("hello phone")
        waitUntil { phone.get(item.id) != null }

        val onPhone = phone.get(item.id)
        assertEquals("hello phone", onPhone?.text)
        assertEquals(DeviceSource.LAPTOP, onPhone?.source)
        assertEquals(SyncStatus.SYNCED, onPhone?.syncStatus)
        assertEquals(pullsBefore, net.pulls.size)
        waitUntil { settings.loadSyncCursor() == desktop.items.latestSeq() }
    }

    @Test
    fun linksSyncAsLinks() = e2e {
        awaitConnected()
        val item = phoneCreates("https://example.com/page")
        waitUntil { desktop.items.get(item.id) != null }
        assertEquals(ItemType.LINK, desktop.items.get(item.id)?.type)
    }

    @Test
    fun itemsCreatedOfflineAreQueuedAndFlushedInOrder() = e2e {
        awaitConnected()
        net.goOffline()
        waitUntil { engine.state.value != ConnectionState.CONNECTED }
        val queued = listOf(phoneCreates("one"), phoneCreates("two"), phoneCreates("three"))
        waitUntil { engine.state.value == ConnectionState.QUEUED }
        assertTrue(queued.all { desktop.items.get(it.id) == null })

        net.online = true
        engine.kick()
        waitUntil { queued.all { phone.get(it.id)?.syncStatus == SyncStatus.SYNCED } }
        val seqs = queued.map { desktop.items.get(it.id)?.syncSeq ?: 0 }
        assertEquals(seqs.sorted(), seqs)
        assertEquals(ConnectionState.CONNECTED, engine.state.value)
    }

    @Test
    fun desktopItemsCreatedWhileThePhoneWasAwayArrivePulledAfterReconnecting() = e2e {
        awaitConnected()
        net.goOffline()
        waitUntil { engine.state.value != ConnectionState.CONNECTED }
        val missed = (1..5).map { desktopCreates("missed $it") }
        delay(100)
        assertTrue(missed.none { phone.get(it.id) != null })

        net.online = true
        engine.kick()
        waitUntil { missed.all { phone.get(it.id) != null } }
        waitUntil { settings.loadSyncCursor() == desktop.items.latestSeq() }
    }

    @Test
    fun deletesPropagateBothWaysAndTombstonesAreNeverResurrected() = e2e {
        awaitConnected()
        val fromDesktop = desktopCreates("delete me on the desktop")
        val fromPhone = phoneCreates("delete me on the phone")
        waitUntil { phone.get(fromDesktop.id) != null && phone.get(fromPhone.id)?.syncStatus == SyncStatus.SYNCED }

        desktop.items.delete(fromDesktop.id)
        waitUntil { phone.get(fromDesktop.id)?.isDeleted == true }
        assertTrue(phone.observeAll().first().none { it.id == fromDesktop.id })

        phone.delete(fromPhone.id)
        engine.kick()
        waitUntil { desktop.items.get(fromPhone.id)?.isDeleted == true }
        waitUntil { phone.get(fromPhone.id)?.syncStatus == SyncStatus.SYNCED }

        assertEquals(ApplyResult.UNCHANGED, phone.applyRemote(fromDesktop.copy(syncSeq = 1)))
        val token = assertIs<PairingState.Paired>(pairing.pairingState.first()).info.token
        val lateApi = factory.create(address, token)
        lateApi.postItem(PostItemRequest(fromPhone.id, fromPhone.createdAt, "TEXT", "resurrect?"))
        assertTrue(desktop.items.get(fromPhone.id)?.isDeleted == true)
        assertTrue(phone.get(fromDesktop.id)?.isDeleted == true)
    }

    @Test
    fun anItemCreatedAndDeletedOfflineIsNeverSent() = e2e {
        awaitConnected()
        net.goOffline()
        val ghost = phoneCreates("never sent")
        phone.delete(ghost.id)
        net.online = true
        engine.kick()
        val marker = phoneCreates("after the ghost")
        waitUntil { phone.get(marker.id)?.syncStatus == SyncStatus.SYNCED }
        assertTrue(ghost.id !in net.posts)
        assertNull(desktop.items.get(ghost.id))
        assertEquals(SyncStatus.SYNCED, phone.get(ghost.id)?.syncStatus)
    }

    @Test
    fun echoesAreNoOpsTheCursorIgnoresAcksAndPersistsAcrossRestarts() = e2e {
        awaitConnected()
        val desktopItem = desktopCreates("from desktop")
        waitUntil { phone.get(desktopItem.id) != null }
        val cursorAfterEvent = settings.loadSyncCursor()

        val own = phoneCreates("from phone")
        waitUntil { phone.get(own.id)?.syncStatus == SyncStatus.SYNCED }
        assertEquals(1, phone.observeAll().first().count { it.id == own.id })
        assertEquals(1, desktop.items.observeAll().first().count { it.id == own.id })
        val ownSeq = phone.get(own.id)?.syncSeq ?: 0
        assertTrue(ownSeq > cursorAfterEvent)
        waitUntil { settings.loadSyncCursor() == desktop.items.latestSeq() }

        engine.stop()
        val cursorBeforeRestart = settings.loadSyncCursor()
        val pullsBefore = net.pulls.size
        engine = newEngine()
        engine.start()
        awaitConnected()
        assertEquals(cursorBeforeRestart, net.pulls[pullsBefore])
        assertEquals(1, phone.observeAll().first().count { it.id == desktopItem.id })
    }

    @Test
    fun permanentlyRejectedItemsFailAndOthersStillFlow() = e2e {
        awaitConnected()
        val tooBig = phoneCreates("a".repeat(1024 * 1024 + 1))
        val fine = phoneCreates("fine")
        waitUntil { phone.get(fine.id)?.syncStatus == SyncStatus.SYNCED }
        waitUntil { phone.get(tooBig.id)?.syncStatus == SyncStatus.FAILED }
        assertNull(desktop.items.get(tooBig.id))
        assertEquals(ConnectionState.CONNECTED, engine.state.value)
    }

    @Test
    fun unpairingOnTheDesktopClearsThePhonePairing() = e2e {
        awaitConnected()
        val deviceId = settings.ensureDeviceId()
        val controller = DesktopPairingController(
            ServerController(MutableStateFlow(null), {}, desktop.dependencies, ConsoleLogger),
            desktop.pairing,
            desktop.devices,
            desktop.connectedPhones,
            scope,
            TestDispatchers,
        ) { emptyList() }
        controller.unpair(deviceId)
        waitUntil { settings.pairing.first() == null }
        assertTrue(pairing.revokedNotice.value)
        waitUntil { engine.state.value == ConnectionState.OFFLINE }
        // The server notices the closed socket on its own coroutine, shortly after the phone does.
        waitUntil { desktop.connectedPhones.ids.value.isEmpty() }
    }

    @Test
    fun localOnlySamplesNeverReachThePhone() = e2e {
        awaitConnected()
        val sample = desktopCreates("sample", localOnly = true)
        val real = desktopCreates("real")
        waitUntil { phone.get(real.id) != null }
        assertNull(phone.get(sample.id))
    }

    @Test
    fun thePhoneNameIsSentOnConnect() = e2e {
        awaitConnected()
        settings.setDeviceName("Renamed Pixel")
        net.goOffline()
        net.online = true
        engine.kick()
        waitUntil { desktop.realDevices.getAll().single().deviceName == "Renamed Pixel" }
    }

    @Test
    fun aNewDesktopItemIsAnnouncedOnceAndDuplicatesAreSilent() = e2e {
        awaitConnected()
        val batches = CopyOnWriteArrayList<IncomingBatch>()
        val collector = scope.launch { engine.incoming.collect { batches += it } }
        delay(50)
        val item = desktopCreates("ping")
        waitUntil { batches.isNotEmpty() }
        delay(200)
        assertEquals(listOf(listOf(item.id)), batches.map { batch -> batch.items.map { it.id } })

        net.goOffline()
        net.online = true
        engine.kick()
        awaitConnected()
        phoneCreates("own item, echoed back")
        delay(300)
        assertEquals(1, batches.size)
        collector.cancel()
    }

    @Test
    fun aPhoneImageReachesTheDesktopByteForByteWithAThumbnail() = e2e {
        awaitConnected()
        val png = TestImages.png(300, 200)
        val item = phoneImage(png)
        waitUntil { phone.get(item.id)?.syncStatus == SyncStatus.SYNCED }

        val onDesktop = assertNotNull(desktop.items.get(item.id))
        assertEquals(FileStatus.READY, onDesktop.fileStatus)
        assertEquals(TestImages.sha256(png), TestImages.sha256(assertNotNull(desktopFile(onDesktop)).readBytes()))
        assertTrue(desktop.filesDir.resolve("${item.id}/${item.id}.thumb.jpg").isFile)
        assertEquals(onDesktop.syncSeq, phone.get(item.id)?.syncSeq)
        assertEquals(listOf(item.id), net.uploads.toList())
    }

    @Test
    fun aDesktopImageArrivesAsAPlaceholderThenReadyAndIsAnnouncedOnce() = e2e {
        awaitConnected()
        val batches = CopyOnWriteArrayList<IncomingBatch>()
        val collector = scope.launch { engine.incoming.collect { batches += it } }
        delay(50)
        val gate = CompletableDeferred<Unit>()
        net.downloadGate = gate
        val png = TestImages.png(500, 400, seed = 9)
        val item = desktopImage(png)

        waitUntil { phone.get(item.id)?.fileStatus == FileStatus.MISSING }
        assertTrue(phone.observeAll().first().any { it.id == item.id })
        waitUntil { tracker.transfers.value.containsKey(item.id) }
        assertTrue(batches.isEmpty())

        gate.complete(Unit)
        waitUntil { phone.get(item.id)?.fileStatus == FileStatus.READY }
        val onPhone = assertNotNull(phone.get(item.id))
        assertEquals(TestImages.sha256(png), TestImages.sha256(assertNotNull(phoneFile(onPhone)).readBytes()))
        assertTrue(phoneFilesDir.resolve("${item.id}/${item.id}.thumb.jpg").isFile)
        waitUntil { batches.isNotEmpty() }
        delay(200)
        assertEquals(listOf(listOf(item.id)), batches.map { batch -> batch.items.map { it.id } })
        assertEquals(FileStatus.READY, batches.single().items.single().fileStatus)
        waitUntil { tracker.transfers.value.isEmpty() }
        collector.cancel()
    }

    @Test
    fun queuedImagesFlushInOrderAndTextOvertakesABigUpload() = e2e {
        awaitConnected()
        net.goOffline()
        waitUntil { engine.state.value != ConnectionState.CONNECTED }
        val images = (1..3).map { phoneImage(TestImages.png(40, 40, seed = it), name = "img$it.png") }
        waitUntil { engine.state.value == ConnectionState.QUEUED }
        net.online = true
        engine.kick()
        waitUntil { images.all { phone.get(it.id)?.syncStatus == SyncStatus.SYNCED } }
        val seqs = images.map { desktop.items.get(it.id)?.syncSeq ?: 0 }
        assertEquals(seqs.sorted(), seqs)

        val gate = CompletableDeferred<Unit>()
        net.uploadGate = gate
        val big = phoneImage(TestImages.bigPngLike(8 * 1024 * 1024))
        waitUntil { big.id in net.uploads }
        val text = phoneCreates("text after the big image")
        waitUntil { phone.get(text.id)?.syncStatus == SyncStatus.SYNCED }
        assertEquals(SyncStatus.PENDING, phone.get(big.id)?.syncStatus)
        gate.complete(Unit)
        waitUntil { phone.get(big.id)?.syncStatus == SyncStatus.SYNCED }
    }

    @Test
    fun aDroppedUploadIsResumedByAnotherPutAfterReconnecting() = e2e(Transport.CIO) {
        awaitConnected()
        net.dropTransferAfter = 1024L * 1024
        val bytes = TestImages.bigPngLike(3 * 1024 * 1024)
        val item = phoneImage(bytes)
        waitUntil { phone.get(item.id)?.syncStatus == SyncStatus.SYNCED }
        assertEquals(2, net.uploads.count { it == item.id })
        assertEquals(TestImages.sha256(bytes), TestImages.sha256(assertNotNull(desktopFile(desktop.items.get(item.id))).readBytes()))
    }

    @Test
    fun aDroppedDownloadIsRetriedAfterReconnecting() = e2e(Transport.CIO) {
        awaitConnected()
        net.dropTransferAfter = 1024L * 1024
        val bytes = TestImages.bigPngLike(3 * 1024 * 1024, seed = 11)
        val item = desktopImage(bytes)
        waitUntil { phone.get(item.id)?.fileStatus == FileStatus.READY }
        assertTrue(net.downloads.count { it == item.id } >= 2)
        assertEquals(TestImages.sha256(bytes), TestImages.sha256(assertNotNull(phoneFile(phone.get(item.id))).readBytes()))
        assertEquals(1, phoneFilesOnDisk().count { !it.name.endsWith(".thumb.jpg") })
    }

    @Test
    fun deletingAnImageDuringItsDownloadCancelsCleanly() = e2e {
        awaitConnected()
        val gate = CompletableDeferred<Unit>()
        net.downloadGate = gate
        val item = desktopImage(TestImages.bigPngLike(2 * 1024 * 1024, seed = 5))
        waitUntil { tracker.transfers.value.containsKey(item.id) }
        desktop.items.delete(item.id)
        waitUntil { phone.get(item.id)?.isDeleted == true }
        waitUntil { tracker.transfers.value.isEmpty() }
        gate.complete(Unit)
        delay(200)
        assertEquals(emptyList(), phoneFilesOnDisk())
        assertTrue(phone.observeAll().first().none { it.id == item.id })
    }

    @Test
    fun twoDownloadsRunInParallel() = e2e {
        awaitConnected()
        val gate = CompletableDeferred<Unit>()
        net.downloadGate = gate
        val first = desktopImage(TestImages.bigPngLike(1024 * 1024, seed = 1))
        val second = desktopImage(TestImages.bigPngLike(1024 * 1024, seed = 2))
        waitUntil { tracker.transfers.value.keys == setOf(first.id, second.id) }
        gate.complete(Unit)
        waitUntil { listOf(first, second).all { phone.get(it.id)?.fileStatus == FileStatus.READY } }
    }

    @Test
    fun twentyFourMegabytesStreamBothWaysOverRealCioSockets() = e2e(Transport.CIO) { streamTwentyFourMegabytes() }

    @Test
    fun twentyFourMegabytesStreamBothWaysWithOkHttp() = e2e(Transport.OKHTTP) { streamTwentyFourMegabytes() }

    @Test
    fun twentyFourMegabytesStreamBothWays() = e2e { streamTwentyFourMegabytes() }

    private suspend fun Harness.streamTwentyFourMegabytes() {
        awaitConnected()
        val size = 24 * 1024 * 1024
        val up = TestImages.bigPngLike(size, seed = 21)
        val down = TestImages.bigPngLike(size, seed = 22)
        val fromPhone = phoneImage(up)
        val fromDesktop = desktopImage(down)
        waitUntil { phone.get(fromPhone.id)?.syncStatus == SyncStatus.SYNCED }
        waitUntil { phone.get(fromDesktop.id)?.fileStatus == FileStatus.READY }
        assertEquals(TestImages.sha256(up), TestImages.sha256(assertNotNull(desktopFile(desktop.items.get(fromPhone.id))).readBytes()))
        assertEquals(TestImages.sha256(down), TestImages.sha256(assertNotNull(phoneFile(phone.get(fromDesktop.id))).readBytes()))
    }

    @Test
    fun permanentlyRejectedImagesFailAndLaterOnesStillGo() = e2e {
        awaitConnected()
        val notAnImage = phoneImage("plain text pretending to be a png".encodeToByteArray(), name = "fake.png")
        val tooBig = phoneItemWithDeclaredSize(26L * 1024 * 1024)
        val good = phoneImage(TestImages.png(), name = "good.png")
        waitUntil { phone.get(good.id)?.syncStatus == SyncStatus.SYNCED }
        waitUntil { phone.get(notAnImage.id)?.syncStatus == SyncStatus.FAILED }
        waitUntil { phone.get(tooBig.id)?.syncStatus == SyncStatus.FAILED }
        assertEquals("unsupported_media_type", tracker.failures.value[notAnImage.id])
        assertEquals("file_too_large", tracker.failures.value[tooBig.id])
    }

    @Test
    fun aDeletedImageIsNeverResurrectedOrDownloadedAgain() = e2e {
        awaitConnected()
        val item = desktopImage(TestImages.png(30, 30, seed = 4))
        waitUntil { phone.get(item.id)?.fileStatus == FileStatus.READY }
        desktop.items.delete(item.id)
        waitUntil { phone.get(item.id)?.isDeleted == true }
        waitUntil { phoneFilesOnDisk().isEmpty() }
        val downloadsBefore = net.downloads.size
        assertEquals(ApplyResult.UNCHANGED, phone.applyRemote(item.copy(syncStatus = SyncStatus.SYNCED, fileStatus = FileStatus.MISSING)))
        net.goOffline()
        net.online = true
        engine.kick()
        awaitConnected()
        delay(200)
        assertEquals(downloadsBefore, net.downloads.size)
        assertTrue(phone.get(item.id)?.isDeleted == true)
    }

    @Test
    fun theDesktopIncomingHookFiresOnceWhenThePhoneImageIsComplete() = e2e {
        awaitConnected()
        val announced = CopyOnWriteArrayList<String>()
        val collector = scope.launch { desktop.dependencies.phoneItems.incomingFromPhone.collect { batch -> announced += batch.map { it.id } } }
        delay(50)
        val item = phoneImage(TestImages.png())
        waitUntil { phone.get(item.id)?.syncStatus == SyncStatus.SYNCED }
        delay(200)
        assertEquals(listOf(item.id), announced.toList())
        collector.cancel()
    }

    @Test
    fun theDesktopKnowsThePhoneIsOnline() = e2e {
        awaitConnected()
        val deviceId = settings.ensureDeviceId()
        waitUntil { desktop.connectedPhones.ids.value == setOf(deviceId) }
        net.goOffline()
        waitUntil { desktop.connectedPhones.ids.value.isEmpty() }
    }

    @Test
    fun aPdfGoesBothWaysByteIdenticalWithItsTypeKept() = e2e {
        awaitConnected()
        val up = TestImages.pseudoPdf(700_000, seed = 1)
        val down = TestImages.pseudoPdf(900_000, seed = 2)
        val fromPhone = phoneSends(up, "scan.pdf", "application/pdf")
        val fromDesktop = desktopSends(down, "Quarterly report.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
        waitUntil { phone.get(fromPhone.id)?.syncStatus == SyncStatus.SYNCED }
        waitUntil { phone.get(fromDesktop.id)?.fileStatus == FileStatus.READY }

        val onDesktop = assertNotNull(desktop.items.get(fromPhone.id))
        assertEquals(ItemType.FILE, onDesktop.type)
        assertEquals("application/pdf", onDesktop.mimeType)
        assertEquals(TestImages.sha256(up), TestImages.sha256(assertNotNull(desktopFile(onDesktop)).readBytes()))
        val onPhone = assertNotNull(phone.get(fromDesktop.id))
        assertEquals(ItemType.FILE, onPhone.type)
        assertEquals("Quarterly report.docx", onPhone.fileName)
        assertEquals(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            onPhone.mimeType,
            "the metadata type wins over the octet-stream download header",
        )
        assertEquals(TestImages.sha256(down), TestImages.sha256(assertNotNull(phoneFile(onPhone)).readBytes()))
        assertTrue(phoneFilesOnDisk().none { it.name.endsWith(".thumb.jpg") }, "files get no thumbnail")
    }

    @Test
    fun aDesktopFileIsAnnouncedOnceWhenReady() = e2e {
        awaitConnected()
        val batches = CopyOnWriteArrayList<IncomingBatch>()
        val collector = scope.launch { engine.incoming.collect { batches += it } }
        delay(50)
        val item = desktopSends(TestImages.pseudoPdf(50_000), "notes.pdf", "application/pdf")
        waitUntil { batches.isNotEmpty() }
        delay(200)
        val announced = batches.single().items.single()
        assertEquals(item.id, announced.id)
        assertEquals(FileStatus.READY, announced.fileStatus)
        collector.cancel()
    }

    @Test
    fun aMixedOfflineQueueSendsTextFirstThenEverything() = e2e {
        awaitConnected()
        net.goOffline()
        waitUntil { engine.state.value != ConnectionState.CONNECTED }
        val file = phoneSends(TestImages.pseudoPdf(2 * 1024 * 1024), "big.pdf", "application/pdf")
        val image = phoneImage(TestImages.png(60, 60), kick = false)
        val text = phoneCreates("written last, sent first")
        waitUntil { engine.state.value == ConnectionState.QUEUED }

        val gate = CompletableDeferred<Unit>()
        net.uploadGate = gate
        net.online = true
        engine.kick()
        waitUntil { phone.get(text.id)?.syncStatus == SyncStatus.SYNCED }
        assertEquals(SyncStatus.PENDING, phone.get(file.id)?.syncStatus)
        assertEquals(SyncStatus.PENDING, phone.get(image.id)?.syncStatus)
        gate.complete(Unit)
        waitUntil { listOf(file, image).all { phone.get(it.id)?.syncStatus == SyncStatus.SYNCED } }
        val textSeq = assertNotNull(desktop.items.get(text.id)?.syncSeq)
        assertTrue(listOf(file, image).all { (desktop.items.get(it.id)?.syncSeq ?: 0) > textSeq })
        assertEquals(listOf(file.id, image.id), net.uploads.distinct(), "files keep their order")
    }

    @Test
    fun aDroppedFileUploadStartsAgainAfterReconnecting() = e2e(Transport.CIO) {
        awaitConnected()
        net.dropTransferAfter = 1024L * 1024
        val bytes = TestImages.pseudoPdf(4 * 1024 * 1024, seed = 3)
        val item = phoneSends(bytes, "manual.pdf", "application/pdf")
        waitUntil { phone.get(item.id)?.syncStatus == SyncStatus.SYNCED }
        assertEquals(2, net.uploads.count { it == item.id })
        assertEquals(TestImages.sha256(bytes), TestImages.sha256(assertNotNull(desktopFile(desktop.items.get(item.id))).readBytes()))
    }

    @Test
    fun aDroppedFileDownloadStartsAgainAfterReconnecting() = e2e(Transport.CIO) {
        awaitConnected()
        net.dropTransferAfter = 1024L * 1024
        val bytes = TestImages.pseudoPdf(4 * 1024 * 1024, seed = 4)
        val item = desktopSends(bytes, "backup.zip", "application/zip")
        waitUntil { phone.get(item.id)?.fileStatus == FileStatus.READY }
        assertTrue(net.downloads.count { it == item.id } >= 2)
        assertEquals(TestImages.sha256(bytes), TestImages.sha256(assertNotNull(phoneFile(phone.get(item.id))).readBytes()))
        assertEquals(1, phoneFilesOnDisk().size, "no partial file is left from the dropped attempt")
    }

    @Test
    fun deletingAFileDuringItsDownloadCancelsAndRemovesThePartial() = e2e {
        awaitConnected()
        val gate = CompletableDeferred<Unit>()
        net.downloadGate = gate
        val item = desktopSends(TestImages.pseudoPdf(3 * 1024 * 1024), "slides.pptx", "application/octet-stream")
        waitUntil { tracker.transfers.value.containsKey(item.id) }
        desktop.items.delete(item.id)
        waitUntil { phone.get(item.id)?.isDeleted == true }
        waitUntil { tracker.transfers.value.isEmpty() }
        gate.complete(Unit)
        delay(200)
        assertEquals(emptyList(), phoneFilesOnDisk())
        assertTrue(phone.observeAll().first().none { it.id == item.id })
    }

    @Test
    fun deletingAFileDuringItsUploadStopsItAndLeavesNoGhostOnTheDesktop() = e2e {
        awaitConnected()
        val gate = CompletableDeferred<Unit>()
        net.uploadGate = gate
        val item = phoneSends(TestImages.pseudoPdf(2 * 1024 * 1024), "draft.pdf", "application/pdf")
        waitUntil { item.id in net.uploads }
        phone.delete(item.id)
        engine.kick()
        gate.complete(Unit)
        waitUntil { phone.get(item.id)?.syncStatus == SyncStatus.SYNCED }
        delay(200)
        assertTrue(desktop.items.observeAll().first().none { it.id == item.id })
        assertTrue(desktop.items.get(item.id)?.let { it.isDeleted || it.fileStatus == FileStatus.MISSING } ?: true)
        assertEquals(emptyList(), phoneFilesOnDisk())
    }

    @Test
    fun lowStorageFailsOneDownloadWithoutBlockingTheOthers() = e2e {
        awaitConnected()
        net.phoneFreeBytes = 50L * 1024 * 1024 + 1024 * 1024
        val big = desktopSends(TestImages.pseudoPdf(2 * 1024 * 1024, seed = 5), "video.mp4", "video/mp4")
        val small = desktopSends(TestImages.pseudoPdf(100_000, seed = 6), "small.txt", "text/plain")
        waitUntil { phone.get(small.id)?.fileStatus == FileStatus.READY }
        waitUntil { phone.get(big.id)?.fileStatus == FileStatus.FAILED }
        assertEquals(ErrorCodes.INSUFFICIENT_STORAGE, tracker.failures.value[big.id])
        assertEquals(1, phoneFilesOnDisk().size)
        net.phoneFreeBytes = null
        assertTrue(phone.markFileMissing(big.id))
        net.goOffline()
        net.online = true
        engine.kick()
        waitUntil { phone.get(big.id)?.fileStatus == FileStatus.READY }
    }

    @Test
    fun aPhoneFileOverTheCapFailsAndLeavesNothingOnTheDesktop() = e2e {
        awaitConnected()
        // The phone store itself refuses more than 25 MB, so the item only declares the bigger size.
        val stored = phoneSends(ByteArray(1_000), "huge.bin", "application/octet-stream")
        phone.delete(stored.id)
        val item = stored.copy(id = Uuid.random().toString(), sizeBytes = 25L * 1024 * 1024 + 1, localPath = null)
        val path = assertIs<AppResult.Success<StoredFile>>(phoneFiles.save(item.id, "huge.bin", null, Buffer().apply { write(ByteArray(10)) })).value
        phone.insert(item.copy(localPath = path.relativePath))
        engine.kick()
        waitUntil { phone.get(item.id)?.syncStatus == SyncStatus.FAILED }
        assertEquals(ErrorCodes.FILE_TOO_LARGE, tracker.failures.value[item.id])
        assertEquals(null, desktop.items.get(item.id))
        assertTrue(desktop.filesDir.walkTopDown().none { it.isFile })
    }

    @Test
    fun retryAfterTheLaptopRanOutOfStorageSendsImagesAndFilesAgain() = e2e {
        awaitConnected()
        desktop.freeBytes = 0L
        val image = phoneImage(TestImages.png(), name = "shot.png")
        val file = phoneSends(TestImages.pseudoPdf(50_000, seed = 9), "doc.pdf", "application/pdf")
        waitUntil { phone.get(image.id)?.syncStatus == SyncStatus.FAILED }
        waitUntil { phone.get(file.id)?.syncStatus == SyncStatus.FAILED }
        assertEquals(ErrorCodes.INSUFFICIENT_STORAGE, tracker.failures.value[file.id])

        // What the Retry button does: clear the failure, set the item back to PENDING and kick the engine.
        desktop.freeBytes = null
        listOf(image.id, file.id).forEach { id ->
            tracker.clearFailure(id)
            assertTrue(phone.markPending(id))
        }
        engine.kick()
        waitUntil { phone.get(image.id)?.syncStatus == SyncStatus.SYNCED }
        waitUntil { phone.get(file.id)?.syncStatus == SyncStatus.SYNCED }
        assertNotNull(desktopFile(desktop.items.get(file.id)))
        assertNotNull(desktopFile(desktop.items.get(image.id)))
    }
}

private suspend fun waitUntil(condition: suspend () -> Boolean) = withTimeout(10_000) {
    while (!condition()) delay(10)
}
