package com.vishruth.linq.data

import com.vishruth.linq.model.Item
import com.vishruth.linq.model.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory [ItemRepository] for tests. Every live item counts as "today". Deleting makes a tombstone. */
class FakeItemRepository : ItemRepository {
    val items = MutableStateFlow<List<Item>>(emptyList())

    /** Ids passed to [delete] that actually deleted something, in order. */
    val deleted = mutableListOf<String>()
    var failInserts = false
    var failDeletes = false

    val live: List<Item> get() = items.value.filterNot { it.isDeleted }

    override suspend fun insert(item: Item): Boolean {
        check(!failInserts) { "insert failed" }
        if (items.value.any { it.id == item.id }) return false
        items.update { it + item }
        return true
    }

    override fun observeToday(): Flow<List<Item>> =
        items.map { list -> list.filterNot { it.isDeleted }.sortedByDescending { it.createdAt } }

    override fun observeByDay(anyTimeOfDayMillis: Long): Flow<List<Item>> = observeToday()

    override fun observeAll(): Flow<List<Item>> = observeToday()

    override suspend fun get(id: String): Item? = items.value.firstOrNull { it.id == id }

    override suspend fun delete(id: String): Boolean {
        check(!failDeletes) { "delete failed" }
        val found = get(id)?.takeIf { !it.isDeleted } ?: return false
        items.update { list ->
            list.map { if (it.id == id) found.copy(deletedAt = 1L, text = null, localPath = null, syncStatus = SyncStatus.PENDING) else it }
        }
        deleted += id
        return true
    }

    override suspend fun deleteAll(): Int = live.count { delete(it.id) }

    override suspend fun markSynced(id: String): Boolean = setStatus(id, SyncStatus.SYNCED)

    override suspend fun markFailed(id: String): Boolean = setStatus(id, SyncStatus.FAILED)

    override suspend fun markPending(id: String): Boolean = setStatus(id, SyncStatus.PENDING)

    override suspend fun getPending(): List<Item> = items.value.filter { it.syncStatus == SyncStatus.PENDING }

    override fun observePending(): Flow<List<Item>> = items.map { list -> list.filter { it.syncStatus == SyncStatus.PENDING } }

    override suspend fun acknowledge(id: String, syncSeq: Long): Boolean {
        val found = get(id) ?: return false
        val status = if (found.isDeleted) found.syncStatus else SyncStatus.SYNCED
        items.update { list -> list.map { if (it.id == id) it.copy(syncSeq = syncSeq, syncStatus = status) else it } }
        return true
    }

    override fun observeLatestSeq(): Flow<Long> = items.map { list -> list.maxOfOrNull { it.syncSeq ?: 0L } ?: 0L }

    override suspend fun nextSeq(): Long = latestSeq() + 1

    override suspend fun latestSeq(): Long = items.value.maxOfOrNull { it.syncSeq ?: 0L } ?: 0L

    override suspend fun itemsAfterSeq(seq: Long, limit: Int): List<Item> =
        items.value.filter { (it.syncSeq ?: 0L) > seq }.sortedBy { it.syncSeq }.take(limit)

    override suspend fun applyRemote(item: Item): ApplyResult =
        if (insert(item.copy(syncStatus = SyncStatus.SYNCED))) ApplyResult.INSERTED else ApplyResult.UNCHANGED

    override suspend fun backfillSeq(): Int = 0

    override suspend fun deleteOlderThan(days: Int): Int = 0

    private fun setStatus(id: String, status: SyncStatus): Boolean {
        if (items.value.none { it.id == id }) return false
        items.update { list -> list.map { if (it.id == id) it.copy(syncStatus = status) else it } }
        return true
    }
}
