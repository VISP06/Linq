package com.vishruth.linq.ui.today.cards

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.format.formatRelativeTime
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.Spacing

/** Top row of every card: source badge, relative time and the delete button. */
@Composable
fun CardHeader(
    source: DeviceSource,
    createdAt: Long,
    nowMillis: Long,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SourceBadge(source)
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = formatRelativeTime(createdAt, nowMillis),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onDelete) {
            Icon(LinqIcons.Delete, contentDescription = Strings.DELETE)
        }
    }
}

@Composable
fun SourceBadge(source: DeviceSource, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val isPhone = source == DeviceSource.PHONE
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = if (isPhone) colors.secondaryContainer else colors.tertiaryContainer,
        contentColor = if (isPhone) colors.onSecondaryContainer else colors.onTertiaryContainer,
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
