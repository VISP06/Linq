package com.vishruth.linq.ui.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.app.AppRole
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.GlassPill
import com.vishruth.linq.ui.theme.LinqColors
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing

/**
 * The connection state as a frosted pill with a calm semantic tint: sage when connected, ochre while connecting or
 * queued, crimson when offline. The color eases between states; screen readers hear the change (live region).
 */
@Composable
fun ConnectionChip(state: ConnectionState, role: AppRole, modifier: Modifier = Modifier) {
    val colors = LocalLinqColors.current
    val label = Strings.connectionLabel(state, role)
    val (ink, fill) = tint(state, colors)
    val animatedInk by animateColorAsState(ink, label = "chipInk")
    val animatedFill by animateColorAsState(fill, label = "chipFill")
    GlassPill(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = Strings.connectionStatus(label)
            liveRegion = LiveRegionMode.Polite
        },
        container = animatedFill,
        content = animatedInk,
    ) {
        Box(Modifier.size(Spacing.chipDot).background(animatedInk, CircleShape))
        Text(text = label, style = MaterialTheme.typography.labelLarge, color = animatedInk)
    }
}

private fun tint(state: ConnectionState, colors: LinqColors): Pair<Color, Color> = when (state) {
    ConnectionState.CONNECTED -> colors.success to colors.successFill
    ConnectionState.SEARCHING, ConnectionState.QUEUED -> colors.warning to colors.warningFill
    ConnectionState.OFFLINE -> colors.error to colors.errorFill
}

@Preview
@Composable
private fun ConnectionChipPreview() {
    LinqTheme { ConnectionChip(ConnectionState.QUEUED, AppRole.PHONE) }
}
