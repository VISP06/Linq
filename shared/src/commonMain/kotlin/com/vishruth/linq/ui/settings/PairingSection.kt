package com.vishruth.linq.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.format.formatPin
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.GlassButton
import com.vishruth.linq.ui.theme.GlassButtonStyle
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.RecessedWell
import com.vishruth.linq.ui.theme.TabularNumbers
import com.vishruth.linq.ui.theme.Spacing
import com.vishruth.linq.ui.today.cards.IconTextButton

@Composable
fun PairingSection(
    state: PairingUiState,
    serverRunning: Boolean,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    onCopy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Text(Strings.PAIR_A_PHONE, style = MaterialTheme.typography.titleMedium)
        val pin = state.pin
        if (pin == null) {
            Text(
                text = Strings.PAIR_INTRO,
                style = MaterialTheme.typography.bodyMedium,
                color = LocalLinqColors.current.inkSecondary,
            )
            GlassButton(text = Strings.START_PAIRING, onClick = onStart, enabled = serverRunning, style = GlassButtonStyle.PROMINENT)
        } else {
            ActivePin(state, pin, onCancel, onCopy)
        }
    }
}

@Composable
private fun ActivePin(state: PairingUiState, pin: String, onCancel: () -> Unit, onCopy: () -> Unit) {
    RecessedWell(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(Spacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(Strings.PIN_LABEL, style = MaterialTheme.typography.labelLarge)
            Text(
                text = formatPin(pin),
                style = MaterialTheme.typography.displayMedium.merge(TabularNumbers),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
            )
            Text(Strings.pinExpiresIn(state.secondsLeft), style = MaterialTheme.typography.bodyMedium.merge(TabularNumbers), color = LocalLinqColors.current.inkSecondary)
            Text(Strings.CONNECTION_ADDRESS, style = MaterialTheme.typography.labelLarge)
            if (state.addresses.isEmpty()) {
                Text(Strings.NO_ADDRESSES, style = MaterialTheme.typography.bodyMedium)
            } else {
                state.addresses.forEach { address ->
                    Text(
                        text = state.port?.let { "$address:$it" } ?: address,
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }
            Text(
                text = Strings.EMULATOR_HINT + (state.port?.let { ":$it" } ?: ""),
                style = MaterialTheme.typography.bodySmall,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                IconTextButton(Strings.COPY_PIN_AND_ADDRESS, LinqIcons.ContentCopy, onCopy)
                GlassButton(text = Strings.CANCEL, onClick = onCancel)
            }
        }
    }
}

@Preview
@Composable
private fun PairingSectionPreview() {
    LinqTheme {
        PairingSection(
            state = PairingUiState(pin = "123456", secondsLeft = 95, addresses = listOf("192.168.1.20"), port = 48721),
            serverRunning = true,
            onStart = {},
            onCancel = {},
            onCopy = {},
        )
    }
}
