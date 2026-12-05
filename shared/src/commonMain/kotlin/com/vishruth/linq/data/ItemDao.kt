package com.vishruth.linq.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Queries used by the UI exclude tombstones (`deletedAt IS NOT NULL`) and, on the desktop, phone files whose
 * bytes have not arrived yet (`fileStatus = MISSING` without a `syncSeq`; a desktop file still being added is
 * PENDING and stays visible with its progress). Sync queries include tombstones, and
 * never return `localOnly` rows or unnumbered rows.
 * The `...WithNextSeq` statements assign `max(syncSeq) + 1` inside the same SQL statement, so the number is
 * allocated atomically with the write (SQLite serializes writers).
 */
@Dao
interface ItemDao {
    /** Returns the new row id, or -1 when an item with the same id already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: ItemEntity): Long

    @Query(
        "INSERT OR IGNORE INTO items (id, createdAt, source, type, text, fileName, mimeType, sizeBytes, localPath, " +
            "syncStatus, syncSeq, deletedAt, localOnly, fileStatus) VALUES (:id, :createdAt, :source, :type, :text, " +
            ":fileName, :mimeType, :sizeBytes, :localPath, :syncStatus, " +
            "(SELECT COALESCE(MAX(syncSeq), 0) + 1 FROM items), :deletedAt, 0, :fileStatus)",
    )
    suspend fun insertWithNextSeq(
        id: String,
        createdAt: Long,
        source: String,
        type: String,
        text: String?,
        fileName: String?,
        mimeType: String?,
        sizeBytes: Long?,
        localPath: String?,
        syncStatus: String,
        deletedAt: Long?,
        fileStatus: String,
    ): Long

    @Query("SELECT COALESCE(MAX(syncSeq), 0) + 1 FROM items")
    suspend fun nextSeq(): Long

    @Query("SELECT COALESCE(MAX(syncSeq), 0) FROM items")
    suspend fun latestSeq(): Long

    @Query("SELECT COALESCE(MAX(syncSeq), 0) FROM items")
    fun observeLatestSeq(): Flow<Long>

    @Query(
        "SELECT * FROM items WHERE deletedAt IS NULL AND createdAt >= :startMillis AND createdAt < :endMillis " +
            "AND NOT (fileStatus = 'MISSING' AND syncSeq IS NULL AND syncStatus != 'PENDING') ORDER BY createdAt DESC",
    )
    fun observeRange(startMillis: Long, endMillis: Long): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE deletedAt IS NULL AND NOT (fileStatus = 'MISSING' AND syncSeq IS NULL AND syncStatus != 'PENDING') ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ItemEntity>>

    /** History: live, shared (not `localOnly`) items created before [endMillis], newest first. */
    @Query(
        "SELECT * FROM items WHERE deletedAt IS NULL AND localOnly = 0 AND createdAt < :endMillis " +
            "AND NOT (fileStatus = 'MISSING' AND syncSeq IS NULL AND syncStatus != 'PENDING') ORDER BY createdAt DESC",
    )
    fun observeBefore(endMillis: Long): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE deletedAt IS NULL")
    suspend fun getLive(): List<ItemEntity>

    /** Files that never got their bytes and were never numbered (a dead upload or import), created before [cutoffMillis]. */
    @Query("SELECT * FROM items WHERE fileStatus = 'MISSING' AND syncSeq IS NULL AND createdAt < :cutoffMillis")
    suspend fun getStaleMissing(cutoffMillis: Long): List<ItemEntity>

    /** Ids that own (or are about to own) a folder in the file store. */
    @Query("SELECT id FROM items WHERE localPath IS NOT NULL OR (fileStatus = 'MISSING' AND deletedAt IS NULL)")
    suspend fun getFileOwnerIds(): List<String>

    @Query("DELETE FROM items")
    suspend fun deleteAllRows(): Int

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun get(id: String): ItemEntity?

