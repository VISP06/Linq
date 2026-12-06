package com.vishruth.linq.ui.today.cards

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.client.TransferDirection
import com.vishruth.linq.net.client.TransferProgress
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.glassEnter
import com.vishruth.linq.ui.theme.glassExit
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing

/**
 * What an image or file card shows: MISSING (bytes not here yet: downloading, or being added on the desktop),
 * PENDING (here, still being sent), FAILED (download or send failed for good) or READY.
 */
enum class FileCardState { MISSING, PENDING, FAILED, READY }

fun fileCardState(item: Item, transfer: TransferProgress?): FileCardState = when {
    item.fileStatus == FileStatus.FAILED || item.syncStatus == SyncStatus.FAILED -> FileCardState.FAILED
    item.fileStatus == FileStatus.MISSING -> FileCardState.MISSING
    transfer?.direction == TransferDirection.UPLOAD || item.syncStatus == SyncStatus.PENDING -> FileCardState.PENDING
    else -> FileCardState.READY
}

/** True when the card should show a progress bar: always while the bytes are missing, else while sending. */
internal fun showsProgress(state: FileCardState, transfer: TransferProgress?): Boolean =
    state == FileCardState.MISSING || (state == FileCardState.PENDING && transfer != null)

/** A determinate bar when the size is known, else an indeterminate one, with what is happening below it. */
@Composable
internal fun TransferProgressBar(transfer: TransferProgress?, modifier: Modifier = Modifier) {
    val colors = LocalLinqColors.current
    Column(modifier = modifier.padding(end = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        val fraction = transfer?.fraction
        if (fraction != null) {
            val smooth by animateFloatAsState(fraction, label = "transferProgress")
            LinearProgressIndicator(
                progress = { smooth },
                modifier = Modifier.fillMaxWidth(),
                color = colors.text,
                trackColor = colors.buttonFillActive,
                strokeCap = StrokeCap.Round,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        } else {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = colors.text, trackColor = colors.buttonFillActive, strokeCap = StrokeCap.Round, gapSize = 0.dp)
        }
        Text(
            text = when (transfer?.direction) {
                TransferDirection.UPLOAD -> Strings.UPLOADING
                TransferDirection.IMPORT -> Strings.ADDING
                TransferDirection.DOWNLOAD, null -> Strings.DOWNLOADING
            },
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
        )
    }
}

/** Why the transfer failed, with Retry when [showRetry]. */
@Composable
internal fun TransferFailure(reason: String?, isImage: Boolean, showRetry: Boolean, onRetry: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = Strings.transferFailure(reason, isImage),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = LocalLinqColors.current.error,
            modifier = Modifier.weight(1f),
        )
        if (showRetry) TextButton(onClick = onRetry) { Text(Strings.RETRY, color = LocalLinqColors.current.error) }
    }
}

/** [TransferProgressBar] that fades and expands in while [visible], and collapses away when the transfer ends. */
@Composable
internal fun AnimatedTransferProgress(visible: Boolean, transfer: TransferProgress?) {
    AnimatedVisibility(visible = visible, enter = glassEnter(fadeIn() + expandVertically()), exit = glassExit(fadeOut() + shrinkVertically())) {
        TransferProgressBar(transfer)
    }
}
