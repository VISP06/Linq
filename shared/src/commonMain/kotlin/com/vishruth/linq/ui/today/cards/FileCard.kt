package com.vishruth.linq.ui.today.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.isRiskyForOpen
import com.vishruth.linq.net.client.TransferDirection
import com.vishruth.linq.net.client.TransferProgress
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.format.formatFileSize
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.Spacing

/** The callbacks of a file card. */
class FileCardActions(
    val onOpen: () -> Unit,
    val onSave: () -> Unit,
    val onRetry: () -> Unit,
    val onDelete: () -> Unit,
)

/**
 * A FILE item: type icon, name (middle ellipsis), size, the transfer state like an image card, and Open and Save.
 * Open is not shown at all for types that can run code ([isRiskyForOpen]); Save asks first (in the ViewModel).
 */
@Composable
fun FileCard(
    item: Item,
    nowMillis: Long,
    transfer: TransferProgress?,
    failureReason: String?,
    actions: FileCardActions,
    modifier: Modifier = Modifier,
    marker: SyncMarker? = null,
) {
    val state = fileCardState(item, transfer)
    val name = item.fileName.orEmpty()
    val risky = remember(name) { isRiskyForOpen(name) }
    val icon = remember(name, item.mimeType) { iconFor(fileKindOf(name, item.mimeType)) }
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            CardHeader(item.source, item.createdAt, nowMillis, actions.onDelete, marker = marker, onRetry = actions.onRetry)
            Row(
                modifier = Modifier.padding(end = Spacing.md),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md),
            ) {
                Box(
                    modifier = Modifier
                        .size(Spacing.fileIconBox)
                        .clip(RoundedCornerShape(Spacing.md))
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (state == FileCardState.FAILED) LinqIcons.Error else icon,
                        contentDescription = Strings.FILE_ICON,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                    item.sizeBytes?.let {
                        Text(
                            text = formatFileSize(it),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (showsProgress(state, transfer)) TransferProgressBar(transfer)
            if (state == FileCardState.FAILED) {
                TransferFailure(failureReason, isImage = false, showRetry = item.fileStatus == FileStatus.FAILED, onRetry = actions.onRetry)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                val ready = item.fileStatus == FileStatus.READY
                if (!risky) IconTextButton(Strings.OPEN, LinqIcons.OpenInNew, actions.onOpen, enabled = ready)
                IconTextButton(Strings.SAVE, LinqIcons.Download, actions.onSave, enabled = ready)
            }
        }
    }
}

private fun iconFor(kind: FileKind): ImageVector = when (kind) {
    FileKind.PDF -> LinqIcons.Pdf
    FileKind.IMAGE -> LinqIcons.Image
    FileKind.ARCHIVE -> LinqIcons.Archive
    FileKind.DOCUMENT -> LinqIcons.Document
    FileKind.SHEET -> LinqIcons.Sheet
    FileKind.SLIDES -> LinqIcons.Slides
    FileKind.AUDIO -> LinqIcons.Audio
    FileKind.VIDEO -> LinqIcons.Video
    FileKind.CODE -> LinqIcons.Code
    FileKind.GENERIC -> LinqIcons.File
}

@Preview
@Composable
private fun FileCardPreview() {
    val item = Item(
        id = "preview",
        createdAt = 0,
        source = DeviceSource.PHONE,
        type = ItemType.FILE,
        fileName = "Quarterly report 2026 final version.pdf",
        mimeType = "application/pdf",
        sizeBytes = 1_468_006,
        fileStatus = FileStatus.MISSING,
    )
    val actions = FileCardActions(onOpen = {}, onSave = {}, onRetry = {}, onDelete = {})
    LinqTheme { FileCard(item, nowMillis = 60_000, transfer = TransferProgress(TransferDirection.DOWNLOAD, 600_000, 1_468_006), null, actions) }
}
