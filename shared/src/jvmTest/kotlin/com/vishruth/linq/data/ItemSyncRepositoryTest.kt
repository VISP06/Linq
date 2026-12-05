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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

class ItemSyncRepositoryTest {
    private val day = 24 * 3_600_000L
    private var now = 1_710_115_200_000L + 3_600_000L
    private val files = FakeFileStore()
    private lateinit var db: LinqDatabase
    private lateinit var desktop: RoomItemRepository
    private lateinit var phone: RoomItemRepository

    @BeforeTest
    fun setUp() {
        db = buildLinqDatabase(Room.inMemoryDatabaseBuilder<LinqDatabase>())
        desktop = RoomItemRepository(db.itemDao(), files, Clock { now }, zoneId = { "UTC" }, assignsSeq = true)
        phone = RoomItemRepository(db.itemDao(), files, Clock { now }, zoneId = { "UTC" }, assignsSeq = false)
    }

    @AfterTest
    fun tearDown() {
        db.close()
    }

    private fun item(
        id: String,
        createdAt: Long = now,
        seq: Long? = null,
        path: String? = null,
        deletedAt: Long? = null,
        status: SyncStatus = SyncStatus.PENDING,
    ) = Item(
        id = id,
        createdAt = createdAt,
        source = DeviceSource.PHONE,
        type = if (path == null) ItemType.TEXT else ItemType.FILE,
        text = if (path == null) "text $id" else null,
        fileName = path?.substringAfterLast('/'),
        localPath = path,
        syncStatus = status,
        syncSeq = seq,
        deletedAt = deletedAt,
    )

    @Test
    fun tombstonesAreExcludedFromUiQueriesButKeptForSync() = runTest {
        desktop.insert(item("a"))
        desktop.insert(item("b", createdAt = now + 1))
        assertTrue(desktop.delete("a"))

        assertEquals(listOf("b"), desktop.observeToday().first().map { it.id })
        assertEquals(listOf("b"), desktop.observeAll().first().map { it.id })
        assertEquals(listOf("b"), desktop.observeByDay(now).first().map { it.id })
        assertEquals(listOf("a", "b"), desktop.itemsAfterSeq(0, 10).map { it.id }.sorted())
        assertEquals(listOf("a", "b"), desktop.getPending().map { it.id })
        assertTrue(assertNotNull(desktop.get("a")).isDeleted)
    }

    @Test
    fun desktopNumbersItemsOnInsertAndOnDelete() = runTest {
        assertEquals(0, desktop.latestSeq())
        assertEquals(1, desktop.nextSeq())
        assertTrue(desktop.insert(item("a")))
        assertTrue(desktop.insert(item("b")))
        assertEquals(1, desktop.get("a")?.syncSeq)
        assertEquals(2, desktop.get("b")?.syncSeq)
        assertEquals(false, desktop.insert(item("a")))
        assertEquals(2, desktop.latestSeq())

        desktop.delete("a")
        assertEquals(3, desktop.get("a")?.syncSeq)
        assertEquals(3, desktop.latestSeq())
        assertEquals(4, desktop.nextSeq())

        assertTrue(desktop.insert(item("c", seq = 10)))
        assertEquals(10, desktop.get("c")?.syncSeq)
        assertEquals(11, desktop.nextSeq())
    }

    @Test
    fun phoneNeverAssignsSequenceNumbers() = runTest {
        phone.insert(item("a"))
        phone.insert(item("b", seq = 4, status = SyncStatus.SYNCED))
        phone.delete("a")
        phone.delete("b")
        assertNull(phone.get("a")?.syncSeq)
        assertEquals(4, phone.get("b")?.syncSeq)
        assertEquals(SyncStatus.PENDING, phone.get("b")?.syncStatus)
    }

    @Test
    fun itemsAfterSeqIsOrderedBySeqAndLimited() = runTest {
        listOf("c", "a", "b", "d").forEach { desktop.insert(item(it)) }
        desktop.delete("a")
        assertEquals(listOf("b", "d", "a"), desktop.itemsAfterSeq(2, 10).map { it.id })
        assertEquals(listOf("c", "b"), desktop.itemsAfterSeq(0, 2).map { it.id })
        assertEquals(listOf(1L, 3L), desktop.itemsAfterSeq(0, 2).map { it.syncSeq })
        assertEquals(emptyList(), desktop.itemsAfterSeq(desktop.latestSeq(), 10))
    }

