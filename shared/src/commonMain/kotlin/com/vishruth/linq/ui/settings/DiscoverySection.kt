package com.vishruth.linq.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.platform.AdvertiserState
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.Spacing

/** Desktop only: the mDNS announcement switch and a status line. */
@Composable
fun DiscoverySection(state: DiscoverySettingsState, onEvent: (SettingsEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(Strings.DISCOVERY, style = MaterialTheme.typography.titleMedium)
        ToggleRow(Strings.DISCOVERABLE, Strings.DISCOVERABLE_HELP) {
            Switch(checked = state.enabled, onCheckedChange = { onEvent(SettingsEvent.DiscoverableChanged(it)) })
        }
        val status = state.status
        Text(
            text = when (status) {
                AdvertiserState.Off -> Strings.ADVERTISER_OFF
                is AdvertiserState.Advertising -> Strings.advertisingOn(status.addresses)
                is AdvertiserState.Failed -> Strings.advertiserFailed(status.message)
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (status is AdvertiserState.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Preview
@Composable
private fun DiscoverySectionPreview() {
    LinqTheme { DiscoverySection(DiscoverySettingsState(true, AdvertiserState.Advertising(listOf("192.168.1.20"))), onEvent = {}) }
}
