package com.vishruth.linq.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.vishruth.linq.ui.theme.GlassShapes
import com.vishruth.linq.ui.theme.GlassSurface
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing

private const val BANNER_FILL_ALPHA = 0.92f

/** Phone: why the laptop cannot be reached, on rose paper glass, with "Find my laptop again" when available. */
@Composable
internal fun ConnectionBanner(error: ConnectionError, onFindLaptop: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = LocalLinqColors.current
    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.lg)
            .semantics { liveRegion = LiveRegionMode.Polite },
        shape = GlassShapes.bar,
        fill = colors.errorFill.copy(alpha = BANNER_FILL_ALPHA),
    ) {
        // The message gets the full width and the button sits below it, so the banner reads well on narrow phones.
        Column(modifier = Modifier.padding(start = Spacing.md, end = Spacing.xs, top = Spacing.md, bottom = Spacing.xs)) {
            Row(
                modifier = Modifier.padding(end = Spacing.md),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Icon(LinqIcons.Error, contentDescription = null, tint = colors.error)
                Text(error.text(), style = MaterialTheme.typography.bodyMedium, color = colors.error, modifier = Modifier.weight(1f))
            }
            if (onFindLaptop != null && error != ConnectionError.NOT_PAIRED) {
                TextButton(onClick = onFindLaptop, modifier = Modifier.align(Alignment.End)) {
                    Text(Strings.FIND_LAPTOP_AGAIN, color = colors.error)
                }
            }
        }
    }
}

@Preview
@Composable
private fun ConnectionBannerPreview() {
    LinqTheme { ConnectionBanner(ConnectionError.HOST_UNREACHABLE, onFindLaptop = {}) }
}
