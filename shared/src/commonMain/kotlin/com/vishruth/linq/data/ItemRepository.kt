package com.vishruth.linq.data

import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.dayRangeContaining
import com.vishruth.linq.core.systemZoneId
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Single access point for items. Deleting an item or cleaning up old items also removes its stored file.
 * [zoneId] is read on every call so a time zone change is picked up without a restart.
 */
class ItemRepository(
    private val dao: ItemDao,
    private val fileStore: FileStore,
    private val clock: Clock,
    private val zoneId: () -> String = ::systemZoneId,
) {
    /** Inserts [item]. Returns true if it was new, false if an item with the same id already existed. */
    suspend fun insert(item: Item): Boolean = dao.insert(item.toEntity()) != NOT_INSERTED

    /** Items created today (device-local midnight to midnight), newest first. */
    fun observeToday(): Flow<List<Item>> = observeByDay(clock.nowMillis())

    /** Items created on the local day that contains [anyTimeOfDayMillis], newest first. */
    fun observeByDay(anyTimeOfDayMillis: Long): Flow<List<Item>> {
        val range = dayRangeContaining(anyTimeOfDayMillis, zoneId())
        return dao.observeRange(range.startMillis, range.endMillis).map { list -> list.map { it.toDomain() } }
    }

    fun observeAll(): Flow<List<Item>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun get(id: String): Item? = dao.get(id)?.toDomain()

    /** Deletes the row and its stored file. Returns false if no such item exists. */
    suspend fun delete(id: String): Boolean {
        val entity = dao.get(id) ?: return false
        dao.delete(id)
        entity.localPath?.let { fileStore.delete(it) }
        return true
    }

    suspend fun markSynced(id: String): Boolean = dao.updateSyncStatus(id, SyncStatus.SYNCED.name) > 0

    suspend fun markFailed(id: String): Boolean = dao.updateSyncStatus(id, SyncStatus.FAILED.name) > 0

    /** Items waiting to be sent, oldest first. */
    suspend fun getPending(): List<Item> = dao.getByStatus(SyncStatus.PENDING.name).map { it.toDomain() }

    /** Items created strictly after [cursor] (epoch millis), oldest first. */
    suspend fun itemsSince(cursor: Long): List<Item> = dao.getCreatedAfter(cursor).map { it.toDomain() }

    /** Deletes items (rows and files) older than [days] days. Returns the number of deleted items. */
    suspend fun deleteOlderThan(days: Int): Int {
        require(days >= 0) { "days must not be negative" }
        val cutoff = clock.nowMillis() - days * MILLIS_PER_DAY
        val expired = dao.getCreatedBefore(cutoff)
        for (entity in expired) {
            dao.delete(entity.id)
            entity.localPath?.let { fileStore.delete(it) }
        }
        return expired.size
    }

    private companion object {
        const val NOT_INSERTED = -1L
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
    }
}