    @Test
    fun concurrentInsertsGetUniqueGaplessSequenceNumbers() = runTest {
        withContext(Dispatchers.Default) {
            (1..50).map { i -> async { desktop.insert(item("id-$i", createdAt = now + i)) } }.awaitAll()
        }
        assertEquals((1L..50L).toList(), desktop.itemsAfterSeq(0, 1000).mapNotNull { it.syncSeq })

        withContext(Dispatchers.Default) {
            (1..10).map { i -> async { desktop.delete("id-$i") } }.awaitAll()
        }
        val seqs = desktop.itemsAfterSeq(0, 1000).mapNotNull { it.syncSeq }
        assertEquals(50, seqs.toSet().size)
        assertEquals(60, desktop.latestSeq())
    }

    @Test
    fun applyRemoteIsIdempotent() = runTest {
        val remote = item("r", seq = 5, status = SyncStatus.PENDING)
        assertEquals(ApplyResult.INSERTED, phone.applyRemote(remote))
        assertEquals(ApplyResult.UNCHANGED, phone.applyRemote(remote))
        val stored = assertNotNull(phone.get("r"))
        assertEquals(5, stored.syncSeq)
        assertEquals(SyncStatus.SYNCED, stored.syncStatus)
        assertEquals(1, phone.observeAll().first().size)
    }

    @Test
    fun desktopAssignsItsOwnSequenceToRemoteItems() = runTest {
        desktop.insert(item("local"))
        assertEquals(ApplyResult.INSERTED, desktop.applyRemote(item("fromPhone", seq = null)))
        assertEquals(2, desktop.get("fromPhone")?.syncSeq)
        assertEquals(SyncStatus.SYNCED, desktop.get("fromPhone")?.syncStatus)
        assertEquals(ApplyResult.UNCHANGED, desktop.applyRemote(item("fromPhone", seq = null)))
        assertEquals(2, desktop.latestSeq())
    }

    @Test
    fun remoteTombstoneWinsOverALiveItemAndDeletesTheFile() = runTest {
        phone.insert(item("f", seq = 3, path = "f/doc.pdf", status = SyncStatus.SYNCED))
        val tombstone = item("f", seq = 9, deletedAt = now)
        assertEquals(ApplyResult.APPLIED, phone.applyRemote(tombstone))
        val stored = assertNotNull(phone.get("f"))
        assertTrue(stored.isDeleted)
        assertEquals(9, stored.syncSeq)
        assertNull(stored.localPath)
        assertEquals(listOf("f/doc.pdf"), files.deleted)
        assertEquals(emptyList(), phone.observeAll().first())

        assertEquals(ApplyResult.UNCHANGED, phone.applyRemote(tombstone))
        assertEquals(ApplyResult.UNCHANGED, phone.applyRemote(item("f", seq = 3)))
        assertTrue(assertNotNull(phone.get("f")).isDeleted)
    }

    @Test
    fun tombstoneArrivingFirstBlocksALaterLiveCopy() = runTest {
        assertEquals(ApplyResult.INSERTED, phone.applyRemote(item("x", seq = 8, deletedAt = now).copy(text = "leak")))
        assertNull(phone.get("x")?.text)
        assertEquals(ApplyResult.UNCHANGED, phone.applyRemote(item("x", seq = 2)))
        assertEquals(emptyList(), phone.observeAll().first())
    }

    @Test
    fun localTombstoneBlocksARemoteLiveCopyOnTheDesktop() = runTest {
        desktop.insert(item("d"))
        desktop.delete("d")
        val seqBefore = desktop.latestSeq()
        assertEquals(ApplyResult.UNCHANGED, desktop.applyRemote(item("d")))
        assertEquals(seqBefore, desktop.latestSeq())
        assertEquals(ApplyResult.UNCHANGED, desktop.applyRemote(item("d", deletedAt = now)))
    }

    @Test
    fun remoteTombstoneForALiveDesktopItemGetsANewSequence() = runTest {
        desktop.insert(item("d", path = "d/a.bin"))
        assertEquals(ApplyResult.APPLIED, desktop.applyRemote(item("d", deletedAt = now)))
        assertEquals(2, desktop.get("d")?.syncSeq)
        assertEquals(listOf("d/a.bin"), files.deleted)
    }

