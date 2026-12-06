package com.vishruth.linq.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.ui.theme.GlassTeal
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing

/**
 * A title and help text with a switch. The whole row is one toggle (Role.Switch), so a tap anywhere, Tab plus
 * Space/Enter on desktop, or a screen reader toggles it and reads the title with the state.
 */
@Composable
internal fun SwitchRow(
    title: String,
    help: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.minTouchTarget)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(help, style = MaterialTheme.typography.bodySmall, color = LocalLinqColors.current.textSecondary)
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled, colors = linqSwitchColors())
    }
}

/** Glass switch: a white thumb on a teal track when on, on a white 20% track with a white outline when off. */
@Composable
internal fun linqSwitchColors() = LocalLinqColors.current.let { colors ->
    SwitchDefaults.colors(
        checkedThumbColor = colors.text,
        checkedTrackColor = GlassTeal,
        checkedBorderColor = colors.text,
        uncheckedThumbColor = colors.text,
        uncheckedTrackColor = colors.buttonFillProminent,
        uncheckedBorderColor = colors.text,
    )
}

@Preview
@Composable
private fun SwitchRowPreview() {
    LinqTheme { SwitchRow("Capture my clipboard", "Text you copy appears on your phone.", checked = true, onCheckedChange = {}) }
}
