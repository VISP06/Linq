package com.vishruth.linq.data

import androidx.room.Room
import com.vishruth.linq.core.Clock
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ItemRepositoryTest {
    private val hour = 3_600_000L
    private val day = 24 * hour
    private val midnightUtcMar11 = 1_710_115_200_000L

    private var now = midnightUtcMar11 + 2 * hour
    private var zone = "UTC"
    private val files = FakeFileStore()
    private lateinit var db: LinqDatabase
    private lateinit var repo: RoomItemRepository

    @BeforeTest
    fun setUp() {
        db = buildLinqDatabase(Room.inMemoryDatabaseBuilder<LinqDatabase>())
        repo = RoomItemRepository(db.itemDao(), files, Clock { now }, zoneId = { zone })
    }

    @AfterTest
    fun tearDown() {
        db.close()
    }

    private fun item(id: String, createdAt: Long, type: ItemType = ItemType.TEXT, path: String? = null) = Item(
        id = id,
        createdAt = createdAt,
        source = DeviceSource.LAPTOP,
        type = type,
        text = if (path == null) "text $id" else null,
        fileName = path?.substringAfterLast('/'),
        localPath = path,
    )

    @Test
    fun insertIsIdempotentAndDoesNotOverwrite() = runTest {
        assertTrue(repo.insert(item("a", now)))
        assertFalse(repo.insert(item("a", now + 1).copy(text = "changed")))
        val stored = repo.get("a")
        assertEquals("text a", stored?.text)
        assertEquals(now, stored?.createdAt)
        assertEquals(1, repo.observeAll().first().size)
    }

    @Test
    fun roundTripsAllFields() = runTest {
        val full = Item(
            id = "x", createdAt = 5L, source = DeviceSource.PHONE, type = ItemType.IMAGE, text = null,
            fileName = "a.png", mimeType = "image/png", sizeBytes = 10L, localPath = "x/a.png",
            syncStatus = SyncStatus.SYNCED,
        )
        repo.insert(full)
        assertEquals(full, repo.get("x"))
    }

    @Test
    fun getReturnsNullForUnknownId() = runTest {
        assertNull(repo.get("missing"))
    }

    @Test
    fun observeTodayIncludesOnlyTodayNewestFirstAroundMidnight() = runTest {
        repo.insert(item("yesterday", midnightUtcMar11 - 1))
        repo.insert(item("start", midnightUtcMar11))
        repo.insert(item("later", midnightUtcMar11 + hour))
        assertEquals(listOf("later", "start"), repo.observeToday().first().map { it.id })
    }

    @Test
    fun observeTodayFollowsTheClockAcrossMidnight() = runTest {
        repo.insert(item("a", midnightUtcMar11 - hour))
        now = midnightUtcMar11 - 30 * 60_000
        assertEquals(listOf("a"), repo.observeToday().first().map { it.id })
        now = midnightUtcMar11 + 30 * 60_000
        assertEquals(emptyList(), repo.observeToday().first().map { it.id })
    }

    @Test
    fun observeTodayRespectsTimeZone() = runTest {
        repo.insert(item("utcYesterday", midnightUtcMar11 - 4 * hour))
        repo.insert(item("utcToday", midnightUtcMar11 + hour))
        zone = "UTC"
        assertEquals(listOf("utcToday"), repo.observeToday().first().map { it.id })
        zone = "America/Los_Angeles"
        assertEquals(listOf("utcToday", "utcYesterday"), repo.observeToday().first().map { it.id })
        zone = "Pacific/Auckland"
        assertEquals(listOf("utcToday", "utcYesterday"), repo.observeToday().first().map { it.id })
    }

    @Test
    fun observeByDayReturnsThatLocalDay() = runTest {
        repo.insert(item("d0", midnightUtcMar11 + hour))
        repo.insert(item("d-1", midnightUtcMar11 - hour))
        repo.insert(item("d-2", midnightUtcMar11 - day - hour))
        assertEquals(listOf("d-1"), repo.observeByDay(midnightUtcMar11 - 12 * hour).first().map { it.id })
        assertEquals(listOf("d-2"), repo.observeByDay(midnightUtcMar11 - day - 12 * hour).first().map { it.id })
    }

    @Test
    fun observeAllReturnsNewestFirst() = runTest {
        repo.insert(item("old", 1L))
        repo.insert(item("new", 3L))
        repo.insert(item("mid", 2L))
        assertEquals(listOf("new", "mid", "old"), repo.observeAll().first().map { it.id })
    }

    @Test
    fun deleteRemovesRowAndFile() = runTest {
        repo.insert(item("f", now, ItemType.FILE, path = "f/doc.pdf"))
        repo.insert(item("t", now))
        assertTrue(repo.delete("f"))
        assertNull(repo.get("f"))
        assertEquals(listOf("f/doc.pdf"), files.deleted)
        assertTrue(repo.delete("t"))
        assertEquals(listOf("f/doc.pdf"), files.deleted)
        assertFalse(repo.delete("t"))
    }

    @Test
    fun removeRowKeepsFileUntilPurged() = runTest {
        val stored = item("f", now, ItemType.FILE, path = "f/doc.pdf")
        repo.insert(stored)
        assertEquals(stored, repo.removeRow("f"))
        assertNull(repo.get("f"))
        assertEquals(emptyList(), files.deleted)
        assertNull(repo.removeRow("f"))
        assertTrue(repo.insert(stored))
        repo.purgeFile(stored)
        assertEquals(listOf("f/doc.pdf"), files.deleted)
    }

    @Test
    fun deleteAllRemovesRowsAndFiles() = runTest {
        repo.insert(item("a", 1L))
        repo.insert(item("b", 2L, ItemType.FILE, path = "b/x.bin"))
        assertEquals(2, repo.deleteAll())
        assertEquals(emptyList(), repo.observeAll().first())
        assertEquals(listOf("b/x.bin"), files.deleted)
        assertEquals(0, repo.deleteAll())
    }

    @Test
    fun pendingListAndStatusChanges() = runTest {
        repo.insert(item("b", 2L))
        repo.insert(item("a", 1L))
        repo.insert(item("c", 3L))
        assertEquals(listOf("a", "b", "c"), repo.getPending().map { it.id })
        assertTrue(repo.markSynced("a"))
        assertTrue(repo.markFailed("c"))
        assertEquals(listOf("b"), repo.getPending().map { it.id })
        assertEquals(SyncStatus.SYNCED, repo.get("a")?.syncStatus)
        assertEquals(SyncStatus.FAILED, repo.get("c")?.syncStatus)
        assertFalse(repo.markSynced("missing"))
    }

    @Test
    fun itemsSinceReturnsStrictlyNewerOldestFirst() = runTest {
        repo.insert(item("a", 10L))
        repo.insert(item("b", 20L))
        repo.insert(item("c", 30L))
        assertEquals(listOf("b", "c"), repo.itemsSince(10L).map { it.id })
        assertEquals(listOf("a", "b", "c"), repo.itemsSince(0L).map { it.id })
        assertEquals(emptyList(), repo.itemsSince(30L).map { it.id })
    }

    @Test
    fun deleteOlderThanRemovesRowsAndFilesOnly() = runTest {
        repo.insert(item("old-file", now - 8 * day, ItemType.FILE, path = "old-file/a.pdf"))
        repo.insert(item("old-text", now - 7 * day - 1))
        repo.insert(item("edge", now - 7 * day))
        repo.insert(item("fresh", now - day))
        assertEquals(2, repo.deleteOlderThan(7))
        assertEquals(listOf("fresh", "edge"), repo.observeAll().first().map { it.id })
        assertEquals(listOf("old-file/a.pdf"), files.deleted)
    }
}

