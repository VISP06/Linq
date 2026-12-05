package com.vishruth.linq.net

import com.vishruth.linq.model.DeviceSource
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
)

/** The item as stored on the receiving device, or null if the source or type is unknown to this version. */
fun ItemDto.toItemOrNull(): Item? {
    val source = DeviceSource.entries.firstOrNull { it.name == source } ?: return null
    val type = ItemType.entries.firstOrNull { it.name == type } ?: return null
    return Item(
        id = id,
        createdAt = createdAt,
        source = source,
        type = type,
        text = text,
        syncStatus = SyncStatus.SYNCED,
        syncSeq = syncSeq,
        deletedAt = deletedAt,
    )
}
