package com.vishruth.linq.data

import com.vishruth.linq.model.Item
import kotlinx.coroutines.flow.Flow

/** Single access point for items. */
interface ItemRepository {
    /** Inserts [item]. Returns true if it was new, false if an item with the same id already existed. */
    suspend fun insert(item: Item): Boolean

    /** Items created today (device-local midnight to midnight), newest first. */
    fun observeToday(): Flow<List<Item>>

    /** Items created on the local day that contains [anyTimeOfDayMillis], newest first. */
    fun observeByDay(anyTimeOfDayMillis: Long): Flow<List<Item>>

    fun observeAll(): Flow<List<Item>>

    suspend fun get(id: String): Item?

    /** Deletes the row and its stored file. Returns false if no such item exists. */
    suspend fun delete(id: String): Boolean

    /** Deletes only the row and returns the removed item, so the delete can be undone. The file is kept. */
    suspend fun removeRow(id: String): Item?

    /** Deletes the stored file of [item], if it has one. */
    suspend fun purgeFile(item: Item)

    /** Deletes every item (rows and files). Returns the number of deleted items. */
    suspend fun deleteAll(): Int

    suspend fun markSynced(id: String): Boolean

    suspend fun markFailed(id: String): Boolean

    /** Items waiting to be sent, oldest first. */
    suspend fun getPending(): List<Item>

    /** Items created strictly after [cursor] (epoch millis), oldest first. */
    suspend fun itemsSince(cursor: Long): List<Item>

    /** Deletes items (rows and files) older than [days] days. Returns the number of deleted items. */
    suspend fun deleteOlderThan(days: Int): Int
}
