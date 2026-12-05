package com.vishruth.linq.ui.today.cards

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.client.TransferDirection
import com.vishruth.linq.net.client.TransferProgress
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.format.formatFileSize
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.Spacing
import com.vishruth.linq.ui.today.LoadedThumbnail
import com.vishruth.linq.ui.today.ThumbnailLoader

/**
 * What an image card shows: MISSING (bytes not here yet, downloading), PENDING (here, still being sent), FAILED
 * (download or send failed for good) or READY.
 */
enum class ImageCardState { MISSING, PENDING, FAILED, READY }

fun imageCardState(item: Item, transfer: TransferProgress?): ImageCardState = when {
    item.fileStatus == FileStatus.FAILED || item.syncStatus == SyncStatus.FAILED -> ImageCardState.FAILED
    item.fileStatus == FileStatus.MISSING -> ImageCardState.MISSING
    transfer?.direction == TransferDirection.UPLOAD || item.syncStatus == SyncStatus.PENDING -> ImageCardState.PENDING
    else -> ImageCardState.READY
}

@Composable
fun ImageCard(
    item: Item,
    nowMillis: Long,
    thumbnailLoader: ThumbnailLoader,
    transfer: TransferProgress?,
    failureReason: String?,
    actions: ImageCardActions,
    modifier: Modifier = Modifier,
    marker: SyncMarker? = null,
) {
    val state = imageCardState(item, transfer)
    val path = item.localPath?.takeIf { item.fileStatus == FileStatus.READY }
    val thumbnail by produceState<LoadedThumbnail?>(initialValue = null, path) {
        value = path?.let { thumbnailLoader.load(it) }
    }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            CardHeader(item.source, item.createdAt, nowMillis, actions.onDelete, marker = marker, onRetry = actions.onRetry)
            Preview(thumbnail, state, onOpen = actions.onOpenPreview)
            if (state == ImageCardState.MISSING || (state == ImageCardState.PENDING && transfer != null)) Progress(transfer, state)
            Text(
                text = listOfNotNull(
                    item.fileName,
                    Strings.imageMeta(thumbnail?.width, thumbnail?.height, item.sizeBytes?.let(::formatFileSize)).ifEmpty { null },
                ).joinToString(" \u00B7 "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            if (state == ImageCardState.FAILED) Failure(failureReason, showRetry = item.fileStatus == FileStatus.FAILED, actions.onRetry)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val ready = item.fileStatus == FileStatus.READY
                IconTextButton(Strings.COPY_IMAGE, LinqIcons.ContentCopy, actions.onCopyImage, enabled = ready)
                IconTextButton(Strings.SAVE, LinqIcons.Download, actions.onSave, enabled = ready)
            }
        }
    }
}

/** The callbacks of an image card, grouped to keep the parameter list readable. */
class ImageCardActions(
    val onCopyImage: () -> Unit,
    val onSave: () -> Unit,
    val onOpenPreview: () -> Unit,
    val onRetry: () -> Unit,
    val onDelete: () -> Unit,
)

@Composable
private fun Preview(thumbnail: LoadedThumbnail?, state: ImageCardState, onOpen: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(end = Spacing.md)
            .clip(RoundedCornerShape(Spacing.md))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail.bitmap,
                contentDescription = Strings.IMAGE_PREVIEW,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().heightIn(max = Spacing.thumbnailMaxHeight).clickable(onClick = onOpen),
            )
        } else {
            Box(Modifier.fillMaxWidth().height(Spacing.thumbnailPlaceholderHeight), Alignment.Center) {
                Icon(
                    imageVector = if (state == ImageCardState.FAILED) LinqIcons.Error else LinqIcons.Image,
                    contentDescription = Strings.IMAGE_PREVIEW,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Progress(transfer: TransferProgress?, state: ImageCardState) {
    Column(modifier = Modifier.padding(end = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        val fraction = transfer?.fraction
        if (fraction != null) {
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        Text(
            text = if (state == ImageCardState.PENDING) Strings.UPLOADING else Strings.DOWNLOADING,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Failure(reason: String?, showRetry: Boolean, onRetry: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = Strings.transferFailure(reason),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.weight(1f),
        )
        if (showRetry) TextButton(onClick = onRetry) { Text(Strings.RETRY) }
    }
}
