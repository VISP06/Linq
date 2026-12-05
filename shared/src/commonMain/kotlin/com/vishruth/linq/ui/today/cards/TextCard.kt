package com.vishruth.linq.ui.today.cards

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.Spacing

private const val COLLAPSED_LINES = 6

@Composable
fun TextCard(
    item: Item,
    nowMillis: Long,
    onCopy: () -> Unit,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    marker: SyncMarker? = null,
    onRetry: () -> Unit = {},
) {
    var expanded by remember(item.id) { mutableStateOf(false) }
    var overflows by remember(item.id) { mutableStateOf(false) }
    val isLink = item.type == ItemType.LINK

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            modifier = Modifier.padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.sm),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            CardHeader(item.source, item.createdAt, nowMillis, onDelete, marker = marker, onRetry = onRetry)
            Text(
                text = item.text.orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
                color = if (isLink) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_LINES,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
                modifier = Modifier.padding(end = Spacing.md),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (overflows || expanded) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) Strings.SHOW_LESS else Strings.SHOW_MORE)
                    }
                }
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.End) {
                    if (isLink) IconTextButton(Strings.OPEN, LinqIcons.OpenInNew, onOpen)
                    IconTextButton(Strings.COPY, LinqIcons.ContentCopy, onCopy)
                }
            }
        }
    }
}
