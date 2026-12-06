package com.vishruth.linq.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.GlassBlur
import com.vishruth.linq.ui.theme.GlassDialog
import com.vishruth.linq.ui.theme.GlassShapes
import com.vishruth.linq.ui.theme.GlassSurface
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing

/** Snackbars (with Undo after a delete), the "save a risky file?" dialog and the image preview, shared by Today and History. */
@Composable
internal fun FeedOverlays(
    state: TodayUiState,
    onEvent: (TodayEvent) -> Unit,
    thumbnailLoader: ThumbnailLoader,
    snackbarHostState: SnackbarHostState,
) {
    val message = state.message
    LaunchedEffect(message?.key) {
        if (message == null) return@LaunchedEffect
        if (message.type == MessageType.DELETED && message.itemId != null) {
            val result = snackbarHostState.showSnackbar(
                message = message.type.text(),
                actionLabel = Strings.UNDO,
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) onEvent(TodayEvent.UndoDelete(message.itemId))
        } else {
            snackbarHostState.showSnackbar(message.text())
        }
        onEvent(TodayEvent.MessageShown(message.key))
    }

    if (state.riskySaveItem != null) {
        LinqAlertDialog(
            onDismiss = { onEvent(TodayEvent.DismissRiskySave) },
            title = Strings.RISKY_SAVE_TITLE,
            text = Strings.RISKY_SAVE_TEXT,
            confirmLabel = Strings.SAVE_ANYWAY,
            onConfirm = { onEvent(TodayEvent.ConfirmRiskySave) },
        )
    }

    state.previewItem?.localPath?.let { path ->
        ImagePreviewDialog(path, thumbnailLoader, onDismiss = { onEvent(TodayEvent.ClosePreview) })
    }
}

/** Snackbars on a blurred glass bar; the action (Undo) is in the light amber of the warning text. */
@Composable
fun LinqSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    val colors = LocalLinqColors.current
    SnackbarHost(hostState, modifier) { data ->
        GlassSurface(modifier = Modifier.padding(Spacing.md), shape = GlassShapes.bar, fill = colors.dialogFill, blur = GlassBlur.LARGE) {
            Snackbar(
                snackbarData = data,
                shape = GlassShapes.bar,
                containerColor = Color.Transparent,
                contentColor = colors.text,
                actionColor = colors.warning,
            )
        }
    }
}

/** A confirmation dialog on a blurred glass panel, with a Cancel button. */
@Composable
fun LinqAlertDialog(
    onDismiss: () -> Unit,
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
) {
    val colors = LocalLinqColors.current
    GlassDialog(onDismiss = onDismiss) {
        Text(title, style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(Spacing.md))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        Spacer(Modifier.height(Spacing.xl))
        Row(modifier = Modifier.align(Alignment.End), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            TextButton(onClick = onDismiss) { Text(Strings.CANCEL, color = colors.textSecondary) }
            TextButton(onClick = onConfirm) { Text(confirmLabel, color = colors.text) }
        }
    }
}
