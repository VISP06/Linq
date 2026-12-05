package com.vishruth.linq.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "paired_devices")
data class PairedDeviceEntity(
    @PrimaryKey val deviceId: String,
    val deviceName: String,
    val tokenHash: String,
    val pairedAt: Long,
    val lastSeenAt: Long,
)
