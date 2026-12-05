package com.vishruth.linq.model

/**
 * A clipboard entry shared between devices.
 *
 * [id] is a UUID created by the originating device, so syncing the same item twice is a no-op.
 * [localPath] is relative to the file store root and is null for text items.
 */
data class Item(
    val id: String,
    val createdAt: Long,
    val source: DeviceSource,
    val type: ItemType,
    val text: String? = null,
    val fileName: String? = null,
    val mimeType: String? = null,
    val sizeBytes: Long? = null,
    val localPath: String? = null,
    val syncStatus: SyncStatus = SyncStatus.PENDING,
)
