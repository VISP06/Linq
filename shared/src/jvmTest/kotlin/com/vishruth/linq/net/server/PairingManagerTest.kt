package com.vishruth.linq.net.server

import androidx.room.Room
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.data.RoomPairedDeviceRepository
import com.vishruth.linq.data.buildLinqDatabase
import com.vishruth.linq.data.LinqDatabase
import com.vishruth.linq.net.PairingEvent
import java.security.SecureRandom
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class PairingManagerTest {
    private var now = 5_000L
    private lateinit var db: LinqDatabase
    private lateinit var devices: RoomPairedDeviceRepository

    private class FixedRandom(private val value: Int) : SecureRandom() {
        override fun nextInt(bound: Int): Int = value
    }

    @BeforeTest
    fun setUp() {
        db = buildLinqDatabase(Room.inMemoryDatabaseBuilder<LinqDatabase>())
        devices = RoomPairedDeviceRepository(db.pairedDeviceDao())
    }

    @AfterTest
    fun tearDown() {
        db.close()
    }

    private fun manager(random: SecureRandom = SecureRandom()) = PairingManager(Clock { now }, devices, ConsoleLogger, random)

    @Test
    fun pinsAreSixDigitsZeroPaddedAndValidForTwoMinutes() {
        val session = manager(FixedRandom(7)).startPairing()
        assertEquals("000007", session.pin)
        assertEquals(now + 120_000, session.expiresAtMillis)
        repeat(20) { assertTrue(Regex("[0-9]{6}").matches(manager().startPairing().pin)) }
    }

    @Test
    fun startPairingPublishesAndCancelClearsTheSession() {
        val manager = manager()
        assertNull(manager.session.value)
        val session = manager.startPairing()
        assertEquals(session, manager.session.value)
        manager.cancel()
        assertNull(manager.session.value)
    }

    @Test
    fun correctPinStoresOnlyTheHashAndEmitsAnEvent() = runTest(UnconfinedTestDispatcher()) {
        val manager = manager()
        val events = mutableListOf<PairingEvent>()
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { manager.events.collect { events += it } }
        val result = manager.pair(manager.startPairing().pin, "d1", "Pixel")
        val token = assertIs<PairResult.Success>(result).token

        assertEquals(TokenHasher.sha256Hex(token), devices.getAll().single().tokenHash)
        assertEquals(listOf<PairingEvent>(PairingEvent.Paired("Pixel")), events)
        assertNull(manager.session.value)
        job.cancel()
    }

    @Test
    fun resultsNeverPrintTheToken() = runTest {
        val manager = manager()
        val result = assertIs<PairResult.Success>(manager.pair(manager.startPairing().pin, "d1", "Pixel"))
        assertTrue(!result.toString().contains(result.token))
    }

    @Test
    fun startingAgainReplacesThePin() = runTest {
        val manager = manager()
        val first = manager.startPairing().pin
        val second = generateSequence { manager.startPairing().pin }.first { it != first }
        assertEquals(PairResult.WrongPin, manager.pair(first, "d1", "n"))
        assertIs<PairResult.Success>(manager.pair(second, "d1", "n"))
    }

    @Test
    fun lockoutStartsAfterFiveWrongPinsAndResetsOnSuccess() = runTest {
        val manager = manager(FixedRandom(123456))
        manager.startPairing()
        repeat(4) { assertEquals(PairResult.WrongPin, manager.pair("000000", "d", "n")) }
        assertIs<PairResult.Success>(manager.pair("123456", "d", "n"))

        manager.startPairing()
        repeat(4) { assertEquals(PairResult.WrongPin, manager.pair("000000", "d", "n")) }
        assertEquals(PairResult.WrongPin, manager.pair("000000", "d", "n"))
        assertEquals(PairResult.LockedOut(60), manager.pair("123456", "d", "n"))
        now += 30_000
        assertEquals(PairResult.LockedOut(30), manager.pair("123456", "d", "n"))
        now += 30_000
        assertEquals(PairResult.PinExpired, manager.pair("123456", "d", "n"))
        manager.startPairing()
        assertIs<PairResult.Success>(manager.pair("123456", "d", "n"))
    }

    @Test
    fun anExpiredPinIsRejectedAndClearedWithoutCountingAsAFailure() = runTest {
        val manager = manager(FixedRandom(1))
        manager.startPairing()
        now += 120_000
        repeat(10) { assertEquals(PairResult.PinExpired, manager.pair("000001", "d", "n")) }
        assertNull(manager.session.value)
        manager.startPairing()
        assertNotEquals(PairResult.LockedOut(60), manager.pair("000000", "d", "n"))
    }

    @Test
    fun sessionToStringHidesThePin() {
        val session = manager(FixedRandom(424242)).startPairing()
        assertTrue(!session.toString().contains("424242"))
    }
}
