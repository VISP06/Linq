package com.vishruth.linq.model

/**
 * A clipboard entry shared between devices.
 *
 * [id] is a UUID created by the originating device, so syncing the same item twice is a no-op.
 * [localPath] is relative to the file store root and is null for text items.
 * [syncSeq] is the sequence number assigned by the server (the desktop) on every change, and is null
 * until the server has acknowledged the item. [deletedAt] marks a tombstone: the item was deleted, its
 * content is gone, and the row only stays so the deletion can propagate to the other device.
 * [localOnly] items (debug samples) never get a sequence number and are never synced.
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
    val syncSeq: Long? = null,
    val deletedAt: Long? = null,
    val localOnly: Boolean = false,
) {
    val isDeleted: Boolean get() = deletedAt != null
}
