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
import com.vishruth.linq.net.ConnectionError
import com.vishruth.linq.net.HealthResponse
import com.vishruth.linq.net.discovery.DiscoveredServer
import com.vishruth.linq.net.discovery.FakeDiscoveryService
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ReconnectTest {
    private val serverId = "6f1c2b9a-3d4e-4f5a-8b6c-7d8e9f0a1b2c"
    private val saved = PairingInfo("192.168.1.20", 48721, "token", "LAPTOP", serverId)
    private val pairing = FakePairingRepository(initial = saved)
    private val repository = FakeItemRepository()
    private val discovery = FakeDiscoveryService()

    /** One fake API per address; any other address is unreachable. Records which addresses got the token. */
    private inner class Network : LinqApiFactory {
        val apis = mutableMapOf<ServerAddress, FakeLinqApi>()
        val created = mutableListOf<Pair<ServerAddress, String?>>()

        fun laptop(host: String, port: Int, id: String? = serverId, verify: VerifyResult = VerifyResult.Verified) = FakeLinqApi().also {
            it.nextHealth = AppResult.Success(HealthResponse(version = "0.1.0", deviceName = "LAPTOP", serverId = id))
            it.nextVerify = verify
            apis[ServerAddress(host, port)] = it
        }

        override fun create(address: ServerAddress, token: String?): LinqApi {
            created += address to token
            return apis[address] ?: FakeLinqApi().apply {
                openFailure = AppResult.Failure(ApiError.Unreachable)
                nextHealth = AppResult.Failure(ApiError.Unreachable)
                nextVerify = VerifyResult.Unreachable
            }
        }

        fun tokenSentTo(host: String, port: Int) = created.any { it.first == ServerAddress(host, port) && it.second != null }
    }

    private val net = Network()

    private suspend fun TestScope.started(withDiscovery: Boolean = true): SyncEngine {
        val finder = LaptopFinder(net, PortScanner(net), if (withDiscovery) discovery else null)
        val engine = SyncEngine(
            pairing, net, repository, FakeSyncSettings(), FakeFileStore(), TransferTracker(Clock { testScheduler.currentTime }),
            backgroundScope, ConsoleLogger,
            backoff = BackoffPolicy(jitterRatio = 0.0),
            finder = finder,
            monotonicMillis = { testScheduler.currentTime },
        )
        engine.start()
        runCurrent()
        return engine
    }

    @Test
    fun theSavedHostIsUsedWhenItWorks() = runTest {
        val laptop = net.laptop("192.168.1.20", 48721)
        val engine = started()
        assertEquals(ConnectionState.CONNECTED, engine.state.value)
        assertEquals(listOf("open", "items:0"), laptop.calls, "no probing, no verify")
        assertEquals(0, discovery.starts)
        assertEquals(null, engine.lastError.value)
    }

    @Test
    fun aDeadSavedPortIsFoundOnTheNextPortAndVerifiedBeforeTheTokenIsSent() = runTest {
        val moved = net.laptop("192.168.1.20", 48722)
        val engine = started()
        runCurrent()
        assertEquals(listOf(saved.copy(port = 48722)), pairing.movedTo)
        assertEquals(ConnectionState.CONNECTED, engine.state.value)
        val firstWithToken = net.created.indexOfFirst { it.first.port == 48722 && it.second != null }
        val verify = moved.calls.indexOf("verify")
        assertTrue(verify >= 0 && firstWithToken > net.created.indexOfFirst { it.first.port == 48722 }, "verified first")
        assertEquals(0, discovery.starts, "the port scan was enough")
    }

    @Test
    fun whenThePortScanFailsDiscoveryFindsTheNewAddressAfterTenSeconds() = runTest {
        net.laptop("192.168.1.77", 48721)
        discovery.update(listOf(DiscoveredServer(serverId, "LAPTOP", "192.168.1.77", 48721, "1")))
        val engine = started()
        assertEquals(0, discovery.starts, "not before 10 s offline")
        assertEquals(ConnectionError.HOST_UNREACHABLE, engine.lastError.value)
        advanceTimeBy(20_000)
        runCurrent()
        assertEquals(1, discovery.starts)
        assertEquals(listOf(saved.copy(host = "192.168.1.77")), pairing.movedTo)
        assertEquals(ConnectionState.CONNECTED, engine.state.value)
        assertTrue(!discovery.running, "discovery stops once done")
    }

    @Test
    fun aSpoofedServerWithTheRightIdButNoProofIsIgnored() = runTest {
        net.laptop("192.168.1.66", 48721, verify = VerifyResult.WrongServer)
        discovery.update(listOf(DiscoveredServer(serverId, "LAPTOP", "192.168.1.66", 48721, "1")))
        val engine = started()
        advanceTimeBy(20_000)
        runCurrent()
        assertTrue(pairing.movedTo.isEmpty())
        assertTrue(!net.tokenSentTo("192.168.1.66", 48721), "the token never goes to the impostor")
        advanceTimeBy(LaptopFinder.DISCOVERY_WINDOW_MILLIS)
        runCurrent()
        assertEquals(ConnectionError.WRONG_SERVER, engine.lastError.value)
        assertTrue(!discovery.running, "at most 60 s per attempt")
    }

    @Test
    fun withTwoServersVisibleTheOneThatVerifiesWins() = runTest {
        net.laptop("192.168.1.66", 48721, verify = VerifyResult.WrongServer)
        net.laptop("192.168.1.77", 48730)
        discovery.update(
            listOf(
                DiscoveredServer(serverId, "LAPTOP", "192.168.1.66", 48721, "1"),
                DiscoveredServer(serverId, "LAPTOP", "192.168.1.77", 48730, "1"),
            ),
        )
        started()
        advanceTimeBy(20_000)
        runCurrent()
        assertEquals(listOf(saved.copy(host = "192.168.1.77", port = 48730)), pairing.movedTo)
        assertTrue(!net.tokenSentTo("192.168.1.66", 48721))
    }

    @Test
    fun anOldPairingWithoutIdOnlyTakesASingleVisibleServer() = runTest {
        pairing.state.value = PairingState.Paired(saved.copy(serverId = null))
        net.laptop("192.168.1.66", 48721, id = "11111111-2222-4333-8444-555555555555")
        net.laptop("192.168.1.77", 48721)
        discovery.update(
            listOf(
                DiscoveredServer("11111111-2222-4333-8444-555555555555", "OTHER", "192.168.1.66", 48721, "1"),
                DiscoveredServer(serverId, "LAPTOP", "192.168.1.77", 48721, "1"),
            ),
        )
        started()
        advanceTimeBy(20_000)
        runCurrent()
        assertTrue(pairing.movedTo.isEmpty(), "two laptops: no guessing")
        discovery.update(listOf(DiscoveredServer(serverId, "LAPTOP", "192.168.1.77", 48721, "1")))
        advanceTimeBy(SyncEngine.DISCOVERY_INTERVAL_MILLIS + 60_000)
        runCurrent()
        assertEquals("192.168.1.77", pairing.movedTo.single().host)
    }

    @Test
    fun findLaptopNowRunsDiscoveryRightAway() = runTest {
        net.laptop("192.168.1.77", 48721)
        discovery.update(listOf(DiscoveredServer(serverId, "LAPTOP", "192.168.1.77", 48721, "1")))
        val engine = started()
        engine.findLaptopNow()
        runCurrent()
        assertEquals(1, discovery.starts)
        assertEquals("192.168.1.77", pairing.movedTo.single().host)
    }

    @Test
    fun aNetworkChangeDropsTheOldSocketAndReconnectsAtOnce() = runTest {
        val laptop = net.laptop("192.168.1.20", 48721)
        laptop.now = { testScheduler.currentTime }
        repository.insert(Item("p", 1, DeviceSource.PHONE, ItemType.TEXT, text = "queued", syncStatus = SyncStatus.PENDING))
        val engine = started()
        assertEquals(1, laptop.streams.size)
        advanceTimeBy(5_000)
        engine.networkChanged()
        runCurrent()
        assertTrue(laptop.streams.first().closed, "the old socket is closed")
        assertEquals(2, laptop.streams.size)
        assertEquals(listOf(0L, 5_000L), laptop.openTimes, "reconnected at once, no backoff")
        assertEquals(ConnectionState.CONNECTED, engine.state.value)
    }

    @Test
    fun aLostNetworkShowsOfflineAtOnceAndKeepsTheQueue() = runTest {
        val laptop = net.laptop("192.168.1.20", 48721)
        val engine = started()
        assertEquals(ConnectionState.CONNECTED, engine.state.value)
        laptop.openFailure = AppResult.Failure(ApiError.Unreachable)
        repository.insert(Item("q", 1, DeviceSource.PHONE, ItemType.TEXT, text = "offline note", syncStatus = SyncStatus.PENDING))
        engine.networkLost()
        runCurrent()
        assertEquals(ConnectionState.QUEUED, engine.state.value)
        assertEquals(ConnectionError.NETWORK_LOST, engine.lastError.value)
        assertEquals(SyncStatus.PENDING, repository.get("q")?.syncStatus)
        laptop.openFailure = null
        engine.networkChanged()
        runCurrent()
        assertEquals(ConnectionState.CONNECTED, engine.state.value)
    }
}
