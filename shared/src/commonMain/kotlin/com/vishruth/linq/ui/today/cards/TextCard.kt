package com.vishruth.linq.ui.today.cards

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.GlassCard
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.LocalReduceMotion
import com.vishruth.linq.ui.theme.mono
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

    GlassCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(start = Spacing.lg, end = Spacing.sm, top = Spacing.sm, bottom = Spacing.md),
    ) {
        CardHeader(item.source, item.createdAt, nowMillis, onDelete, marker = marker, onRetry = onRetry)
        Text(
            text = item.text.orEmpty(),
            style = MaterialTheme.mono.body,
            color = LocalLinqColors.current.text,
            textDecoration = if (isLink) TextDecoration.Underline else null,
            maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_LINES,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (!expanded) overflows = it.hasVisualOverflow },
            modifier = Modifier.padding(end = Spacing.md).then(if (LocalReduceMotion.current) Modifier else Modifier.animateContentSize()),
        )
        // The buttons wrap to a second line on narrow screens or with large text instead of being clipped.
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(end = Spacing.xs),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                if (overflows || expanded) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) Strings.SHOW_LESS else Strings.SHOW_MORE, color = LocalLinqColors.current.textSecondary)
                    }
                }
            }
            if (isLink) IconTextButton(Strings.OPEN, LinqIcons.OpenInNew, onOpen)
            IconTextButton(Strings.COPY, LinqIcons.ContentCopy, onCopy)
        }
    }
}
