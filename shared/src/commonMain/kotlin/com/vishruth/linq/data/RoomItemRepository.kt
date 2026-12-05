package com.vishruth.linq.data

import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.dayRangeContaining
import com.vishruth.linq.core.systemZoneId
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * [ItemRepository] backed by Room. Deleting an item or cleaning up old items also removes its stored file.
 * [zoneId] is read on every call so a time zone change is picked up without a restart.
 */
class RoomItemRepository(
    private val dao: ItemDao,
    private val fileStore: FileStore,
    private val clock: Clock,
    private val zoneId: () -> String = ::systemZoneId,
) : ItemRepository {
    override suspend fun insert(item: Item): Boolean = dao.insert(item.toEntity()) != NOT_INSERTED

    override fun observeToday(): Flow<List<Item>> = observeByDay(clock.nowMillis())

    override fun observeByDay(anyTimeOfDayMillis: Long): Flow<List<Item>> {
        val range = dayRangeContaining(anyTimeOfDayMillis, zoneId())
        return dao.observeRange(range.startMillis, range.endMillis).map { list -> list.map { it.toDomain() } }
    }

    override fun observeAll(): Flow<List<Item>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun get(id: String): Item? = dao.get(id)?.toDomain()

    override suspend fun delete(id: String): Boolean {
        val entity = dao.get(id) ?: return false
        dao.delete(id)
        entity.localPath?.let { fileStore.delete(it) }
        return true
    }

    override suspend fun markSynced(id: String): Boolean = dao.updateSyncStatus(id, SyncStatus.SYNCED.name) > 0

    override suspend fun markFailed(id: String): Boolean = dao.updateSyncStatus(id, SyncStatus.FAILED.name) > 0

    override suspend fun getPending(): List<Item> = dao.getByStatus(SyncStatus.PENDING.name).map { it.toDomain() }

    override suspend fun itemsSince(cursor: Long): List<Item> = dao.getCreatedAfter(cursor).map { it.toDomain() }

    override suspend fun deleteOlderThan(days: Int): Int {
        require(days >= 0) { "days must not be negative" }
        val cutoff = clock.nowMillis() - days * MILLIS_PER_DAY
        val expired = dao.getCreatedBefore(cutoff)
        for (entity in expired) {
            dao.delete(entity.id)
            entity.localPath?.let { fileStore.delete(it) }
        }
        return expired.size
    }

    override suspend fun removeRow(id: String): Item? {
        val entity = dao.get(id) ?: return null
        dao.delete(id)
        return entity.toDomain()
    }

    override suspend fun purgeFile(item: Item) {
        item.localPath?.let { fileStore.delete(it) }
    }

    override suspend fun deleteAll(): Int {
        val all = dao.getAll()
        dao.deleteAll()
        all.forEach { entity -> entity.localPath?.let { fileStore.delete(it) } }
        return all.size
    }

    private companion object {
        const val NOT_INSERTED = -1L
        const val MILLIS_PER_DAY = 24L * 60 * 60 * 1000
    }
}

