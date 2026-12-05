package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.data.FakeItemRepository
import com.vishruth.linq.data.FakePairingRepository
import com.vishruth.linq.data.FakeSyncSettings
import com.vishruth.linq.data.PairingInfo
import com.vishruth.linq.data.PairingState
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.ItemDto
import com.vishruth.linq.net.ItemsPage
import com.vishruth.linq.net.PostItemResponse
import com.vishruth.linq.net.WsEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class SyncEngineTest {
    private val info = PairingInfo("10.0.2.2", 48721, "token", "LAPTOP")
    private val factory = FakeLinqApiFactory()
    private val api = factory.api
    private val repository = FakeItemRepository()
    private val settings = FakeSyncSettings()
    private val pairing = FakePairingRepository(initial = info)
    private val files = FakeFileStore()

    private suspend fun TestScope.started(): SyncEngine {
        api.now = { testScheduler.currentTime }
        val engine = SyncEngine(
            pairing, factory, repository, settings, files, TransferTracker(Clock { testScheduler.currentTime }),
            backgroundScope, ConsoleLogger,
            backoff = BackoffPolicy(jitterRatio = 0.0),
        )
        engine.start()
        runCurrent()
        return engine
    }

    private fun item(id: String, status: SyncStatus = SyncStatus.PENDING, seq: Long? = null, deletedAt: Long? = null) =
        Item(id, 10, DeviceSource.PHONE, ItemType.TEXT, text = "t-$id", syncStatus = status, syncSeq = seq, deletedAt = deletedAt)

    @Test
    fun connectsPullsAndBecomesConnected() = runTest {
        val engine = started()
        assertEquals(ConnectionState.CONNECTED, engine.state.value)
        assertEquals(listOf("open", "items:0"), api.calls)
        assertEquals(ServerAddress("10.0.2.2", 48721) to "token", factory.created.single())
    }

    @Test
    fun doesNothingWhileUnpaired() = runTest {
        pairing.state.value = PairingState.Unpaired
        val engine = started()
        advanceTimeBy(60_000)
        assertTrue(api.calls.isEmpty())
        assertEquals(ConnectionState.OFFLINE, engine.state.value)
    }

    @Test
    fun backoffDoublesUpTo30SecondsAndResetsAfterASuccessfulConnect() = runTest {
        api.openFailure = AppResult.Failure(ApiError.Unreachable)
        val engine = started()
        advanceTimeBy(100_000)
        runCurrent()
        assertEquals(listOf(0L, 1_000L, 3_000L, 7_000L, 15_000L, 31_000L, 61_000L, 91_000L), api.openTimes)
        assertEquals(ConnectionState.OFFLINE, engine.state.value)

        api.openFailure = null
        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(ConnectionState.CONNECTED, engine.state.value)

        api.openFailure = AppResult.Failure(ApiError.Timeout)
        val disconnectedAt = testScheduler.currentTime
        api.streams.last().disconnect()
        runCurrent()
        advanceTimeBy(4_000)
        runCurrent()
        assertEquals(listOf(disconnectedAt + 1_000, disconnectedAt + 3_000), api.openTimes.takeLast(2))
    }

    @Test
    fun kickRetriesImmediately() = runTest {
        api.openFailure = AppResult.Failure(ApiError.Unreachable)
        val engine = started()
        advanceTimeBy(20_000)
        runCurrent()
        val before = api.openTimes.size
        api.openFailure = null
        engine.kick()
        runCurrent()
        assertEquals(before + 1, api.openTimes.size)
        assertEquals(ConnectionState.CONNECTED, engine.state.value)
    }

    @Test
    fun offlineWithPendingItemsIsQueued() = runTest {
        api.openFailure = AppResult.Failure(ApiError.Unreachable)
        val engine = started()
        assertEquals(ConnectionState.OFFLINE, engine.state.value)
        repository.insert(item("a"))
        runCurrent()
        assertEquals(ConnectionState.QUEUED, engine.state.value)
    }

    @Test
    fun unauthorizedOnConnectClearsThePairingOnce() = runTest {
        api.openFailure = AppResult.Failure(ApiError.Unauthorized)
        started()
        advanceTimeBy(120_000)
        assertEquals(1, pairing.revokeCalls)
        assertEquals(1, api.openTimes.size)
        assertEquals(PairingState.Unpaired, pairing.state.value)
        assertTrue(pairing.revokedNotice.value)
    }

    @Test
    fun unauthorizedWhilePushingClearsThePairingOnce() = runTest {
        api.nextPost = { AppResult.Failure(ApiError.Unauthorized) }
        repository.insert(item("a"))
        started()
        advanceTimeBy(120_000)
        assertEquals(1, pairing.revokeCalls)
        assertEquals(PairingState.Unpaired, pairing.state.value)
    }

    @Test
    fun postAckSetsTheSequenceButNeverTheCursor() = runTest {
        api.nextPost = { AppResult.Success(PostItemResponse(it.id, 77)) }
        repository.insert(item("a"))
        started()
        assertEquals(77, repository.get("a")?.syncSeq)
        assertEquals(SyncStatus.SYNCED, repository.get("a")?.syncStatus)
        assertEquals(0, settings.cursor)
        assertTrue(settings.savedCursors.isEmpty())
    }

    @Test
    fun pullAndEventsAdvanceTheCursor() = runTest {
        api.nextItems = AppResult.Success(
            ItemsPage(listOf(ItemDto("r1", 1, "LAPTOP", "TEXT", "hi", syncSeq = 4)), latestSeq = 4, hasMore = false),
        )
        started()
        assertEquals(4, settings.cursor)
        assertEquals("hi", repository.get("r1")?.text)

        api.streams.last().emit(WsEvent.ItemCreated(ItemDto("r2", 2, "LAPTOP", "LINK", "https://x.y", syncSeq = 5)))
        runCurrent()
        assertEquals(5, settings.cursor)
        assertEquals(SyncStatus.SYNCED, repository.get("r2")?.syncStatus)
    }

    @Test
    fun permanentErrorsMarkFailedAndOtherItemsStillFlow() = runTest {
        api.nextPost = { request ->
            if (request.id == "bad") AppResult.Failure(ApiError.Server("payload_too_large")) else AppResult.Success(PostItemResponse(request.id, 3))
        }
        repository.insert(item("bad"))
        repository.insert(item("good").copy(createdAt = 20))
        started()
        assertEquals(SyncStatus.FAILED, repository.get("bad")?.syncStatus)
        assertEquals(SyncStatus.SYNCED, repository.get("good")?.syncStatus)
    }

    @Test
    fun networkErrorWhilePushingKeepsTheItemPendingAndReconnects() = runTest {
        api.nextPost = { AppResult.Failure(ApiError.Timeout) }
        repository.insert(item("a"))
        val engine = started()
        assertEquals(SyncStatus.PENDING, repository.get("a")?.syncStatus)
        assertEquals(ConnectionState.QUEUED, engine.state.value)

        api.nextPost = { AppResult.Success(PostItemResponse(it.id, 9)) }
        advanceTimeBy(1_001)
        runCurrent()
        assertEquals(SyncStatus.SYNCED, repository.get("a")?.syncStatus)
        assertEquals(ConnectionState.CONNECTED, engine.state.value)
    }

    @Test
    fun aTombstoneThatWasNeverNumberedIsNotSent() = runTest {
        repository.insert(item("x", deletedAt = 5))
        started()
        assertTrue(api.calls.none { it.startsWith("delete") || it.startsWith("post") })
        assertEquals(SyncStatus.SYNCED, repository.get("x")?.syncStatus)
    }

    @Test
    fun aNumberedTombstoneIsDeletedOnTheLaptopAnd404CountsAsDone() = runTest {
        api.nextDelete = { AppResult.Failure(ApiError.Server("not_found")) }
        repository.insert(item("x", seq = 3, deletedAt = 5))
        started()
        assertEquals(listOf("delete:x"), api.calls.filter { it.startsWith("delete") })
        assertEquals(SyncStatus.SYNCED, repository.get("x")?.syncStatus)
    }

    @Test
    fun imageAndFileItemsAreSkippedForNow() = runTest {
        repository.insert(item("img").copy(type = ItemType.IMAGE, text = null))
        started()
        assertTrue(api.calls.none { it.startsWith("post") })
        assertEquals(SyncStatus.PENDING, repository.get("img")?.syncStatus)
    }

    @Test
    fun unpairingStopsTheEngine() = runTest {
        val engine = started()
        pairing.state.value = PairingState.Unpaired
        runCurrent()
        assertEquals(ConnectionState.OFFLINE, engine.state.value)
        assertTrue(api.streams.last().closed)
    }

    @Test
    fun incomingEmitsOnlyNewLaptopTextItemsAndSkipsTheFirstPull() = runTest {
        api.nextItems = AppResult.Success(
            ItemsPage(listOf(ItemDto("old", 1, "LAPTOP", "TEXT", "old", syncSeq = 1)), latestSeq = 1, hasMore = false),
        )
        val engine = started()
        val batches = mutableListOf<IncomingBatch>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { engine.incoming.collect { batches += it } }
        assertTrue(batches.isEmpty())

        val stream = api.streams.last()
        stream.emit(WsEvent.ItemCreated(ItemDto("new", 2, "LAPTOP", "TEXT", "new", syncSeq = 2)))
        stream.emit(WsEvent.ItemCreated(ItemDto("new", 2, "LAPTOP", "TEXT", "new", syncSeq = 2)))
        stream.emit(WsEvent.ItemCreated(ItemDto("mine", 3, "PHONE", "TEXT", "echo", syncSeq = 3)))
        stream.emit(WsEvent.ItemDeleted("new", 4, 9))
        runCurrent()
        assertEquals(listOf(listOf("new")), batches.map { batch -> batch.items.map { it.id } })
    }

    @Test
    fun aLaterPullAnnouncesItsNewItemsAsOneBatch() = runTest {
        settings.cursor = 5
        api.nextItems = AppResult.Success(
            ItemsPage(
                listOf(
                    ItemDto("a", 1, "LAPTOP", "TEXT", "a", syncSeq = 6),
                    ItemDto("b", 2, "LAPTOP", "LINK", "https://b.example", syncSeq = 7),
                ),
                latestSeq = 7,
                hasMore = false,
            ),
        )
        api.openFailure = AppResult.Failure(ApiError.Unreachable)
        val engine = started()
        val batches = mutableListOf<IncomingBatch>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { engine.incoming.collect { batches += it } }
        api.openFailure = null
        engine.kick()
        runCurrent()
        assertEquals(listOf(listOf("a", "b")), batches.map { batch -> batch.items.map { it.id } })
    }
}