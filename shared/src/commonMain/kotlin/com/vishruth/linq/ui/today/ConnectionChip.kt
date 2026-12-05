package com.vishruth.linq.ui.today

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.app.AppRole
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.Spacing

@Composable
fun ConnectionChip(state: ConnectionState, role: AppRole, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val label = Strings.connectionLabel(state, role)
    val (container, content) = when (state) {
        ConnectionState.CONNECTED -> colors.primaryContainer to colors.onPrimaryContainer
        ConnectionState.SEARCHING, ConnectionState.QUEUED -> colors.tertiaryContainer to colors.onTertiaryContainer
        ConnectionState.OFFLINE -> colors.surfaceVariant to colors.onSurfaceVariant
    }
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = Strings.connectionStatus(label)
            liveRegion = LiveRegionMode.Polite
        },
        shape = CircleShape,
        color = container,
        contentColor = content,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.md, vertical = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(Spacing.chipDot).background(content, CircleShape))
            Spacer(Modifier.width(Spacing.sm))
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Preview
@Composable
private fun ConnectionChipPreview() {
    LinqTheme { ConnectionChip(ConnectionState.QUEUED, AppRole.PHONE) }
}
