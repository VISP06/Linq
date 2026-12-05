package com.vishruth.linq.ui.today

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.vishruth.linq.app.AppRole
import com.vishruth.linq.core.Clock
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.Spacing
import kotlinx.coroutines.delay

private const val CLOCK_TICK_MILLIS = 30_000L

@Composable
fun TodayScreen(
    state: TodayUiState,
    onEvent: (TodayEvent) -> Unit,
    thumbnailLoader: ThumbnailLoader,
    clock: Clock,
    sendOnEnter: Boolean,
    role: AppRole,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    notice: String?,
    onNoticeShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val nowMillis by produceState(clock.nowMillis(), clock) {
        while (true) {
            delay(CLOCK_TICK_MILLIS)
            value = clock.nowMillis()
        }
    }

    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        onNoticeShown()
    }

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

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TodayTopBar(
                connection = state.connection,
                role = role,
                debugToolsEnabled = state.debugToolsEnabled,
                onOpenHistory = onOpenHistory,
                onOpenSettings = onOpenSettings,
                onAddSamples = { onEvent(TodayEvent.AddSampleItems) },
                onClearAll = { onEvent(TodayEvent.ClearAll) },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Box(contentAlignment = Alignment.Center) {
                    QuickInputBar(
                        text = state.inputText,
                        onTextChange = { onEvent(TodayEvent.InputChanged(it)) },
                        onSend = { onEvent(TodayEvent.Send) },
                        sendOnEnter = sendOnEnter,
                        onAddFiles = if (state.canAddFiles) ({ onEvent(TodayEvent.AddFiles) }) else null,
                        modifier = Modifier.widthIn(max = Spacing.maxContentWidth),
                    )
                }
            }
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(modifier = Modifier.widthIn(max = Spacing.maxContentWidth).fillMaxSize()) {
                FilterRow(selected = state.filter, onSelected = { onEvent(TodayEvent.FilterSelected(it)) })
                FeedList(
                    items = state.items,
                    transfers = state.transfers,
                    fileFailures = state.fileFailures,
                    isLoaded = state.isLoaded,
                    showSyncStatus = state.showSyncStatus,
                    nowMillis = nowMillis,
                    thumbnailLoader = thumbnailLoader,
                    onEvent = onEvent,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }
}
