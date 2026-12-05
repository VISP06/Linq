package com.vishruth.linq.data

import com.vishruth.linq.model.Item
import kotlinx.coroutines.flow.Flow

/**
 * Single access point for items.
 *
 * Deleting is a soft delete: the row stays as a tombstone (`deletedAt` set, content and file removed) so the
 * deletion can reach the other device. Queries that feed the UI never return tombstones.
 */
interface ItemRepository {
    /**
     * Inserts [item]. Returns true if it was new, false if an item with the same id already existed.
     * On the sync authority (desktop) a null `syncSeq` is replaced by the next sequence number.
     */
    suspend fun insert(item: Item): Boolean

    /** Live items created today (device-local midnight to midnight), newest first. */
    fun observeToday(): Flow<List<Item>>

    /** Live items created on the local day that contains [anyTimeOfDayMillis], newest first. */
    fun observeByDay(anyTimeOfDayMillis: Long): Flow<List<Item>>

    /** All live items, newest first. */
    fun observeAll(): Flow<List<Item>>

    /** The item with [id], including a tombstone. */
    suspend fun get(id: String): Item?

    /**
     * Soft-deletes the item: sets `deletedAt`, drops its content, removes its file and marks it
     * [com.vishruth.linq.model.SyncStatus.PENDING] (deletion not yet propagated). Returns false if the item
     * does not exist or is already deleted.
     */
    suspend fun delete(id: String): Boolean

    /** Soft-deletes every live item. Returns the number of deleted items. */
    suspend fun deleteAll(): Int

    suspend fun markSynced(id: String): Boolean

    suspend fun markFailed(id: String): Boolean

    /** Items (and tombstones) waiting to be sent, oldest first. */
    suspend fun getPending(): List<Item>

    /** The next free sequence number (`max(syncSeq) + 1`). Insert and delete assign it atomically themselves. */
    suspend fun nextSeq(): Long

    /** Highest assigned sequence number, or 0 when there is none. */
    suspend fun latestSeq(): Long

    /** Items and tombstones with `syncSeq > seq`, ordered by sequence, at most [limit]. */
    suspend fun itemsAfterSeq(seq: Long, limit: Int): List<Item>

    /**
     * Idempotent upsert of an item that came from the other device. A tombstone always wins over a live item.
     * Remote items are stored as [com.vishruth.linq.model.SyncStatus.SYNCED].
     */
    suspend fun applyRemote(item: Item): ApplyResult

    /** Numbers items that have no sequence yet, in `createdAt` order. Returns how many were numbered. */
    suspend fun backfillSeq(): Int

    /**
     * Purges live items created more than [days] days ago and tombstones deleted more than [days] days ago,
     * including their files. Returns the number of purged rows.
     */
    suspend fun deleteOlderThan(days: Int): Int
}
