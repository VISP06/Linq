package com.vishruth.linq.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.vishruth.linq.model.Item
import com.vishruth.linq.net.client.TransferProgress
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.Spacing
import com.vishruth.linq.ui.today.cards.ItemCard
import com.vishruth.linq.ui.today.cards.ItemCardActions

@Composable
fun FeedList(
    items: List<Item>,
    transfers: Map<String, TransferProgress>,
    fileFailures: Map<String, String>,
    isLoaded: Boolean,
    showSyncStatus: Boolean,
    nowMillis: Long,
    thumbnailLoader: ThumbnailLoader,
    onEvent: (TodayEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        if (isLoaded) EmptyState(modifier)
        return
    }
    val listState = rememberLazyListState()
    LaunchedEffect(items.first().id) { listState.animateScrollToItem(0) }
    LazyColumn(
        modifier = modifier,
        state = listState,
        contentPadding = PaddingValues(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        items(items, key = { it.id }) { item ->
            ItemCard(
                item = item,
                nowMillis = nowMillis,
                thumbnailLoader = thumbnailLoader,
                showSyncStatus = showSyncStatus,
                transfer = transfers[item.id],
                failureReason = fileFailures[item.id],
                actions = itemCardActions(item, onEvent),
            )
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize().padding(Spacing.xl), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            Icon(
                imageVector = LinqIcons.Inbox,
                contentDescription = null,
                modifier = Modifier.size(Spacing.emptyStateIcon),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = Strings.EMPTY_FEED,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** The card callbacks for [item], all sent as [TodayEvent]s (shared by Today and History). */
internal fun itemCardActions(item: Item, onEvent: (TodayEvent) -> Unit) = ItemCardActions(
    onCopy = { onEvent(TodayEvent.CopyText(item)) },
    onOpen = { onEvent(TodayEvent.OpenLink(item)) },
    onDelete = { onEvent(TodayEvent.Delete(item)) },
    onRetry = { onEvent(TodayEvent.Retry(item)) },
    onCopyImage = { onEvent(TodayEvent.CopyImage(item)) },
    onSave = { onEvent(TodayEvent.Save(item)) },
    onOpenPreview = { onEvent(TodayEvent.OpenPreview(item)) },
    onOpenFile = { onEvent(TodayEvent.OpenFile(item)) },
)
