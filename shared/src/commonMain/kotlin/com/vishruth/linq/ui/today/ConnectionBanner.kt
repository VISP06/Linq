package com.vishruth.linq.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.net.ConnectionError
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.text
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.Spacing

/** Phone: why the laptop cannot be reached, above the feed, with "Find my laptop again" when available. */
@Composable
internal fun ConnectionBanner(error: ConnectionError, onFindLaptop: (() -> Unit)?, modifier: Modifier = Modifier) {
    Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg, vertical = Spacing.xs)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            modifier = Modifier.padding(start = Spacing.md, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Icon(LinqIcons.Error, contentDescription = null)
            Text(error.text(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (onFindLaptop != null && error != ConnectionError.NOT_PAIRED) {
                TextButton(onClick = onFindLaptop) { Text(Strings.FIND_LAPTOP_AGAIN) }
            }
        }
    }
}

@Preview
@Composable
private fun ConnectionBannerPreview() {
    LinqTheme { ConnectionBanner(ConnectionError.HOST_UNREACHABLE, onFindLaptop = {}) }
}