    /** Turns a live item into a tombstone and drops its content. Returns 0 if it is missing or already deleted. */
    @Query(
        "UPDATE items SET deletedAt = :deletedAt, syncStatus = :status, syncSeq = :syncSeq, text = NULL, " +
            "fileName = NULL, mimeType = NULL, sizeBytes = NULL, localPath = NULL WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun tombstone(id: String, deletedAt: Long, status: String, syncSeq: Long?): Int

    @Query(
        "UPDATE items SET deletedAt = :deletedAt, syncStatus = :status, " +
            "syncSeq = (SELECT COALESCE(MAX(syncSeq), 0) + 1 FROM items), text = NULL, fileName = NULL, " +
            "mimeType = NULL, sizeBytes = NULL, localPath = NULL WHERE id = :id AND deletedAt IS NULL",
    )
    suspend fun tombstoneWithNextSeq(id: String, deletedAt: Long, status: String): Int

    @Query("UPDATE items SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: String, status: String): Int

    /** Stores the server's sequence for our item. A live item becomes SYNCED; a tombstone keeps its status. */
    @Query(
        "UPDATE items SET syncSeq = :syncSeq, " +
            "syncStatus = CASE WHEN deletedAt IS NULL THEN :syncedStatus ELSE syncStatus END WHERE id = :id",
    )
    suspend fun acknowledge(id: String, syncSeq: Long, syncedStatus: String): Int

    @Query("UPDATE items SET syncSeq = :syncSeq, syncStatus = :status WHERE id = :id")
    suspend fun updateSeqAndStatus(id: String, syncSeq: Long, status: String): Int

    @Query("SELECT * FROM items WHERE syncStatus = :status AND localOnly = 0 ORDER BY createdAt ASC, id ASC")
    suspend fun getByStatus(status: String): List<ItemEntity>

    @Query("SELECT * FROM items WHERE syncStatus = :status AND localOnly = 0 ORDER BY createdAt ASC, id ASC")
    fun observeByStatus(status: String): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items WHERE syncSeq > :seq AND localOnly = 0 ORDER BY syncSeq ASC LIMIT :limit")
    suspend fun getAfterSeq(seq: Long, limit: Int): List<ItemEntity>

    @Query("SELECT id FROM items WHERE syncSeq IS NULL AND localOnly = 0 AND fileStatus != 'MISSING' " +
            "ORDER BY createdAt ASC, id ASC")
    suspend fun getUnnumberedIds(): List<String>

    @Query("UPDATE items SET syncSeq = (SELECT COALESCE(MAX(syncSeq), 0) + 1 FROM items) WHERE id = :id AND syncSeq IS NULL")
    suspend fun assignNextSeq(id: String): Int

    /** Live items created before [cutoffMillis], and tombstones deleted before it. */
    @Query(
        "SELECT * FROM items WHERE (deletedAt IS NULL AND createdAt < :cutoffMillis) " +
            "OR (deletedAt IS NOT NULL AND deletedAt < :cutoffMillis)",
    )
    suspend fun getExpired(cutoffMillis: Long): List<ItemEntity>

    /** Desktop: the bytes of a phone file arrived. Numbers it in the same statement. Returns 0 unless it was MISSING. */
    @Query(
        "UPDATE items SET fileStatus = :ready, localPath = :localPath, sizeBytes = :sizeBytes, mimeType = :mimeType, " +
            "syncSeq = (SELECT COALESCE(MAX(syncSeq), 0) + 1 FROM items) " +
            "WHERE id = :id AND deletedAt IS NULL AND fileStatus = :missing",
    )
    suspend fun markFileReadyWithNextSeq(
        id: String,
        localPath: String,
        sizeBytes: Long,
        mimeType: String?,
        ready: String,
        missing: String,
    ): Int

    /** Phone: the bytes of a laptop file arrived. Returns 0 unless it was MISSING and live. */
    @Query(
        "UPDATE items SET fileStatus = :ready, localPath = :localPath, sizeBytes = :sizeBytes, mimeType = :mimeType " +
            "WHERE id = :id AND deletedAt IS NULL AND fileStatus = :missing",
    )
    suspend fun markFileReady(
        id: String,
        localPath: String,
        sizeBytes: Long,
        mimeType: String?,
        ready: String,
        missing: String,
    ): Int

    @Query("UPDATE items SET fileStatus = :fileStatus WHERE id = :id")
    suspend fun setFileStatus(id: String, fileStatus: String): Int

    @Query("SELECT * FROM items WHERE fileStatus = :missing AND deletedAt IS NULL AND syncSeq IS NOT NULL ORDER BY syncSeq ASC")
    suspend fun getMissingFiles(missing: String): List<ItemEntity>

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun delete(id: String): Int
}
