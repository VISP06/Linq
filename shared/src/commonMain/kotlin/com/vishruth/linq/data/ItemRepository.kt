package com.vishruth.linq.data

import com.vishruth.linq.model.Item
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow

/**
 * Single access point for items.
 *
 * Deleting is a soft delete: the row stays as a tombstone (`deletedAt` set, content and file removed) so the
 * deletion can reach the other device. Queries that feed the UI never return tombstones.
 */
interface ItemRepository {
    /**
     * Inserts [item]. Returns true if it was new, false if an item with the same id already existed.
     * On the sync authority (desktop) a null `syncSeq` is replaced by the next sequence number, unless the item
     * is `localOnly` or a file whose bytes are still MISSING (it is numbered by [markFileReady]).
     */
    suspend fun insert(item: Item): Boolean

    /**
     * The bytes of a MISSING file are now stored at [localPath]. On the desktop this also assigns the item's
     * sequence number, which publishes it. Returns the item's `syncSeq` after the change, or null if the item is
     * not a live MISSING item (deleted meanwhile, already READY, unknown).
     */
    suspend fun markFileReady(id: String, localPath: String, sizeBytes: Long, mimeType: String?): Long?

    /** The file of [id] cannot be transferred (permanent error). */
    suspend fun markFileFailed(id: String): Boolean

    /** Sets a FAILED file back to MISSING so it is downloaded again. */
    suspend fun markFileMissing(id: String): Boolean

    /** Live, numbered items whose bytes still have to be downloaded, in sequence order. */
    suspend fun getMissingFiles(): List<Item>

    /** Ids of items that were just deleted (locally or by the other device), so running transfers can stop. */
    val deletedIds: SharedFlow<String>

    /**
     * Live items created today (device-local midnight to midnight), newest first. It switches to the new day at
     * local midnight by itself (no restart needed).
     */
    fun observeToday(): Flow<List<Item>>

    /** History: live items created before today (it follows midnight too), newest first. `localOnly` samples are left out. */
    fun observeHistory(): Flow<List<Item>>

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

    /** Sets a FAILED item back to PENDING so it is sent again. */
    suspend fun markPending(id: String): Boolean

    /** Items (and tombstones) waiting to be sent, oldest first. Never includes `localOnly` items. */
    suspend fun getPending(): List<Item>

    /** Live view of [getPending]. */
    fun observePending(): Flow<List<Item>>

    /**
     * The server stored our item under [syncSeq]. A live item becomes SYNCED. If it was deleted locally in the
     * meantime, the tombstone keeps PENDING, so the deletion is still sent.
     */
    suspend fun acknowledge(id: String, syncSeq: Long): Boolean

    /** The next free sequence number (`max(syncSeq) + 1`). Insert and delete assign it atomically themselves. */
    suspend fun nextSeq(): Long

    /** Highest assigned sequence number, or 0 when there is none. */
    suspend fun latestSeq(): Long

    /** Live view of [latestSeq]. Emits whenever the items table changes. */
    fun observeLatestSeq(): Flow<Long>

    /** Items and tombstones with `syncSeq > seq`, ordered by sequence, at most [limit]. */
    suspend fun itemsAfterSeq(seq: Long, limit: Int): List<Item>

    /**
     * Idempotent upsert of an item that came from the other device. A tombstone always wins over a live item.
     * Remote items are stored as [com.vishruth.linq.model.SyncStatus.SYNCED]. On the phone, a live copy of an item
     * that is a local tombstone the server has not numbered yet gives the tombstone that sequence and marks it
     * PENDING, so the deletion reaches the server.
     */
    suspend fun applyRemote(item: Item): ApplyResult

    /** Numbers items that have no sequence yet, in `createdAt` order. Returns how many were numbered. */
    suspend fun backfillSeq(): Int

    /**
     * Purges live items created more than [days] days ago and tombstones deleted more than [days] days ago,
     * including their files. Returns the number of purged rows.
     */
    suspend fun deleteOlderThan(days: Int): Int

    /**
     * Purges (not propagated) file items that never got their bytes and were never numbered (a dead upload or import),
     * created before [cutoffMillis]. Returns the number of purged rows.
     */
    suspend fun purgeStaleMissing(cutoffMillis: Long): Int

    /** Ids whose file-store folder is still needed: items with a stored file or bytes on the way. */
    suspend fun fileOwnerIds(): Set<String>

    /** Removes every row, tombstones included, without telling the other device. Files are the caller's job. */
    suspend fun purgeAll(): Int
}
