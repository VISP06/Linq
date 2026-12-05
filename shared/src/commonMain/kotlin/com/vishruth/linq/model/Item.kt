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
 * [fileStatus] tells whether the bytes of an IMAGE/FILE item are here yet.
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
    val fileStatus: FileStatus = FileStatus.NONE,
) {
    val isDeleted: Boolean get() = deletedAt != null

    val isFile: Boolean get() = type == ItemType.IMAGE || type == ItemType.FILE
}
