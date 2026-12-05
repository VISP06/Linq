package com.vishruth.linq.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.Spacing
import com.vishruth.linq.ui.today.FeedOverlays
import com.vishruth.linq.ui.today.FilterRow
import com.vishruth.linq.ui.today.ThumbnailLoader
import com.vishruth.linq.ui.today.TodayEvent
import com.vishruth.linq.ui.today.TodayUiState
import com.vishruth.linq.ui.today.cards.ItemCard
import com.vishruth.linq.ui.today.itemCardActions

/** Items older than today, grouped by day ("Yesterday", "Dec 4", ...), with the same cards and actions as Today. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    state: TodayUiState,
    onEvent: (TodayEvent) -> Unit,
    thumbnailLoader: ThumbnailLoader,
    nowMillis: Long,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    FeedOverlays(state, onEvent, thumbnailLoader, snackbarHostState)
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(Strings.HISTORY) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(LinqIcons.ArrowBack, contentDescription = Strings.BACK) } },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(modifier = Modifier.widthIn(max = Spacing.maxContentWidth).fillMaxSize()) {
                FilterRow(selected = state.filter, onSelected = { onEvent(TodayEvent.FilterSelected(it)) })
                if (state.isLoaded && state.groups.isEmpty()) {
                    Text(
                        text = Strings.HISTORY_EMPTY,
                        modifier = Modifier.fillMaxWidth().padding(Spacing.xl),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    state.groups.forEach { group ->
                        item(key = "day-${group.dayStartMillis}") {
                            Text(
                                text = group.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(top = Spacing.sm),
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
                            )
                        }
                    }
                }
            }
        }
    }
}
