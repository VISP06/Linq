package com.vishruth.linq.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.Spacing

/** Desktop only: clipboard capture and auto-copy switches, plus a Resume row while paused from the tray. */
@Composable
fun ClipboardSection(state: ClipboardSettingsState, onEvent: (SettingsEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(Strings.CLIPBOARD, style = MaterialTheme.typography.titleMedium)
        if (state.paused && state.captureEnabled) {
            ToggleRow(Strings.CAPTURE_PAUSED, Strings.CAPTURE_PAUSED_HELP, isWarning = true) {
                TextButton(onClick = { onEvent(SettingsEvent.ResumeCapture) }) { Text(Strings.RESUME) }
            }
        }
        ToggleRow(Strings.CAPTURE_CLIPBOARD, Strings.CAPTURE_CLIPBOARD_HELP) {
            Switch(checked = state.captureEnabled, onCheckedChange = { onEvent(SettingsEvent.CaptureClipboardChanged(it)) })
        }
        ToggleRow(Strings.AUTO_COPY, Strings.AUTO_COPY_HELP) {
            Switch(checked = state.autoCopyEnabled, onCheckedChange = { onEvent(SettingsEvent.AutoCopyChanged(it)) })
        }
    }
}

/** A title and help text with a control (switch or button) on the right. */
@Composable
internal fun ToggleRow(title: String, help: String, isWarning: Boolean = false, control: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (isWarning) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text(help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        control()
    }
}

@Preview
@Composable
private fun ClipboardSectionPreview() {
    LinqTheme { ClipboardSection(ClipboardSettingsState(paused = true), onEvent = {}) }
}
