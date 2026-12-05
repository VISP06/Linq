package com.vishruth.linq.ui.pairing

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.Constants
import com.vishruth.linq.data.PairingInfo
import com.vishruth.linq.data.PairingRepository
import com.vishruth.linq.net.client.AddressParseResult
import com.vishruth.linq.net.client.ApiError
import com.vishruth.linq.net.client.ServerAddress
import com.vishruth.linq.net.client.ServerAddressParser
import com.vishruth.linq.net.client.apiErrorOrNull
import com.vishruth.linq.net.discovery.DiscoveryService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * State holder for the phone's pairing screen. [onPaired] is called with the laptop's name after a successful
 * pairing (the navigation gate then shows Today on its own). [discovery] lists the laptops on this network while the
 * screen is visible ([PairingUiEvent.ScreenVisible]); tapping one only fills in the address, the PIN is still needed.
 */
class PairingViewModel(
    private val repository: PairingRepository,
    private val clock: Clock,
    showEmulatorShortcut: Boolean,
    private val onPaired: (PairingInfo) -> Unit,
    private val discovery: DiscoveryService? = null,
    private val tickMillis: Long = TICK_MILLIS,
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        PairingUiState(showEmulatorShortcut = showEmulatorShortcut, discoveryAvailable = discovery != null),
    )
    val uiState: StateFlow<PairingUiState> = mutableState.asStateFlow()
    private var lockoutJob: Job? = null

    init {
        viewModelScope.launch {
            repository.lastInput()?.let { (host, port) ->
                if (mutableState.value.host.isEmpty()) update { it.copy(host = host, port = port.ifBlank { it.port }) }
            }
        }
        discovery?.let { service ->
            viewModelScope.launch { service.servers.collect { list -> mutableState.update { it.copy(discovered = list) } } }
        }
        viewModelScope.launch {
            repository.revokedNotice.collect { revoked ->
                if (revoked) mutableState.update { it.copy(showRevokedNotice = true) }
            }
        }
    }

    fun onEvent(event: PairingUiEvent) {
        when (event) {
            is PairingUiEvent.HostChanged -> update { it.copy(host = event.text, testResult = null, error = null) }
            is PairingUiEvent.PortChanged ->
                update { it.copy(port = event.text.filter(Char::isDigit).take(MAX_PORT_DIGITS), testResult = null, error = null) }
            is PairingUiEvent.PinChanged ->
                update { it.copy(pin = event.text.filter(Char::isDigit).take(PIN_LENGTH), error = null) }
            PairingUiEvent.UseEmulatorAddress -> update {
                it.copy(host = Constants.EMULATOR_HOST_HINT, port = Constants.DEFAULT_PORT.toString(), testResult = null, error = null)
            }
            PairingUiEvent.TestConnection -> testConnection()
            PairingUiEvent.Pair -> pair()
            is PairingUiEvent.ScreenVisible -> if (event.visible) discovery?.start() else discovery?.stop()
            is PairingUiEvent.UseDiscovered -> update {
                it.copy(host = event.server.host, port = event.server.port.toString(), testResult = null, error = null)
            }
            PairingUiEvent.DismissRevokedNotice -> {
                repository.consumeRevokedNotice()
                mutableState.update { it.copy(showRevokedNotice = false) }
            }
        }
    }

    private fun testConnection() {
        val state = mutableState.value
        val address = state.address() ?: return
        if (!state.canTest) return
        update { it.copy(isTesting = true, testResult = null, error = null) }
        viewModelScope.launch {
            repository.rememberInput(state.host.trim(), state.port)
            val result = repository.testConnection(address)
            update {
                it.copy(
                    isTesting = false,
                    testResult = when (result) {
                        is AppResult.Success -> TestResult.Found(result.value.deviceName)
                        is AppResult.Failure -> TestResult.Failed(result.apiErrorOrNull() ?: ApiError.Unknown)
                    },
                )
            }
        }
    }

    private fun pair() {
        val state = mutableState.value
        val address = state.address() ?: return
        if (!state.canPair) return
        update { it.copy(isPairing = true, error = null, testResult = null) }
        viewModelScope.launch {
            repository.rememberInput(state.host.trim(), state.port)
            when (val result = repository.pair(address, state.pin)) {
                is AppResult.Success -> {
                    update { it.copy(isPairing = false, pin = "") }
                    onPaired(result.value)
                }
                is AppResult.Failure -> {
                    val error = result.apiErrorOrNull() ?: ApiError.Unknown
                    update { it.copy(isPairing = false, error = error) }
                    if (error is ApiError.LockedOut) startLockout(error.retryAfterSeconds)
                }
            }
        }
    }

    private fun startLockout(seconds: Int) {
        val until = clock.nowMillis() + seconds * MILLIS_PER_SECOND
        lockoutJob?.cancel()
        lockoutJob = viewModelScope.launch {
            while (true) {
                val left = ((until - clock.nowMillis() + MILLIS_PER_SECOND - 1) / MILLIS_PER_SECOND).toInt().coerceAtLeast(0)
                update { it.copy(lockedSecondsLeft = left) }
                if (left == 0) {
                    update { if (it.error is ApiError.LockedOut) it.copy(error = null) else it }
                    break
                }
                delay(tickMillis)
            }
        }
    }

    /** Applies [change] and recomputes validation and button state. */
    override fun onCleared() {
        discovery?.stop()
    }

    private fun update(change: (PairingUiState) -> PairingUiState) {
        mutableState.update { validated(change(it)) }
    }

    private fun validated(state: PairingUiState): PairingUiState {
        val parsed = ServerAddressParser.parse(state.host, state.port)
        val addressError = (parsed as? AddressParseResult.Invalid)?.reason?.takeIf { state.host.isNotBlank() }
        val valid = parsed is AddressParseResult.Valid
        val busy = state.isTesting || state.isPairing
        return state.copy(
            addressError = addressError,
            canTest = valid && !busy,
            canPair = valid && !busy && state.pin.length == PIN_LENGTH && state.lockedSecondsLeft == 0,
        )
    }

    private fun PairingUiState.address(): ServerAddress? =
        (ServerAddressParser.parse(host, port) as? AddressParseResult.Valid)?.address

    companion object {
        const val PIN_LENGTH = 6
        const val TICK_MILLIS = 1_000L
        private const val MAX_PORT_DIGITS = 5
        private const val MILLIS_PER_SECOND = 1_000L
    }
}
