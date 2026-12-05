package com.vishruth.linq.data

import com.vishruth.linq.model.Item
import com.vishruth.linq.model.SyncStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** In-memory [ItemRepository] for tests. Every stored item counts as "today". */
class FakeItemRepository : ItemRepository {
    val items = MutableStateFlow<List<Item>>(emptyList())
    val purged = mutableListOf<Item>()
    var failInserts = false

    private fun newestFirst(list: List<Item>) = list.sortedByDescending { it.createdAt }

    override suspend fun insert(item: Item): Boolean {
        check(!failInserts) { "insert failed" }
        if (items.value.any { it.id == item.id }) return false
        items.update { it + item }
        return true
    }

    override fun observeToday(): Flow<List<Item>> = items.map(::newestFirst)

    override fun observeByDay(anyTimeOfDayMillis: Long): Flow<List<Item>> = observeToday()

    override fun observeAll(): Flow<List<Item>> = observeToday()

    override suspend fun get(id: String): Item? = items.value.firstOrNull { it.id == id }

    override suspend fun delete(id: String): Boolean = removeRow(id)?.also { purged += it } != null

    override suspend fun removeRow(id: String): Item? {
        val found = get(id) ?: return null
        items.update { list -> list.filterNot { it.id == id } }
        return found
    }

    override suspend fun purgeFile(item: Item) {
        purged += item
    }

    override suspend fun deleteAll(): Int {
        val count = items.value.size
        purged += items.value
        items.value = emptyList()
        return count
    }

    override suspend fun markSynced(id: String): Boolean = setStatus(id, SyncStatus.SYNCED)

    override suspend fun markFailed(id: String): Boolean = setStatus(id, SyncStatus.FAILED)

    override suspend fun getPending(): List<Item> = items.value.filter { it.syncStatus == SyncStatus.PENDING }

    override suspend fun itemsSince(cursor: Long): List<Item> = items.value.filter { it.createdAt > cursor }

    override suspend fun deleteOlderThan(days: Int): Int = 0

    private fun setStatus(id: String, status: SyncStatus): Boolean {
        if (items.value.none { it.id == id }) return false
        items.update { list -> list.map { if (it.id == id) it.copy(syncStatus = status) else it } }
        return true
    }
}
