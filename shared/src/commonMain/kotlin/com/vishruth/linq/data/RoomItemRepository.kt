package com.vishruth.linq.data

import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.DAY_CHECK_MILLIS
import com.vishruth.linq.core.currentDay
import com.vishruth.linq.core.dayRangeContaining
import com.vishruth.linq.core.systemZoneId
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.SyncStatus
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * [ItemRepository] backed by Room.
 *
 * [assignsSeq] is true on the sync authority (the desktop): it numbers every created and deleted item.
 * On the phone it is false and sequence numbers only come from the server through [applyRemote].
 * [zoneId] is read on every call so a time zone change is picked up without a restart.
 */
class RoomItemRepository(
    private val dao: ItemDao,
    private val fileStore: FileStore,
    private val clock: Clock,
    private val zoneId: () -> String = ::systemZoneId,
    private val assignsSeq: Boolean = false,
    private val dayCheckMillis: Long = DAY_CHECK_MILLIS,
) : ItemRepository {
    private val writeMutex = Mutex()
    private val mutableDeletedIds = MutableSharedFlow<String>(extraBufferCapacity = DELETED_BUFFER)

    override val deletedIds: SharedFlow<String> = mutableDeletedIds.asSharedFlow()

    override suspend fun insert(item: Item): Boolean =
        if (assignsSeq && item.syncSeq == null && !item.localOnly && item.fileStatus != FileStatus.MISSING) {
            insertWithNextSeq(item)
        } else {
            dao.insert(item.toEntity()) != NOT_INSERTED
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeToday(): Flow<List<Item>> = currentDay(clock, zoneId, dayCheckMillis)
        .flatMapLatest { day -> dao.observeRange(day.startMillis, day.endMillis) }
        .map { list -> list.map { it.toDomain() } }

    @OptIn(ExperimentalCoroutinesApi::class)
    override fun observeHistory(): Flow<List<Item>> = currentDay(clock, zoneId, dayCheckMillis)
        .flatMapLatest { day -> dao.observeBefore(day.startMillis) }
        .map { list -> list.map { it.toDomain() } }

    override fun observeByDay(anyTimeOfDayMillis: Long): Flow<List<Item>> {
        val range = dayRangeContaining(anyTimeOfDayMillis, zoneId())
        return dao.observeRange(range.startMillis, range.endMillis).map { list -> list.map { it.toDomain() } }
    }

    override fun observeAll(): Flow<List<Item>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun get(id: String): Item? = dao.get(id)?.toDomain()

    override suspend fun delete(id: String): Boolean = writeMutex.withLock {
        val entity = dao.get(id) ?: return false
        if (entity.deletedAt != null) return false
        val now = clock.nowMillis()
        val changed = if (entity.localOnly) {
            dao.tombstone(id, now, SyncStatus.SYNCED.name, null)
        } else if (assignsSeq) {
            dao.tombstoneWithNextSeq(id, now, SyncStatus.PENDING.name)
        } else {
            dao.tombstone(id, now, SyncStatus.PENDING.name, entity.syncSeq)
        }
        if (changed == 0) return false
        entity.localPath?.let { fileStore.delete(it) }
        mutableDeletedIds.tryEmit(id)
        true
    }

    override suspend fun markFileReady(id: String, localPath: String, sizeBytes: Long, mimeType: String?): Long? =
        writeMutex.withLock {
            val ready = FileStatus.READY.name
            val missing = FileStatus.MISSING.name
            val changed = if (assignsSeq) {
                dao.markFileReadyWithNextSeq(id, localPath, sizeBytes, mimeType, ready, missing)
            } else {
                dao.markFileReady(id, localPath, sizeBytes, mimeType, ready, missing)
            }
            if (changed == 0) null else dao.get(id)?.syncSeq
        }

    override suspend fun markFileFailed(id: String): Boolean = dao.setFileStatus(id, FileStatus.FAILED.name) > 0

    override suspend fun markFileMissing(id: String): Boolean = dao.setFileStatus(id, FileStatus.MISSING.name) > 0

    override suspend fun getMissingFiles(): List<Item> = dao.getMissingFiles(FileStatus.MISSING.name).map { it.toDomain() }

    override suspend fun deleteAll(): Int {
        val live = dao.getLive()
        return live.count { delete(it.id) }
    }

    override suspend fun markSynced(id: String): Boolean = dao.updateSyncStatus(id, SyncStatus.SYNCED.name) > 0

    override suspend fun markFailed(id: String): Boolean = dao.updateSyncStatus(id, SyncStatus.FAILED.name) > 0

    override suspend fun markPending(id: String): Boolean = dao.updateSyncStatus(id, SyncStatus.PENDING.name) > 0

    override suspend fun getPending(): List<Item> = dao.getByStatus(SyncStatus.PENDING.name).map { it.toDomain() }

    override fun observePending(): Flow<List<Item>> =
        dao.observeByStatus(SyncStatus.PENDING.name).map { list -> list.map { it.toDomain() } }

    override suspend fun acknowledge(id: String, syncSeq: Long): Boolean = writeMutex.withLock {
        dao.acknowledge(id, syncSeq, SyncStatus.SYNCED.name) > 0
    }

    override suspend fun nextSeq(): Long = dao.nextSeq()

    override suspend fun latestSeq(): Long = dao.latestSeq()

    override fun observeLatestSeq(): Flow<Long> = dao.observeLatestSeq()

    override suspend fun itemsAfterSeq(seq: Long, limit: Int): List<Item> {
        require(limit > 0) { "limit must be positive" }
        return dao.getAfterSeq(seq, limit).map { it.toDomain() }
    }

    override suspend fun applyRemote(item: Item): ApplyResult = writeMutex.withLock {
        val incoming = item.asRemote()
        val existing = dao.get(incoming.id)
        when {
            existing?.localOnly == true -> ApplyResult.UNCHANGED
            existing == null -> {
                insertRemote(incoming)
                ApplyResult.INSERTED
            }
            existing.deletedAt != null -> confirmTombstone(existing, incoming)
            incoming.isDeleted -> {
                applyRemoteTombstone(existing, incoming)
                ApplyResult.APPLIED
            }
            else -> acknowledge(existing, incoming)
        }
    }

    override suspend fun backfillSeq(): Int = writeMutex.withLock {
        dao.getUnnumberedIds().count { dao.assignNextSeq(it) > 0 }
    }

    override suspend fun deleteOlderThan(days: Int): Int {
        require(days >= 0) { "days must not be negative" }
        val cutoff = clock.nowMillis() - days * MILLIS_PER_DAY
        val expired = dao.getExpired(cutoff)
        for (entity in expired) {
            dao.delete(entity.id)
            entity.localPath?.let { fileStore.delete(it) }
        }
        return expired.size
    }

    override suspend fun purgeStaleMissing(cutoffMillis: Long): Int = writeMutex.withLock {
        val stale = dao.getStaleMissing(cutoffMillis)
        for (entity in stale) {
            dao.delete(entity.id)
            entity.localPath?.let { fileStore.delete(it) }
        }
        stale.size
    }

    override suspend fun fileOwnerIds(): Set<String> = dao.getFileOwnerIds().toSet()

    override suspend fun purgeAll(): Int = writeMutex.withLock { dao.deleteAllRows() }

    private suspend fun insertWithNextSeq(item: Item): Boolean = dao.insertWithNextSeq(
        id = item.id,
        createdAt = item.createdAt,
        source = item.source.name,
        type = item.type.name,
        text = item.text,
        fileName = item.fileName,
        mimeType = item.mimeType,
        sizeBytes = item.sizeBytes,
        localPath = item.localPath,
        syncStatus = item.syncStatus.name,
        deletedAt = item.deletedAt,
        fileStatus = item.fileStatus.name,
    ) != NOT_INSERTED

    private suspend fun insertRemote(incoming: Item) {
        if (assignsSeq) insertWithNextSeq(incoming.copy(syncSeq = null)) else dao.insert(incoming.toEntity())
    }

    private suspend fun applyRemoteTombstone(existing: ItemEntity, incoming: Item) {
        val deletedAt = requireNotNull(incoming.deletedAt) { "tombstone without deletedAt" }
        if (assignsSeq) {
            dao.tombstoneWithNextSeq(existing.id, deletedAt, SyncStatus.SYNCED.name)
        } else {
            dao.tombstone(existing.id, deletedAt, SyncStatus.SYNCED.name, incoming.syncSeq ?: existing.syncSeq)
        }
        existing.localPath?.let { fileStore.delete(it) }
        mutableDeletedIds.tryEmit(existing.id)
    }

    /**
     * A tombstone already exists. On the phone, a server tombstone confirms it, and a server live copy of a
     * tombstone that was never numbered means the server has the item, so the deletion must still be sent.
     */
    private suspend fun confirmTombstone(existing: ItemEntity, incoming: Item): ApplyResult {
        val seq = incoming.syncSeq ?: return ApplyResult.UNCHANGED
        if (assignsSeq) return ApplyResult.UNCHANGED
        if (!incoming.isDeleted) {
            if (existing.syncSeq != null) return ApplyResult.UNCHANGED
            dao.updateSeqAndStatus(existing.id, seq, SyncStatus.PENDING.name)
            return ApplyResult.APPLIED
        }
        if (existing.syncSeq == seq && existing.syncStatus == SyncStatus.SYNCED.name) return ApplyResult.UNCHANGED
        dao.updateSeqAndStatus(existing.id, seq, SyncStatus.SYNCED.name)
        return ApplyResult.APPLIED
    }

    /** A live item exists and a live copy arrived. On the phone this is the server acknowledging our item. */
    private suspend fun acknowledge(existing: ItemEntity, incoming: Item): ApplyResult {
        val seq = incoming.syncSeq
        if (assignsSeq || seq == null || existing.syncSeq == seq) return ApplyResult.UNCHANGED
        dao.updateSeqAndStatus(existing.id, seq, SyncStatus.SYNCED.name)
        return ApplyResult.APPLIED
    }

    /** Remote items are always stored as synced, and a tombstone never keeps content. */
    private fun Item.asRemote(): Item {
        val synced = copy(syncStatus = SyncStatus.SYNCED, localOnly = false)
        return if (isDeleted) {
            synced.copy(text = null, fileName = null, mimeType = null, sizeBytes = null, localPath = null)
        } else {
            synced
        }
    }

    private companion object {
        const val NOT_INSERTED = -1L
        const val DELETED_BUFFER = 64
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
    }
}
