package com.vishruth.linq.net.client

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.data.FakePairingRepository
import com.vishruth.linq.data.PairingInfo
import com.vishruth.linq.data.PairingState
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.net.MeResponse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionMonitorTest {
    private val info = PairingInfo("10.0.2.2", 48721, "token", "LAPTOP")
    private val factory = FakeLinqApiFactory()
    private val api = factory.api

    private suspend fun TestScope.started(pairing: FakePairingRepository): ConnectionMonitor {
        val monitor = ConnectionMonitor(pairing, factory, backgroundScope)
        monitor.start()
        runCurrent()
        return monitor
    }

    private fun meCalls() = api.calls.count { it == "me" }

    @Test
    fun doesNothingWhileInTheBackgroundOrUnpaired() = runTest {
        val pairing = FakePairingRepository(initial = info)
        val monitor = started(pairing)
        advanceTimeBy(60_000)
        assertEquals(0, meCalls())
        assertEquals(ConnectionState.OFFLINE, monitor.state.value)

        pairing.state.value = PairingState.Unpaired
        monitor.setForeground(true)
        runCurrent()
        assertEquals(0, meCalls())
        assertEquals(ConnectionState.OFFLINE, monitor.state.value)
    }

    @Test
    fun checksImmediatelyWhenForegroundedThenEvery15Seconds() = runTest {
        val monitor = started(FakePairingRepository(initial = info))
        monitor.setForeground(true)
        runCurrent()
        assertEquals(ConnectionState.CONNECTED, monitor.state.value)
        assertEquals(1, meCalls())
        assertEquals(ServerAddress("10.0.2.2", 48721) to "token", factory.created.last())

        advanceTimeBy(14_999)
        runCurrent()
        assertEquals(1, meCalls())
        advanceTimeBy(2)
        runCurrent()
        assertEquals(2, meCalls())
    }

    @Test
    fun goesOfflineRetriesEvery5SecondsAndRecovers() = runTest {
        val monitor = started(FakePairingRepository(initial = info))
        api.nextMe = AppResult.Failure(ApiError.Unreachable)
        monitor.setForeground(true)
        runCurrent()
        assertEquals(ConnectionState.OFFLINE, monitor.state.value)

        api.nextMe = AppResult.Failure(ApiError.Timeout)
        advanceTimeBy(5_001)
        runCurrent()
        assertEquals(2, meCalls())
        assertEquals(ConnectionState.OFFLINE, monitor.state.value)

        api.nextMe = AppResult.Success(MeResponse("LAPTOP", "phone"))
        advanceTimeBy(5_001)
        runCurrent()
        assertEquals(ConnectionState.CONNECTED, monitor.state.value)
    }

    @Test
    fun resumingChecksAgainRightAway() = runTest {
        val monitor = started(FakePairingRepository(initial = info))
        monitor.setForeground(true)
        runCurrent()
        monitor.setForeground(false)
        runCurrent()
        advanceTimeBy(1_000)
        monitor.setForeground(true)
        runCurrent()
        assertEquals(2, meCalls())
    }

    @Test
    fun pairingStartsAnImmediateCheck() = runTest {
        val pairing = FakePairingRepository()
        val monitor = started(pairing)
        monitor.setForeground(true)
        runCurrent()
        assertEquals(0, meCalls())
        pairing.state.value = PairingState.Paired(info)
        runCurrent()
        assertEquals(1, meCalls())
        assertEquals(ConnectionState.CONNECTED, monitor.state.value)
    }

    @Test
    fun unauthorizedClearsThePairingExactlyOnce() = runTest {
        val pairing = FakePairingRepository(initial = info)
        val monitor = started(pairing)
        api.nextMe = AppResult.Failure(ApiError.Unauthorized)
        monitor.setForeground(true)
        runCurrent()
        advanceTimeBy(120_000)
        runCurrent()

        assertEquals(1, pairing.revokeCalls)
        assertEquals(1, meCalls())
        assertEquals(PairingState.Unpaired, pairing.state.value)
        assertTrue(pairing.revokedNotice.value)
        assertEquals(ConnectionState.OFFLINE, monitor.state.value)
    }

    @Test
    fun stopEndsTheLoop() = runTest {
        val monitor = started(FakePairingRepository(initial = info))
        monitor.setForeground(true)
        runCurrent()
        monitor.stop()
        advanceTimeBy(60_000)
        assertEquals(1, meCalls())
    }
}
