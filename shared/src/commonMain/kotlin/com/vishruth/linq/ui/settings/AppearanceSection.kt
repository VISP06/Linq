package com.vishruth.linq.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.GlassDivider
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.Spacing

/** Both platforms: "Reduce transparency" (solid panels, no blur) and "Reduce motion" (no animations). */
@Composable
fun AppearanceSection(state: AppearanceSettingsState, onEvent: (SettingsEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(Strings.APPEARANCE, style = MaterialTheme.typography.titleMedium)
        SwitchRow(
            title = Strings.REDUCE_TRANSPARENCY,
            help = Strings.REDUCE_TRANSPARENCY_HELP,
            checked = state.reduceTransparency,
            onCheckedChange = { onEvent(SettingsEvent.ReduceTransparencyChanged(it)) },
        )
        GlassDivider()
        SwitchRow(
            title = Strings.REDUCE_MOTION,
            help = Strings.REDUCE_MOTION_HELP,
            checked = state.reduceMotion,
            onCheckedChange = { onEvent(SettingsEvent.ReduceMotionChanged(it)) },
        )
    }
}

@Preview
@Composable
private fun AppearanceSectionPreview() {
    LinqTheme { AppearanceSection(AppearanceSettingsState(reduceMotion = true), onEvent = {}) }
}
