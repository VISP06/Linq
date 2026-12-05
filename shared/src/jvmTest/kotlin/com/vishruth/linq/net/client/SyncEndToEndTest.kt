package com.vishruth.linq.net.client

import androidx.room.Room
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.TestDispatchers
import com.vishruth.linq.data.ApplyResult
import com.vishruth.linq.data.DefaultPairingRepository
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.data.LinqDatabase
import com.vishruth.linq.data.PairingState
import com.vishruth.linq.data.RoomItemRepository
import com.vishruth.linq.data.SettingsStore
import com.vishruth.linq.data.buildLinqDatabase
import com.vishruth.linq.data.createSettingsDataStore
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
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
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.server.testing.testApplication
import java.nio.file.Files
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.uuid.Uuid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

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
        val settings: SettingsStore,
        val pairing: DefaultPairingRepository,
        val factory: LinqApiFactory,
        val net: Network,
        val scope: CoroutineScope,
    ) {
        var engine = newEngine()

        fun newEngine() = SyncEngine(
            pairing, factory, phone, settings, scope, ConsoleLogger,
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

        suspend fun desktopCreates(text: String, localOnly: Boolean = false): Item =
            desktopItem(text, localOnly).also { desktop.items.insert(it) }

        suspend fun awaitConnected() = waitUntil { engine.state.value == ConnectionState.CONNECTED }
    }

    private fun e2e(block: suspend Harness.() -> Unit) {
        val desktop = ServerTestFixture()
        val phoneDb = buildLinqDatabase(Room.inMemoryDatabaseBuilder<LinqDatabase>())
        val dir = Files.createTempDirectory("linq-e2e").toFile()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            testApplication {
                application { linqModule(desktop.dependencies) }
                val http = createClient { install(WebSockets) }
                val net = Network()
                val factory = LinqApiFactory { address, token ->
                    SwitchableApi(LinqApiClient(address, http, token?.let { value -> { value } }), net)
                }
                val settings = SettingsStore(
                    createSettingsDataStore(dir.resolve("settings.preferences_pb").absolutePath, scope),
                    defaultDeviceName = "Pixel",
                )
                val pairing = DefaultPairingRepository(settings, factory, ConsoleLogger)
                val pin = desktop.pairing.startPairing().pin
                assertIs<AppResult.Success<*>>(pairing.pair(ServerAddress("localhost", 80), pin))
                val phone = RoomItemRepository(phoneDb.itemDao(), FakeFileStore(), Clock { 5_000L }, zoneId = { "UTC" })
                val harness = Harness(desktop, phone, settings, pairing, factory, net, scope)
                harness.engine.start()
                harness.block()
                harness.engine.stop()
            }
        } finally {
            scope.cancel()
            phoneDb.close()
            desktop.close()
            dir.deleteRecursively()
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
        val lateApi = factory.create(ServerAddress("localhost", 80), token)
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
        assertTrue(desktop.connectedPhones.ids.value.isEmpty())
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
    fun theDesktopKnowsThePhoneIsOnline() = e2e {
        awaitConnected()
        val deviceId = settings.ensureDeviceId()
        waitUntil { desktop.connectedPhones.ids.value == setOf(deviceId) }
        net.goOffline()
        waitUntil { desktop.connectedPhones.ids.value.isEmpty() }
    }
}

private suspend fun waitUntil(condition: suspend () -> Boolean) = withTimeout(10_000) {
    while (!condition()) delay(10)
}
