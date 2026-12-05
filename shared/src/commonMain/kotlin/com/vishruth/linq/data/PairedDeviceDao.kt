package com.vishruth.linq.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PairedDeviceDao {
    /** Inserts or replaces by device id, so pairing the same device again replaces its old token hash. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(device: PairedDeviceEntity)

    @Query("SELECT * FROM paired_devices ORDER BY pairedAt DESC")
    fun observeAll(): Flow<List<PairedDeviceEntity>>

    @Query("SELECT * FROM paired_devices")
    suspend fun getAll(): List<PairedDeviceEntity>

    @Query("SELECT * FROM paired_devices WHERE deviceId = :deviceId")
    suspend fun get(deviceId: String): PairedDeviceEntity?

    @Query("DELETE FROM paired_devices WHERE deviceId = :deviceId")
    suspend fun delete(deviceId: String): Int

    @Query("UPDATE paired_devices SET deviceName = :deviceName WHERE deviceId = :deviceId")
    suspend fun rename(deviceId: String, deviceName: String): Int

    @Query("UPDATE paired_devices SET lastSeenAt = :lastSeenAt WHERE deviceId = :deviceId")
    suspend fun updateLastSeen(deviceId: String, lastSeenAt: Long): Int
}
