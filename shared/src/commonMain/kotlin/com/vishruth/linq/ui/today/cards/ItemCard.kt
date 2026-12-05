package com.vishruth.linq.ui.today.cards

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.ui.today.ThumbnailLoader

/** [showSyncStatus] is true on the phone, where items wait to be sent; the laptop stores them directly. */
@Composable
fun ItemCard(
    item: Item,
    nowMillis: Long,
    thumbnailLoader: ThumbnailLoader,
    showSyncStatus: Boolean,
    onCopy: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val marker = if (showSyncStatus) item.syncMarker() else null
    when (item.type) {
        ItemType.TEXT, ItemType.LINK -> TextCard(item, nowMillis, onCopy, onOpen, onDelete, modifier, marker, onRetry)
        ItemType.IMAGE -> ImageCard(item, nowMillis, thumbnailLoader, onDelete, modifier, marker, onRetry)
        ItemType.FILE -> FileCard(item, nowMillis, onDelete, modifier, marker, onRetry)
    }
}

/** The marker for an item, or null when it is synced. */
fun Item.syncMarker(): SyncMarker? = when (syncStatus) {
    SyncStatus.PENDING -> SyncMarker.PENDING
    SyncStatus.FAILED -> SyncMarker.FAILED
    SyncStatus.SYNCED -> null
}
