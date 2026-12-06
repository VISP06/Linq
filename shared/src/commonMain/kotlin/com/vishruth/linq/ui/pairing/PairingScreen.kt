package com.vishruth.linq.ui.pairing

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.net.client.AddressError
import com.vishruth.linq.net.client.ApiError
import com.vishruth.linq.net.discovery.DiscoveredServer
import com.vishruth.linq.ui.GlassTopBar
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.AmbientBackdrop
import com.vishruth.linq.ui.theme.GlassCard
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.TabularNumbers
import com.vishruth.linq.ui.today.CenteredColumn
import com.vishruth.linq.ui.theme.Spacing

@Composable
fun PairingScreen(state: PairingUiState, onEvent: (PairingUiEvent) -> Unit, modifier: Modifier = Modifier) {
    AmbientBackdrop(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                CenteredColumn(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                    GlassTopBar(title = Strings.APP_NAME, modifier = Modifier.padding(vertical = Spacing.sm))
                }
            },
        ) { bars ->
            Box(
                modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)),
                contentAlignment = Alignment.TopCenter,
            ) {
                Column(
                    modifier = Modifier
                        .widthIn(max = Spacing.maxContentWidth)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(start = Spacing.lg, end = Spacing.lg, top = bars.calculateTopPadding() + Spacing.xs, bottom = Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    if (state.showRevokedNotice) RevokedNotice { onEvent(PairingUiEvent.DismissRevokedNotice) }
                    GlassCard(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                        Text(Strings.PAIRING_TITLE, style = MaterialTheme.typography.headlineSmall)
                        Text(
                            text = Strings.PAIRING_EXPLANATION,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LocalLinqColors.current.inkSecondary,
                        )
                        AddressFields(state, onEvent)
                        if (state.discoveryAvailable) DiscoveredLaptops(state.discovered, onEvent)
                        PinField(state, onEvent)
                        Feedback(state)
                        Actions(state, onEvent)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddressFields(state: PairingUiState, onEvent: (PairingUiEvent) -> Unit) {
    val hostError = state.addressError?.takeIf { it != AddressError.INVALID_PORT }
    val portError = state.addressError?.takeIf { it == AddressError.INVALID_PORT }
    OutlinedTextField(
        value = state.host,
        onValueChange = { onEvent(PairingUiEvent.HostChanged(it)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(Strings.LAPTOP_ADDRESS) },
        placeholder = { Text(Strings.LAPTOP_ADDRESS_HINT) },
        singleLine = true,
        isError = hostError != null,
        supportingText = hostError?.let { { Text(it.text()) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next),
    )
    if (state.showEmulatorShortcut) {
        AssistChip(
            onClick = { onEvent(PairingUiEvent.UseEmulatorAddress) },
            label = { Text(Strings.USE_EMULATOR_ADDRESS) },
            leadingIcon = { Icon(LinqIcons.Laptop, contentDescription = null, modifier = Modifier.size(Spacing.badgeIcon)) },
        )
    }
    OutlinedTextField(
        value = state.port,
        onValueChange = { onEvent(PairingUiEvent.PortChanged(it)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(Strings.PORT) },
        singleLine = true,
        isError = portError != null,
        supportingText = portError?.let { { Text(it.text()) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
    )
}

/** Laptops seen on this network; a tap fills in the address and port (the PIN is still required). */
@Composable
private fun DiscoveredLaptops(servers: List<DiscoveredServer>, onEvent: (PairingUiEvent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(Strings.LAPTOPS_ON_NETWORK, style = MaterialTheme.typography.titleSmall)
        if (servers.isEmpty()) {
            Text(
                text = Strings.NO_LAPTOPS_FOUND,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        servers.forEach { server ->
            ListItem(
                headlineContent = { Text(server.name) },
                supportingContent = { Text(Strings.hostAndPort(server.host, server.port)) },
                leadingContent = { Icon(LinqIcons.Laptop, contentDescription = null) },
                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                modifier = Modifier.fillMaxWidth().clickable(onClickLabel = Strings.USE_THIS_LAPTOP, role = Role.Button) { onEvent(PairingUiEvent.UseDiscovered(server)) },
            )
        }
    }
}

@Composable
private fun PinField(state: PairingUiState, onEvent: (PairingUiEvent) -> Unit) {
    OutlinedTextField(
        value = state.pin,
        onValueChange = { onEvent(PairingUiEvent.PinChanged(it)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(Strings.PIN_FIELD) },
        singleLine = true,
        textStyle = MaterialTheme.typography.headlineSmall.merge(TabularNumbers),
        visualTransformation = PinVisualTransformation,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onEvent(PairingUiEvent.Pair) }),
    )
}

@Composable
private fun Feedback(state: PairingUiState) {
    val error = state.error
    when {
        error != null -> Text(
            text = error.text(state.lockedSecondsLeft),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
        state.testResult is TestResult.Found -> Text(
            text = Strings.foundLinq(state.testResult.deviceName),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        state.testResult is TestResult.Failed -> Text(
            text = state.testResult.error.text(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun Actions(state: PairingUiState, onEvent: (PairingUiEvent) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { onEvent(PairingUiEvent.TestConnection) }, enabled = state.canTest) {
            if (state.isTesting) Progress()
            Text(Strings.TEST_CONNECTION)
        }
        Button(onClick = { onEvent(PairingUiEvent.Pair) }, enabled = state.canPair) {
            if (state.isPairing) Progress()
            Text(Strings.PAIR)
        }
    }
}

@Composable
private fun Progress() {
    CircularProgressIndicator(modifier = Modifier.size(ButtonDefaults.IconSize), strokeWidth = Spacing.progressStroke)
    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
}

@Composable
private fun RevokedNotice(onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.xs, bottom = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(Strings.REVOKED_NOTICE, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text(Strings.OK) }
        }
    }
}

@Preview
@Composable
private fun PairingScreenPreview() {
    LinqTheme {
        PairingScreen(
            state = PairingUiState(
                host = "10.0.2.2",
                pin = "123",
                showEmulatorShortcut = true,
                canTest = true,
                error = ApiError.WrongPin,
            ),
            onEvent = {},
        )
    }
}
