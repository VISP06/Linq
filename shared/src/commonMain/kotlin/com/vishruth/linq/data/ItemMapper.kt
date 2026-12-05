package com.vishruth.linq.data

import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus

internal fun Item.toEntity(): ItemEntity = ItemEntity(
    id = id,
    createdAt = createdAt,
    source = source.name,
    type = type.name,
    text = text,
    fileName = fileName,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    localPath = localPath,
    syncStatus = syncStatus.name,
)

internal fun ItemEntity.toDomain(): Item = Item(
    id = id,
    createdAt = createdAt,
    source = DeviceSource.valueOf(source),
    type = ItemType.valueOf(type),
    text = text,
    fileName = fileName,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    localPath = localPath,
    syncStatus = SyncStatus.valueOf(syncStatus),
)
