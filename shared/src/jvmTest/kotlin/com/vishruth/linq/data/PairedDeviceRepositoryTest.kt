package com.vishruth.linq.data

import androidx.room.Room
import com.vishruth.linq.model.PairedDevice
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class PairedDeviceRepositoryTest {
    private lateinit var db: LinqDatabase
    private lateinit var repo: RoomPairedDeviceRepository

    @BeforeTest
    fun setUp() {
        db = buildLinqDatabase(Room.inMemoryDatabaseBuilder<LinqDatabase>())
        repo = RoomPairedDeviceRepository(db.pairedDeviceDao())
    }

    @AfterTest
    fun tearDown() {
        db.close()
    }

    @Test
    fun pairStoresTheDevice() = runTest {
        repo.pair("d1", "Pixel", "hash-1", nowMillis = 100)
        val device = repo.getAll().single()
        assertEquals("d1", device.deviceId)
        assertEquals("Pixel", device.deviceName)
        assertEquals("hash-1", device.tokenHash)
        assertEquals(100, device.pairedAt)
        assertEquals(100, device.lastSeenAt)
    }

    @Test
    fun pairingTheSameDeviceReplacesNameAndHash() = runTest {
        repo.pair("d1", "Pixel", "old", 100)
        repo.pair("d1", "Pixel 8", "new", 200)
        val device = repo.getAll().single()
        assertEquals("Pixel 8", device.deviceName)
        assertEquals("new", device.tokenHash)
        assertEquals(200, device.pairedAt)
    }

    @Test
    fun removeRevokesTheDevice() = runTest {
        repo.pair("d1", "Pixel", "h", 1)
        assertTrue(repo.remove("d1"))
        assertFalse(repo.remove("d1"))
        assertEquals(emptyList(), repo.getAll())
    }

    @Test
    fun touchUpdatesLastSeenOnly() = runTest {
        repo.pair("d1", "Pixel", "h", 100)
        repo.touch("d1", 500)
        val device = repo.getAll().single()
        assertEquals(500, device.lastSeenAt)
        assertEquals(100, device.pairedAt)
    }

    @Test
    fun observeAllListsNewestPairingFirst() = runTest {
        repo.pair("a", "A", "h1", 100)
        repo.pair("b", "B", "h2", 200)
        assertEquals(listOf("b", "a"), repo.observeAll().first().map { it.deviceId })
    }

    @Test
    fun toStringNeverShowsTheHash() {
        assertFalse(PairedDevice("d", "n", "secret-hash", 1, 1).toString().contains("secret-hash"))
    }
}
