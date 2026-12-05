package com.vishruth.linq.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.vishruth.linq.core.Clock
import com.vishruth.linq.net.ServerState
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.Spacing
import kotlinx.coroutines.delay

private const val CLOCK_TICK_MILLIS = 30_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    clock: Clock,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val nowMillis by produceState(clock.nowMillis(), clock) {
        while (true) {
            delay(CLOCK_TICK_MILLIS)
            value = clock.nowMillis()
        }
    }
    LifecycleResumeEffect(Unit) {
        onEvent(SettingsEvent.Refresh)
        onPauseOrDispose { }
    }
    val message = state.message
    LaunchedEffect(message?.key) {
        if (message == null) return@LaunchedEffect
        snackbarHostState.showSnackbar(message.text())
        onEvent(SettingsEvent.MessageShown(message.key))
    }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(Strings.SETTINGS) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(LinqIcons.ArrowBack, contentDescription = Strings.BACK) }
                },
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = Spacing.maxContentWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.xl),
            ) {
                if (state.pairingAvailable) {
                    PairingSection(
                        state = state.pairing,
                        serverRunning = state.server is ServerState.Running,
                        onStart = { onEvent(SettingsEvent.StartPairing) },
                        onCancel = { onEvent(SettingsEvent.CancelPairing) },
                        onCopy = { onEvent(SettingsEvent.CopyPairingInfo) },
                    )
                    Text(
                        text = state.server.label(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.server is ServerState.Failed) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    HorizontalDivider()
                    state.clipboard?.let {
                        ClipboardSection(it, onEvent)
                        HorizontalDivider()
                    }
                    state.discovery?.let {
                        DiscoverySection(it, onEvent)
                        HorizontalDivider()
                    }
                    PairedDevicesSection(
                        devices = state.devices,
                        nowMillis = nowMillis,
                        onUnpair = { onEvent(SettingsEvent.RequestUnpair(it)) },
                    )
                }
                state.phone?.let { PhoneSection(it, onEvent) }
                state.autostart?.let {
                    HorizontalDivider()
                    AutostartSection(it, onEvent)
                }
                state.storage?.let {
                    HorizontalDivider()
                    StorageSection(it, onEvent)
                }
            }
        }
    }

    if (state.storage?.confirmClear == true) {
        AlertDialog(
            onDismissRequest = { onEvent(SettingsEvent.DismissClearAll) },
            title = { Text(Strings.CLEAR_ALL_TITLE) },
            text = { Text(Strings.CLEAR_ALL_TEXT) },
            confirmButton = { TextButton(onClick = { onEvent(SettingsEvent.ConfirmClearAll) }) { Text(Strings.CLEAR) } },
            dismissButton = { TextButton(onClick = { onEvent(SettingsEvent.DismissClearAll) }) { Text(Strings.CANCEL) } },
        )
    }

    if (state.phone?.confirmUnpair == true) {
        AlertDialog(
            onDismissRequest = { onEvent(SettingsEvent.DismissUnpairPhone) },
            title = { Text(Strings.UNPAIR_PHONE_CONFIRM_TITLE) },
            text = { Text(Strings.UNPAIR_PHONE_CONFIRM_TEXT) },
            confirmButton = {
                TextButton(onClick = { onEvent(SettingsEvent.ConfirmUnpairPhone) }) { Text(Strings.UNPAIR) }
            },
            dismissButton = { TextButton(onClick = { onEvent(SettingsEvent.DismissUnpairPhone) }) { Text(Strings.CANCEL) } },
        )
    }

    state.confirmUnpair?.let { device ->
        AlertDialog(
            onDismissRequest = { onEvent(SettingsEvent.DismissUnpair) },
            title = { Text(Strings.UNPAIR_CONFIRM_TITLE) },
            text = { Text(Strings.unpairConfirmText(device.deviceName)) },
            confirmButton = { TextButton(onClick = { onEvent(SettingsEvent.ConfirmUnpair) }) { Text(Strings.UNPAIR) } },
            dismissButton = { TextButton(onClick = { onEvent(SettingsEvent.DismissUnpair) }) { Text(Strings.CANCEL) } },
        )
    }
}

private fun SettingsMessage.text(): String = when (this) {
    is SettingsMessage.Paired -> Strings.pairedWith(deviceName)
    is SettingsMessage.Copied -> Strings.COPIED
    is SettingsMessage.PinExpired -> Strings.PIN_EXPIRED_MESSAGE
    is SettingsMessage.NameSaved -> Strings.DEVICE_NAME_SAVED
    is SettingsMessage.Cleared -> Strings.CLEARED
    is SettingsMessage.AutostartFailed -> Strings.AUTOSTART_FAILED
}

private fun ServerState.label(): String = when (this) {
    ServerState.Stopped -> Strings.SERVER_STOPPED
    ServerState.Starting -> Strings.SERVER_STARTING
    is ServerState.Running -> Strings.serverRunning(port)
    is ServerState.Failed -> Strings.serverFailed(message)
}
