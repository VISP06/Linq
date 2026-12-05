package com.vishruth.linq.data

/** The settings the phone's sync engine reads and writes. */
interface SyncSettings {
    /** Highest server `syncSeq` received from the laptop (by pull or event). */
    suspend fun loadSyncCursor(): Long

    suspend fun setLastSyncCursor(cursor: Long)

    /** This phone's current name, sent to the laptop on connect. */
    suspend fun loadDeviceName(): String

    /** This phone's stable device id (sent to `/verify`). */
    suspend fun loadDeviceId(): String
}
