package com.vishruth.linq.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.vishruth.linq.ui.GlassTopBar
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.glassSource
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing
import com.vishruth.linq.ui.today.cards.ItemCard
import com.vishruth.linq.ui.today.CenteredColumn
import com.vishruth.linq.ui.today.feedFadeSpec
import com.vishruth.linq.ui.today.FeedOverlays
import com.vishruth.linq.ui.today.feedPlacementSpec
import com.vishruth.linq.ui.today.FilterRow
import com.vishruth.linq.ui.today.itemCardActions
import com.vishruth.linq.ui.today.LinqSnackbarHost
import com.vishruth.linq.ui.today.ThumbnailLoader
import com.vishruth.linq.ui.today.TodayEvent
import com.vishruth.linq.ui.today.TodayUiState

/** Items older than today, grouped by day ("Yesterday", "Dec 4", ...), with the same cards and actions as Today. */
@Composable
fun HistoryScreen(
    state: TodayUiState,
    onEvent: (TodayEvent) -> Unit,
    thumbnailLoader: ThumbnailLoader,
    nowMillis: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLinqColors.current
    val snackbarHostState = remember { SnackbarHostState() }
    FeedOverlays(state, onEvent, thumbnailLoader, snackbarHostState)
    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { LinqSnackbarHost(snackbarHostState) },
            topBar = {
                CenteredColumn(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                    GlassTopBar(title = Strings.HISTORY, onBack = onBack, modifier = Modifier.padding(top = Spacing.sm))
                    FilterRow(
                        selected = state.filter,
                        onSelected = { onEvent(TodayEvent.FilterSelected(it)) },
                        modifier = Modifier.padding(vertical = Spacing.sm),
                    )
                }
            },
        ) { bars ->
            Box(
                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
                contentAlignment = Alignment.TopCenter,
            ) {
                if (state.isLoaded && state.groups.isEmpty()) {
                    Text(
                        text = Strings.HISTORY_EMPTY,
                        modifier = Modifier.widthIn(max = Spacing.maxContentWidth).fillMaxWidth().padding(top = bars.calculateTopPadding()).padding(Spacing.xl),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
                LazyColumn(
                    modifier = Modifier.widthIn(max = Spacing.maxContentWidth).fillMaxSize().glassSource(),
                    contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.lg, top = bars.calculateTopPadding() + Spacing.xs, bottom = Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    state.groups.forEach { group ->
                        item(key = "day-${group.dayStartMillis}") {
                            Text(
                                text = group.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = colors.textSecondary,
                                modifier = Modifier
                                    .padding(start = Spacing.sm, top = Spacing.sm)
                                    .animateItem(fadeInSpec = feedFadeSpec(), placementSpec = feedPlacementSpec(), fadeOutSpec = feedFadeSpec()),
                            )
                        }
                        items(group.items, key = { it.id }) { item ->
                            ItemCard(
                                item = item,
                                nowMillis = nowMillis,
                                thumbnailLoader = thumbnailLoader,
                                showSyncStatus = state.showSyncStatus,
                                transfer = state.transfers[item.id],
                                failureReason = state.fileFailures[item.id],
                                actions = itemCardActions(item, onEvent),
                                modifier = Modifier.animateItem(fadeInSpec = feedFadeSpec(), placementSpec = feedPlacementSpec(), fadeOutSpec = feedFadeSpec()),
                            )
                        }
                    }
                }
            }
        }
    }
}
