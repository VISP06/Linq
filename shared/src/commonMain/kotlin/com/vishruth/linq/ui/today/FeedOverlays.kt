package com.vishruth.linq.ui.today

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.vishruth.linq.ui.Strings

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
        AlertDialog(
            onDismissRequest = { onEvent(TodayEvent.DismissRiskySave) },
            title = { Text(Strings.RISKY_SAVE_TITLE) },
            text = { Text(Strings.RISKY_SAVE_TEXT) },
            confirmButton = { TextButton(onClick = { onEvent(TodayEvent.ConfirmRiskySave) }) { Text(Strings.SAVE_ANYWAY) } },
            dismissButton = { TextButton(onClick = { onEvent(TodayEvent.DismissRiskySave) }) { Text(Strings.CANCEL) } },
        )
    }

    state.previewItem?.localPath?.let { path ->
        ImagePreviewDialog(path, thumbnailLoader, onDismiss = { onEvent(TodayEvent.ClosePreview) })
    }
}
