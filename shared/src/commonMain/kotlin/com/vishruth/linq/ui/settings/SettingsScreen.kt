package com.vishruth.linq.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.vishruth.linq.core.Clock
import com.vishruth.linq.net.ServerState
import com.vishruth.linq.ui.GlassTopBar
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.GlassCard
import com.vishruth.linq.ui.theme.glassSource
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing
import com.vishruth.linq.ui.today.CenteredColumn
import com.vishruth.linq.ui.today.LinqAlertDialog
import com.vishruth.linq.ui.today.LinqSnackbarHost
import kotlinx.coroutines.delay

private const val CLOCK_TICK_MILLIS = 30_000L

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    clock: Clock,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LocalLinqColors.current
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

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            containerColor = Color.Transparent,
            contentWindowInsets = WindowInsets(0),
            snackbarHost = { LinqSnackbarHost(snackbarHostState) },
            topBar = {
                CenteredColumn(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
                    GlassTopBar(title = Strings.SETTINGS, onBack = onBack, modifier = Modifier.padding(vertical = Spacing.sm))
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
                        .glassSource()
                        .verticalScroll(rememberScrollState())
                        .padding(start = Spacing.lg, end = Spacing.lg, top = bars.calculateTopPadding() + Spacing.xs, bottom = Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.lg),
                ) {
                    if (state.pairingAvailable) {
                        SettingsCard {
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
                                fontWeight = if (state.server is ServerState.Failed) FontWeight.SemiBold else null,
                                color = if (state.server is ServerState.Failed) colors.error else colors.textSecondary,
                            )
                        }
                        state.clipboard?.let { SettingsCard { ClipboardSection(it, onEvent) } }
                        state.discovery?.let { SettingsCard { DiscoverySection(it, onEvent) } }
                        SettingsCard {
                            PairedDevicesSection(
                                devices = state.devices,
                                nowMillis = nowMillis,
                                onUnpair = { onEvent(SettingsEvent.RequestUnpair(it)) },
                            )
                        }
                    }
                    state.phone?.let { SettingsCard { PhoneSection(it, onEvent) } }
                    state.autostart?.let { SettingsCard { AutostartSection(it, onEvent) } }
                    state.appearance?.let { SettingsCard { AppearanceSection(it, onEvent) } }
                    state.storage?.let { SettingsCard { StorageSection(it, onEvent) } }
                    state.about?.let { SettingsCard { AboutSection(it, onEvent) } }
                }
            }
        }
    }

    if (state.storage?.confirmClear == true) {
        LinqAlertDialog(
            onDismiss = { onEvent(SettingsEvent.DismissClearAll) },
            title = Strings.CLEAR_ALL_TITLE,
            text = Strings.CLEAR_ALL_TEXT,
            confirmLabel = Strings.CLEAR,
            onConfirm = { onEvent(SettingsEvent.ConfirmClearAll) },
        )
    }

    if (state.phone?.confirmUnpair == true) {
        LinqAlertDialog(
            onDismiss = { onEvent(SettingsEvent.DismissUnpairPhone) },
            title = Strings.UNPAIR_PHONE_CONFIRM_TITLE,
            text = Strings.UNPAIR_PHONE_CONFIRM_TEXT,
            confirmLabel = Strings.UNPAIR,
            onConfirm = { onEvent(SettingsEvent.ConfirmUnpairPhone) },
        )
    }

    state.confirmUnpair?.let { device ->
        LinqAlertDialog(
            onDismiss = { onEvent(SettingsEvent.DismissUnpair) },
            title = Strings.UNPAIR_CONFIRM_TITLE,
            text = Strings.unpairConfirmText(device.deviceName),
            confirmLabel = Strings.UNPAIR,
            onConfirm = { onEvent(SettingsEvent.ConfirmUnpair) },
        )
    }
}

/** One inset glass card of the grouped Settings list. */
@Composable
private fun SettingsCard(content: @Composable ColumnScope.() -> Unit) {
    GlassCard(modifier = Modifier.fillMaxWidth(), fill = LocalLinqColors.current.groupFill, verticalArrangement = Arrangement.spacedBy(Spacing.md), content = content)
}
private fun SettingsMessage.text(): String = when (this) {
    is SettingsMessage.Paired -> Strings.pairedWith(deviceName)
    is SettingsMessage.Copied -> Strings.COPIED
    is SettingsMessage.PinExpired -> Strings.PIN_EXPIRED_MESSAGE
    is SettingsMessage.NameSaved -> Strings.DEVICE_NAME_SAVED
    is SettingsMessage.Cleared -> Strings.CLEARED
    is SettingsMessage.AutostartFailed -> Strings.AUTOSTART_FAILED
    is SettingsMessage.OpenFailed -> Strings.OPEN_FAILED
}

private fun ServerState.label(): String = when (this) {
    ServerState.Stopped -> Strings.SERVER_STOPPED
    ServerState.Starting -> Strings.SERVER_STARTING
    is ServerState.Running -> Strings.serverRunning(port)
    is ServerState.Failed -> Strings.serverFailed(message)
}
