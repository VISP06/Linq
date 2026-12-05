package com.vishruth.linq.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ItemDao {
    /** Returns the new row id, or -1 when an item with the same id already exists. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(item: ItemEntity): Long

    @Query("SELECT * FROM items WHERE createdAt >= :startMillis AND createdAt < :endMillis ORDER BY createdAt DESC")
    fun observeRange(startMillis: Long, endMillis: Long): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ItemEntity>>

    @Query("SELECT * FROM items")
    suspend fun getAll(): List<ItemEntity>

    @Query("DELETE FROM items")
    suspend fun deleteAll(): Int

    @Query("SELECT * FROM items WHERE id = :id")
    suspend fun get(id: String): ItemEntity?

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun delete(id: String): Int

    @Query("UPDATE items SET syncStatus = :status WHERE id = :id")
    suspend fun updateSyncStatus(id: String, status: String): Int

    @Query("SELECT * FROM items WHERE syncStatus = :status ORDER BY createdAt ASC")
    suspend fun getByStatus(status: String): List<ItemEntity>

    @Query("SELECT * FROM items WHERE createdAt > :cursor ORDER BY createdAt ASC")
    suspend fun getCreatedAfter(cursor: Long): List<ItemEntity>

    @Query("SELECT * FROM items WHERE createdAt < :cutoffMillis")
    suspend fun getCreatedBefore(cutoffMillis: Long): List<ItemEntity>
}
