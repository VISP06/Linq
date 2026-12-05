package com.vishruth.linq.data

import androidx.room.Room
import com.vishruth.linq.core.Clock
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class LocalOnlyItemsTest {
    private val db = buildLinqDatabase(Room.inMemoryDatabaseBuilder<LinqDatabase>())
    private val desktop = RoomItemRepository(db.itemDao(), FakeFileStore(), Clock { 1_000L }, zoneId = { "UTC" }, assignsSeq = true)

    @AfterTest
    fun tearDown() {
        db.close()
    }

    private fun item(id: String, localOnly: Boolean, status: SyncStatus = SyncStatus.PENDING) =
        Item(id, 500, DeviceSource.LAPTOP, ItemType.TEXT, text = id, syncStatus = status, localOnly = localOnly)

    @Test
    fun localOnlyItemsGetNoSequenceAndAreNeverSynced() = runTest {
        desktop.insert(item("sample", localOnly = true))
        desktop.insert(item("real", localOnly = false))

        assertNull(desktop.get("sample")?.syncSeq)
        assertEquals(1, desktop.get("real")?.syncSeq)
        assertEquals(1, desktop.latestSeq())
        assertEquals(listOf("real"), desktop.itemsAfterSeq(0, 10).map { it.id })
        assertEquals(listOf("real"), desktop.getPending().map { it.id })
        assertEquals(listOf("real"), desktop.observePending().first().map { it.id })
        assertEquals(0, desktop.backfillSeq())
        assertEquals(setOf("sample", "real"), desktop.observeAll().first().map { it.id }.toSet())
    }

    @Test
    fun deletingALocalOnlyItemAssignsNoSequence() = runTest {
        desktop.insert(item("sample", localOnly = true))
        assertTrue(desktop.delete("sample"))
        assertNull(desktop.get("sample")?.syncSeq)
        assertEquals(0, desktop.latestSeq())
        assertEquals(emptyList(), desktop.getPending())
        assertEquals(0, desktop.observeLatestSeq().first())
    }

    @Test
    fun remoteItemsCannotOverwriteALocalOnlyItem() = runTest {
        desktop.insert(item("sample", localOnly = true))
        assertEquals(ApplyResult.UNCHANGED, desktop.applyRemote(item("sample", localOnly = false).copy(text = "remote")))
        assertEquals("sample", desktop.get("sample")?.text)
        assertTrue(desktop.get("sample")?.localOnly == true)
    }
}
