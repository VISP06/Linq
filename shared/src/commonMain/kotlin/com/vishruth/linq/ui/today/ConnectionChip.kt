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
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.Spacing

@Composable
fun ConnectionChip(state: ConnectionState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (label, container, content) = when (state) {
        ConnectionState.CONNECTED -> Triple(Strings.CONNECTED, colors.primaryContainer, colors.onPrimaryContainer)
        ConnectionState.SEARCHING -> Triple(Strings.SEARCHING, colors.tertiaryContainer, colors.onTertiaryContainer)
        ConnectionState.QUEUED -> Triple(Strings.QUEUED, colors.tertiaryContainer, colors.onTertiaryContainer)
        ConnectionState.OFFLINE -> Triple(Strings.OFFLINE, colors.surfaceVariant, colors.onSurfaceVariant)
    }
    Surface(modifier = modifier, shape = CircleShape, color = container, contentColor = content) {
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
    LinqTheme { ConnectionChip(ConnectionState.OFFLINE) }
}
