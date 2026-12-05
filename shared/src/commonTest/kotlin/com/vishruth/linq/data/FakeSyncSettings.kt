package com.vishruth.linq.data

class FakeSyncSettings(var cursor: Long = 0L, var name: String = "Pixel") : SyncSettings {
    val savedCursors = mutableListOf<Long>()

    override suspend fun loadSyncCursor(): Long = cursor

    override suspend fun setLastSyncCursor(cursor: Long) {
        this.cursor = cursor
        savedCursors += cursor
    }

    override suspend fun loadDeviceName(): String = name

    var deviceId = "phone-1"

    override suspend fun loadDeviceId(): String = deviceId
}
