package com.vishruth.linq.ui.today.cards

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.ui.format.formatRelativeTime
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.BackdropColors
import com.vishruth.linq.ui.theme.GlassIconButton
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing
import com.vishruth.linq.ui.theme.TabularNumbers

private const val BADGE_ALPHA = 0.5f

/** Whether a card shows "waiting to send" or "not sent". Null means no marker. */
enum class SyncMarker { PENDING, FAILED }

/** Top row of every card: source badge, relative time, sync marker and the delete button. */
@Composable
fun CardHeader(
    source: DeviceSource,
    createdAt: Long,
    nowMillis: Long,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    marker: SyncMarker? = null,
    onRetry: () -> Unit = {},
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SourceBadge(source)
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = formatRelativeTime(createdAt, nowMillis),
            style = MaterialTheme.typography.labelMedium.merge(TabularNumbers),
            color = LocalLinqColors.current.textSecondary,
            modifier = Modifier.weight(1f),
        )
        when (marker) {
            SyncMarker.PENDING -> Icon(
                imageVector = LinqIcons.Schedule,
                contentDescription = Strings.WAITING_TO_SEND,
                modifier = Modifier.size(Spacing.badgeIcon),
                tint = LocalLinqColors.current.textMuted,
            )
            SyncMarker.FAILED -> {
                Icon(
                    imageVector = LinqIcons.Error,
                    contentDescription = Strings.NOT_SENT,
                    modifier = Modifier.size(Spacing.badgeIcon),
                    tint = MaterialTheme.colorScheme.error,
                )
                TextButton(onClick = onRetry) { Text(Strings.RETRY, color = LocalLinqColors.current.error) }
            }
            null -> Unit
        }
        GlassIconButton(LinqIcons.Delete, Strings.DELETE, onDelete, tint = LocalLinqColors.current.textMuted)
    }
}

@Composable
fun SourceBadge(source: DeviceSource, modifier: Modifier = Modifier) {
    val colors = LocalLinqColors.current
    val isPhone = source == DeviceSource.PHONE
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = (if (isPhone) BackdropColors.blobTeal else BackdropColors.violet).copy(alpha = BADGE_ALPHA),
        contentColor = colors.text,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isPhone) LinqIcons.Phone else LinqIcons.Laptop,
                contentDescription = null,
                modifier = Modifier.size(Spacing.badgeIcon),
            )
            Spacer(Modifier.width(Spacing.xs))
            Text(
                text = if (isPhone) Strings.PHONE else Strings.LAPTOP,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
