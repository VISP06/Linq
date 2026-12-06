package com.vishruth.linq.ui.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import com.vishruth.linq.app.AppRole
import com.vishruth.linq.core.Clock
import com.vishruth.linq.ui.theme.glassEnter
import com.vishruth.linq.ui.theme.glassExit
import com.vishruth.linq.ui.theme.Spacing
import kotlinx.coroutines.delay

private const val CLOCK_TICK_MILLIS = 30_000L

/**
 * Today: the feed scrolls underneath a floating blurred glass top bar (with the filter pills, the connection banner and the
 * update pill) and a floating glass compose bar, over the shared glass backdrop.
 */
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

    FeedOverlays(state, onEvent, thumbnailLoader, snackbarHostState)

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                CenteredColumn(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                    TodayTopBar(
                        connection = state.connection,
                        role = role,
                        debugToolsEnabled = state.debugToolsEnabled,
                        onOpenHistory = onOpenHistory,
                        onOpenSettings = onOpenSettings,
                        onAddSamples = { onEvent(TodayEvent.AddSampleItems) },
                        onClearAll = { onEvent(TodayEvent.ClearAll) },
                        onShiftClock = if (state.canShiftClock) ({ onEvent(TodayEvent.ShiftClock) }) else null,
                        modifier = Modifier.padding(top = Spacing.sm),
                    )
                    val release = state.updateRelease
                    AnimatedVisibility(
                        visible = release != null,
                        modifier = Modifier.align(Alignment.End),
                        enter = glassEnter(fadeIn() + expandVertically()),
                        exit = glassExit(fadeOut() + shrinkVertically()),
                    ) {
                        UpdatePill(
                            version = release?.version?.toString() ?: release?.tag.orEmpty(),
                            onOpen = { onEvent(TodayEvent.OpenUpdate) },
                            onDismiss = { onEvent(TodayEvent.DismissUpdate) },
                            modifier = Modifier.padding(end = Spacing.md),
                        )
                    }
                    val error = state.visibleConnectionError
                    AnimatedVisibility(
                        visible = error != null,
                        enter = glassEnter(fadeIn() + expandVertically()),
                        exit = glassExit(fadeOut() + shrinkVertically()),
                    ) {
                        error?.let {
                            ConnectionBanner(
                                error = it,
                                onFindLaptop = if (state.canFindLaptop) ({ onEvent(TodayEvent.FindLaptop) }) else null,
                                modifier = Modifier.padding(top = Spacing.sm),
                            )
                        }
                    }
                    FilterRow(
                        selected = state.filter,
                        onSelected = { onEvent(TodayEvent.FilterSelected(it)) },
                        modifier = Modifier.padding(vertical = Spacing.sm),
                    )
                }
            },
            snackbarHost = { LinqSnackbarHost(snackbarHostState) },
            bottomBar = {
                CenteredColumn {
                    QuickInputBar(
                        text = state.inputText,
                        onTextChange = { onEvent(TodayEvent.InputChanged(it)) },
                        onSend = { onEvent(TodayEvent.Send) },
                        sendOnEnter = sendOnEnter,
                        onAddFiles = if (state.canAddFiles) ({ onEvent(TodayEvent.AddFiles) }) else null,
                    )
                }
            },
        ) { bars ->
            Box(
                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                contentAlignment = Alignment.TopCenter,
            ) {
                FeedList(
                    items = state.items,
                    transfers = state.transfers,
                    fileFailures = state.fileFailures,
                    isLoaded = state.isLoaded,
                    showSyncStatus = state.showSyncStatus,
                    nowMillis = nowMillis,
                    thumbnailLoader = thumbnailLoader,
                    onEvent = onEvent,
                    modifier = Modifier.widthIn(max = Spacing.maxContentWidth).fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = Spacing.lg,
                        end = Spacing.lg,
                        top = bars.calculateTopPadding() + Spacing.xs,
                        bottom = bars.calculateBottomPadding() + Spacing.sm,
                    ),
                )
            }
        }
    }
}

/** A full-width column whose content is limited to the readable width and centered (desktop windows). */
@Composable
internal fun CenteredColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier.widthIn(max = Spacing.maxContentWidth).fillMaxWidth(),
            verticalArrangement = Arrangement.Top,
            content = content,
        )
    }
}
