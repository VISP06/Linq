package com.vishruth.linq.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "items",
    indices = [Index(value = ["createdAt"]), Index(value = ["syncStatus"])],
)
data class ItemEntity(
    @PrimaryKey val id: String,
    val createdAt: Long,
    val source: String,
    val type: String,
    val text: String?,
    val fileName: String?,
    val mimeType: String?,
    val sizeBytes: Long?,
    val localPath: String?,
    val syncStatus: String,
)
