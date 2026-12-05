package com.vishruth.linq.data

import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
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

    private val mutableDeletedIds = MutableSharedFlow<String>(extraBufferCapacity = 16)
    override val deletedIds: SharedFlow<String> = mutableDeletedIds

    override suspend fun markFileReady(id: String, localPath: String, sizeBytes: Long, mimeType: String?): Long? {
        val found = get(id)?.takeIf { !it.isDeleted && it.fileStatus == FileStatus.MISSING } ?: return null
        replace(found.copy(fileStatus = FileStatus.READY, localPath = localPath, sizeBytes = sizeBytes, mimeType = mimeType))
        return found.syncSeq
    }

    override suspend fun markFileFailed(id: String): Boolean = setFileStatus(id, FileStatus.FAILED)

    override suspend fun markFileMissing(id: String): Boolean = setFileStatus(id, FileStatus.MISSING)

    override suspend fun getMissingFiles(): List<Item> =
        items.value.filter { it.fileStatus == FileStatus.MISSING && !it.isDeleted && it.syncSeq != null }

    private fun setFileStatus(id: String, status: FileStatus): Boolean {
        val found = items.value.firstOrNull { it.id == id } ?: return false
        replace(found.copy(fileStatus = status))
        return true
    }

    private fun replace(item: Item) {
        items.update { list -> list.map { if (it.id == item.id) item else it } }
    }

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
        mutableDeletedIds.tryEmit(id)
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

    /** The days of every [deleteOlderThan] call. */
    val deleteOlderThanCalls = mutableListOf<Int>()

    override suspend fun deleteOlderThan(days: Int): Int {
        deleteOlderThanCalls += days
        return 0
    }

    /** Everything that is not today: the fake has no clock, so tests put history items in [history]. */
    val history = MutableStateFlow<List<Item>>(emptyList())

    override fun observeHistory(): Flow<List<Item>> = history

    override suspend fun purgeStaleMissing(cutoffMillis: Long): Int = 0

    override suspend fun fileOwnerIds(): Set<String> = items.value.filter { it.localPath != null }.map { it.id }.toSet()

    override suspend fun purgeAll(): Int = items.value.size.also { items.value = emptyList() }

    private fun setStatus(id: String, status: SyncStatus): Boolean {
        if (items.value.none { it.id == id }) return false
        items.update { list -> list.map { if (it.id == id) it.copy(syncStatus = status) else it } }
        return true
    }
}
