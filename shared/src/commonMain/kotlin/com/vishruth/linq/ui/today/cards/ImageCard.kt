package com.vishruth.linq.ui.today.cards

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import com.vishruth.linq.model.Item
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.format.formatFileSize
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.Spacing
import com.vishruth.linq.ui.today.ThumbnailLoader

@Composable
fun ImageCard(
    item: Item,
    nowMillis: Long,
    thumbnailLoader: ThumbnailLoader,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    marker: SyncMarker? = null,
    onRetry: () -> Unit = {},
) {
    val thumbnail by produceState<ImageBitmap?>(initialValue = null, item.localPath) {
        value = item.localPath?.let { thumbnailLoader.load(it) }
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            CardHeader(item.source, item.createdAt, nowMillis, onDelete, marker = marker, onRetry = onRetry)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = Spacing.md)
                    .clip(RoundedCornerShape(Spacing.md))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                val bitmap = thumbnail
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap,
                        contentDescription = Strings.IMAGE_PREVIEW,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().heightIn(max = Spacing.thumbnailMaxHeight),
                    )
                } else {
                    Box(Modifier.fillMaxWidth().height(Spacing.thumbnailPlaceholderHeight), Alignment.Center) {
                        Icon(
                            imageVector = LinqIcons.Image,
                            contentDescription = Strings.IMAGE_PREVIEW,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Text(
                text = listOfNotNull(item.fileName, item.sizeBytes?.let(::formatFileSize)).joinToString(" \u00B7 "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            ComingSoonActions(
                firstLabel = Strings.COPY_IMAGE,
                firstIcon = LinqIcons.ContentCopy,
                secondLabel = Strings.SAVE,
                secondIcon = LinqIcons.Download,
                caption = Strings.COMING_IN_M8,
            )
        }
    }
}
