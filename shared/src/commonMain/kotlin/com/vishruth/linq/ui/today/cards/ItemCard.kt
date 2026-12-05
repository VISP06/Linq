package com.vishruth.linq.ui.today.cards

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.ui.today.ThumbnailLoader

@Composable
fun ItemCard(
    item: Item,
    nowMillis: Long,
    thumbnailLoader: ThumbnailLoader,
    onCopy: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (item.type) {
        ItemType.TEXT, ItemType.LINK -> TextCard(item, nowMillis, onCopy, onOpen, onDelete, modifier)
        ItemType.IMAGE -> ImageCard(item, nowMillis, thumbnailLoader, onDelete, modifier)
        ItemType.FILE -> FileCard(item, nowMillis, onDelete, modifier)
    }
}
