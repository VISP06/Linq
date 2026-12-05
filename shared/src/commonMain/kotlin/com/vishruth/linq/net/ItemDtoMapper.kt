package com.vishruth.linq.net

import com.vishruth.linq.data.FileNameSanitizer
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus

fun Item.toDto(): ItemDto = ItemDto(
    id = id,
    createdAt = createdAt,
    source = source.name,
    type = type.name,
    text = if (isDeleted) null else text,
    deletedAt = deletedAt,
    syncSeq = syncSeq,
    fileName = if (isDeleted) null else fileName,
    mimeType = if (isDeleted) null else mimeType,
    sizeBytes = if (isDeleted) null else sizeBytes,
)

/**
 * The item as stored on the receiving device, or null if the source or type is unknown to this version.
 * A live IMAGE/FILE item arrives as MISSING: only its metadata is here, the bytes are downloaded afterwards.
 */
fun ItemDto.toItemOrNull(): Item? {
    val source = DeviceSource.entries.firstOrNull { it.name == source } ?: return null
    val type = ItemType.entries.firstOrNull { it.name == type } ?: return null
    val isFile = type == ItemType.IMAGE || type == ItemType.FILE
    return Item(
        id = id,
        createdAt = createdAt,
        source = source,
        type = type,
        text = if (isFile) null else text,
        fileName = if (isFile) fileName?.let { FileNameSanitizer.sanitize(it, mimeType) } else null,
        mimeType = if (isFile) mimeType else null,
        sizeBytes = if (isFile) sizeBytes else null,
        syncStatus = SyncStatus.SYNCED,
        syncSeq = syncSeq,
        deletedAt = deletedAt,
        fileStatus = if (isFile && deletedAt == null) FileStatus.MISSING else FileStatus.NONE,
    )
}