    @Test
    fun serverAcknowledgesAPendingPhoneItem() = runTest {
        phone.insert(item("p"))
        assertEquals(ApplyResult.APPLIED, phone.applyRemote(item("p", seq = 7)))
        val stored = assertNotNull(phone.get("p"))
        assertEquals(7, stored.syncSeq)
        assertEquals(SyncStatus.SYNCED, stored.syncStatus)
        assertEquals("text p", stored.text)
        assertEquals(emptyList(), phone.getPending())
    }

    @Test
    fun serverTombstoneConfirmsAPendingPhoneDeletion() = runTest {
        phone.insert(item("p", seq = 4, status = SyncStatus.SYNCED))
        phone.delete("p")
        assertEquals(listOf("p"), phone.getPending().map { it.id })
        assertEquals(ApplyResult.APPLIED, phone.applyRemote(item("p", seq = 12, deletedAt = now)))
        assertEquals(12, phone.get("p")?.syncSeq)
        assertEquals(SyncStatus.SYNCED, phone.get("p")?.syncStatus)
        assertEquals(emptyList(), phone.getPending())
    }

    @Test
    fun backfillNumbersExistingItemsInCreatedAtOrder() = runTest {
        phone.insert(item("late", createdAt = 30))
        phone.insert(item("early", createdAt = 10))
        phone.insert(item("mid", createdAt = 20))
        assertEquals(3, desktop.backfillSeq())
        assertEquals(listOf("early", "mid", "late"), desktop.itemsAfterSeq(0, 10).map { it.id })
        assertEquals(0, desktop.backfillSeq())
        assertEquals(3, desktop.latestSeq())
    }

    @Test
    fun cleanupPurgesOldTombstonesButKeepsRecentlyDeletedOnes() = runTest {
        desktop.insert(item("oldDeleted", createdAt = now - 20 * day))
        desktop.insert(item("oldRecentlyDeleted", createdAt = now - 20 * day))
        desktop.insert(item("live", createdAt = now - day))
        now -= 10 * day
        desktop.delete("oldDeleted")
        now += 10 * day
        desktop.delete("oldRecentlyDeleted")

        assertEquals(1, desktop.deleteOlderThan(7))
        assertNull(desktop.get("oldDeleted"))
        assertTrue(assertNotNull(desktop.get("oldRecentlyDeleted")).isDeleted)
        assertNotNull(desktop.get("live"))

        now += 8 * day
        assertEquals(2, desktop.deleteOlderThan(7))
        assertNull(desktop.get("oldRecentlyDeleted"))
    }

    @Test
    fun acknowledgeMarksALiveItemSyncedAndKeepsATombstonePending() = runTest {
        phone.insert(item("live"))
        assertTrue(phone.acknowledge("live", 12))
        assertEquals(12, phone.get("live")?.syncSeq)
        assertEquals(SyncStatus.SYNCED, phone.get("live")?.syncStatus)

        phone.insert(item("gone"))
        phone.delete("gone")
        assertTrue(phone.acknowledge("gone", 13))
        assertEquals(13, phone.get("gone")?.syncSeq)
        assertEquals(SyncStatus.PENDING, phone.get("gone")?.syncStatus)
        assertEquals(listOf("gone"), phone.getPending().map { it.id })
    }

    @Test
    fun aServerCopyOfAnUnnumberedLocalTombstoneMakesTheDeletionPending() = runTest {
        phone.insert(item("x"))
        phone.delete("x")
        phone.markSynced("x")
        assertEquals(ApplyResult.APPLIED, phone.applyRemote(item("x", seq = 8)))
        val stored = assertNotNull(phone.get("x"))
        assertTrue(stored.isDeleted)
        assertEquals(8, stored.syncSeq)
        assertEquals(SyncStatus.PENDING, stored.syncStatus)
        assertEquals(ApplyResult.UNCHANGED, phone.applyRemote(item("x", seq = 8)))
    }

    @Test
    fun observePendingFollowsChanges() = runTest {
        phone.insert(item("a"))
        assertEquals(listOf("a"), phone.observePending().first().map { it.id })
        phone.markFailed("a")
        assertEquals(emptyList(), phone.observePending().first())
        phone.markPending("a")
        assertEquals(listOf("a"), phone.observePending().first().map { it.id })
    }

    @Test
    fun observeLatestSeqFollowsTheDesktopNumbering() = runTest {
        assertEquals(0, desktop.observeLatestSeq().first())
        desktop.insert(item("a"))
        desktop.insert(item("b"))
        assertEquals(2, desktop.observeLatestSeq().first())
    }
}
