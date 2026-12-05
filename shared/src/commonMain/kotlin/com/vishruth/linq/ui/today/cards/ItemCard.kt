package com.vishruth.linq.ui.today.cards

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.client.TransferProgress
import com.vishruth.linq.ui.today.ThumbnailLoader

/** Everything a card can do, as callbacks bound to one item. */
class ItemCardActions(
    val onCopy: () -> Unit,
    val onOpen: () -> Unit,
    val onDelete: () -> Unit,
    val onRetry: () -> Unit,
    val onCopyImage: () -> Unit,
    val onSave: () -> Unit,
    val onOpenPreview: () -> Unit,
    val onOpenFile: () -> Unit,
)

/** [showSyncStatus] is true on the phone, where items wait to be sent; the laptop stores them directly. */
@Composable
fun ItemCard(
    item: Item,
    nowMillis: Long,
    thumbnailLoader: ThumbnailLoader,
    showSyncStatus: Boolean,
    transfer: TransferProgress?,
    failureReason: String?,
    actions: ItemCardActions,
    modifier: Modifier = Modifier,
) {
    val marker = if (showSyncStatus) item.syncMarker() else null
    when (item.type) {
        ItemType.TEXT, ItemType.LINK ->
            TextCard(item, nowMillis, actions.onCopy, actions.onOpen, actions.onDelete, modifier, marker, actions.onRetry)
        ItemType.IMAGE -> ImageCard(
            item = item,
            nowMillis = nowMillis,
            thumbnailLoader = thumbnailLoader,
            transfer = transfer,
            failureReason = failureReason,
            actions = ImageCardActions(actions.onCopyImage, actions.onSave, actions.onOpenPreview, actions.onRetry, actions.onDelete),
            modifier = modifier,
            marker = marker,
        )
        ItemType.FILE -> FileCard(
            item = item,
            nowMillis = nowMillis,
            transfer = transfer,
            failureReason = failureReason,
            actions = FileCardActions(actions.onOpenFile, actions.onSave, actions.onRetry, actions.onDelete),
            modifier = modifier,
            marker = marker,
        )
    }
}

/** The marker for an item, or null when it is synced. */
fun Item.syncMarker(): SyncMarker? = when (syncStatus) {
    SyncStatus.PENDING -> SyncMarker.PENDING
    SyncStatus.FAILED -> SyncMarker.FAILED
    SyncStatus.SYNCED -> null
}
