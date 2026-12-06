package com.vishruth.linq.ui.today

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.GlassShapes
import com.vishruth.linq.ui.theme.LocalLinqColors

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

/** Snackbars as a carbon-ink pill with paper text; the action (Undo) is in the highlighter yellow. */
@Composable
fun LinqSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    val colors = LocalLinqColors.current
    SnackbarHost(hostState, modifier) { data ->
        Snackbar(
            snackbarData = data,
            shape = GlassShapes.bar,
            containerColor = colors.selection,
            contentColor = colors.onSelection,
            actionColor = colors.highlight,
        )
    }
}

/** A confirmation dialog on the frosted modal surface, with a Cancel button. */
@Composable
fun LinqAlertDialog(
    onDismiss: () -> Unit,
    title: String,
    text: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
) {
    val colors = LocalLinqColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel, color = colors.ink) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(Strings.CANCEL, color = colors.inkSecondary) } },
        shape = GlassShapes.bar,
        containerColor = colors.glassModal,
        titleContentColor = colors.ink,
        textContentColor = colors.inkSecondary,
        tonalElevation = 0.dp,
    )
}