package com.vishruth.linq.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.LinqTheme

/** Desktop only: "Start with Windows", disabled with the reason when the app is not installed. */
@Composable
fun AutostartSection(state: AutostartSettingsState, onEvent: (SettingsEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        ToggleRow(Strings.START_WITH_WINDOWS_TITLE, state.unavailableReason ?: Strings.START_WITH_WINDOWS_HELP) {
            Switch(
                checked = state.enabled,
                onCheckedChange = { onEvent(SettingsEvent.StartWithWindowsChanged(it)) },
                enabled = state.unavailableReason == null && !state.busy,
            )
        }
    }
}

@Preview
@Composable
private fun AutostartSectionPreview() {
    LinqTheme { AutostartSection(AutostartSettingsState(unavailableReason = Strings.AUTOSTART_NOT_INSTALLED), onEvent = {}) }
}
