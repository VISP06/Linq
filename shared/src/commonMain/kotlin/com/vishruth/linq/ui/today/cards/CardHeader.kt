package com.vishruth.linq.ui.today.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.ui.format.formatRelativeTime
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.GlassIconButton
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.mono
import com.vishruth.linq.ui.theme.Spacing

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
            style = MaterialTheme.mono.label,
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

/** The "Phone" / "Laptop" badge: a glass pill with a faint accent tint (blue for the laptop, teal for the phone) and white text. */
@Composable
fun SourceBadge(source: DeviceSource, modifier: Modifier = Modifier) {
    val colors = LocalLinqColors.current
    val isPhone = source == DeviceSource.PHONE
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(if (isPhone) colors.phoneBadgeFill else colors.laptopBadgeFill)
            .border(1.dp, if (isPhone) colors.phoneBadgeBorder else colors.laptopBadgeBorder, CircleShape)
            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isPhone) LinqIcons.Phone else LinqIcons.Laptop,
            contentDescription = null,
            tint = colors.text,
            modifier = Modifier.size(Spacing.badgeIcon),
        )
        Spacer(Modifier.width(Spacing.xs))
        Text(
            text = if (isPhone) Strings.PHONE else Strings.LAPTOP,
            style = MaterialTheme.typography.labelLarge,
            color = colors.text,
        )
    }
}
