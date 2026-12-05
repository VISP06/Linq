package com.vishruth.linq.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vishruth.linq.core.Clock
import com.vishruth.linq.net.PairingController
import com.vishruth.linq.net.PairingEvent
import com.vishruth.linq.net.ServerState
import com.vishruth.linq.platform.ClipboardManager
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.format.formatPin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * State holder for the Settings screen. When [pairing] is null (Android) the pairing section is hidden.
 * While a PIN is shown, the countdown is recomputed from [clock] every [tickMillis].
 */
class SettingsViewModel(
    private val pairing: PairingController?,
    private val clipboard: ClipboardManager,
    private val clock: Clock,
    private val tickMillis: Long = TICK_MILLIS,
) : ViewModel() {
    private val mutableState = MutableStateFlow(SettingsUiState(pairingAvailable = pairing != null))
    val uiState: StateFlow<SettingsUiState> = mutableState.asStateFlow()
    private var nextKey = 0L

    init {
        if (pairing != null) observe(pairing)
    }

    fun onEvent(event: SettingsEvent) {
        val controller = pairing ?: return
        when (event) {
            SettingsEvent.StartPairing -> controller.startPairing()
            SettingsEvent.CancelPairing -> controller.cancelPairing()
            SettingsEvent.CopyPairingInfo -> copyPairingInfo()
            is SettingsEvent.RequestUnpair -> mutableState.update { it.copy(confirmUnpair = event.device) }
            SettingsEvent.ConfirmUnpair -> {
                mutableState.value.confirmUnpair?.let { controller.unpair(it.deviceId) }
                mutableState.update { it.copy(confirmUnpair = null) }
            }
            SettingsEvent.DismissUnpair -> mutableState.update { it.copy(confirmUnpair = null) }
            is SettingsEvent.MessageShown -> mutableState.update {
                if (it.message?.key == event.key) it.copy(message = null) else it
            }
        }
    }

    private fun observe(controller: PairingController) {
        viewModelScope.launch {
            controller.serverState.collect { server ->
                mutableState.update { it.copy(server = server, pairing = it.pairing.copy(port = server.portOrNull())) }
            }
        }
        viewModelScope.launch {
            controller.addresses.collect { addresses ->
                mutableState.update { it.copy(pairing = it.pairing.copy(addresses = addresses)) }
            }
        }
        viewModelScope.launch {
            controller.pairedDevices.collect { devices -> mutableState.update { it.copy(devices = devices) } }
        }
        viewModelScope.launch {
            controller.events.collect { event ->
                if (event is PairingEvent.Paired) post { SettingsMessage.Paired(it, event.deviceName) }
            }
        }
        viewModelScope.launch {
            controller.session.collectLatest { session ->
                if (session == null) {
                    mutableState.update { it.copy(pairing = it.pairing.copy(pin = null, secondsLeft = 0)) }
                    return@collectLatest
                }
                while (isActive) {
                    val left = secondsLeft(session.expiresAtMillis)
                    mutableState.update { it.copy(pairing = it.pairing.copy(pin = session.pin, secondsLeft = left)) }
                    if (left == 0) {
                        controller.cancelPairing()
                        post { SettingsMessage.PinExpired(it) }
                        break
                    }
                    delay(tickMillis)
                }
            }
        }
    }

    private fun copyPairingInfo() {
        val state = mutableState.value.pairing
        val pin = state.pin ?: return
        val address = state.addresses.firstOrNull()?.let { ip -> state.port?.let { "$ip:$it" } ?: ip }.orEmpty()
        if (clipboard.copyText(Strings.pinAndAddress(formatPin(pin), address))) post { SettingsMessage.Copied(it) }
    }

    private fun secondsLeft(expiresAt: Long): Int {
        val millis = expiresAt - clock.nowMillis()
        return if (millis <= 0) 0 else ((millis + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).toInt()
    }

    private fun post(build: (Long) -> SettingsMessage) {
        val key = nextKey++
        mutableState.update { it.copy(message = build(key)) }
    }

    private fun ServerState.portOrNull(): Int? = (this as? ServerState.Running)?.port

    companion object {
        const val TICK_MILLIS = 1_000L
        private const val MILLIS_PER_SECOND = 1_000L
    }
}
