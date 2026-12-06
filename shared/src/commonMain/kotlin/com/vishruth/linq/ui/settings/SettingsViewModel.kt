package com.vishruth.linq.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vishruth.linq.core.Clock
import com.vishruth.linq.data.PairingRepository
import com.vishruth.linq.data.PairingState
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.net.PairingController
import com.vishruth.linq.net.PairingEvent
import com.vishruth.linq.net.PhoneReconnect
import com.vishruth.linq.net.ServerState
import com.vishruth.linq.platform.Autostart
import com.vishruth.linq.platform.CaptureState
import com.vishruth.linq.platform.ClipboardCaptureControl
import com.vishruth.linq.platform.ClipboardManager
import com.vishruth.linq.platform.DiscoveryAdvertiser
import com.vishruth.linq.platform.PhoneSystemSettings
import com.vishruth.linq.ui.format.formatPin
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.update.UpdateController
import com.vishruth.linq.update.UpdatePlatform
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** What the phone's Settings section needs. */
class PhoneSettingsDependencies(
    val pairing: PairingRepository,
    val connection: StateFlow<ConnectionState>,
    val deviceName: Flow<String>,
    val saveDeviceName: suspend (String) -> Unit,
    val startOnBoot: Flow<Boolean>,
    val saveStartOnBoot: suspend (Boolean) -> Unit,
    val system: PhoneSystemSettings,
    val reconnect: PhoneReconnect? = null,
)

/** What the desktop's Clipboard section needs. */
class ClipboardSettingsDependencies(
    val captureEnabled: Flow<Boolean>,
    val saveCaptureEnabled: suspend (Boolean) -> Unit,
    val autoCopyEnabled: Flow<Boolean>,
    val saveAutoCopyEnabled: suspend (Boolean) -> Unit,
    val control: ClipboardCaptureControl,
)

/** Both platforms: the Appearance switches and where they are saved. */
class AppearanceDependencies(
    val reduceTransparency: Flow<Boolean>,
    val saveReduceTransparency: suspend (Boolean) -> Unit,
    val reduceMotion: Flow<Boolean>,
    val saveReduceMotion: suspend (Boolean) -> Unit,
)

/** Both platforms: how much the app stores and how to remove it all from this device (not propagated). */
class StorageDependencies(
    val usedBytes: suspend () -> Long,
    val clearAll: suspend () -> Unit,
)

/** What the desktop's discovery switch and status line need. */
class DiscoverySettingsDependencies(
    val enabled: Flow<Boolean>,
    val saveEnabled: suspend (Boolean) -> Unit,
    val advertiser: DiscoveryAdvertiser,
)

/**
 * State holder for the Settings screen. [pairing] is the laptop's "pair a phone" controller (null on the phone);
 * [phone] is the phone's own section (null on the laptop).
 * While a PIN is shown, the countdown is recomputed from [clock] every [tickMillis].
 */
class SettingsViewModel(
    private val pairing: PairingController?,
    private val clipboard: ClipboardManager,
    private val clock: Clock,
    private val phone: PhoneSettingsDependencies? = null,
    private val clipboardDeps: ClipboardSettingsDependencies? = null,
    private val discoveryDeps: DiscoverySettingsDependencies? = null,
    private val storage: StorageDependencies? = null,
    private val autostart: Autostart? = null,
    private val updates: UpdateController? = null,
    private val appearance: AppearanceDependencies? = null,
    private val tickMillis: Long = TICK_MILLIS,
) : ViewModel() {
    private val mutableState = MutableStateFlow(
        SettingsUiState(
            pairingAvailable = pairing != null,
            phone = phone?.let { PhoneSettingsState() },
            clipboard = clipboardDeps?.let { ClipboardSettingsState() },
            discovery = discoveryDeps?.let { DiscoverySettingsState() },
            storage = storage?.let { StorageSettingsState() },
            autostart = autostart?.let { AutostartSettingsState(unavailableReason = it.unavailableReason) },
            appearance = appearance?.let { AppearanceSettingsState() },
            about = updates?.let { AboutSettingsState(version = it.currentVersion, showDebugApkNote = it.platform == UpdatePlatform.ANDROID) },
        ),
    )
    val uiState: StateFlow<SettingsUiState> = mutableState.asStateFlow()
    private var nextKey = 0L

    init {
        if (pairing != null) observe(pairing)
        if (phone != null) observePhone(phone)
        if (clipboardDeps != null) observeClipboard(clipboardDeps)
        if (discoveryDeps != null) observeDiscovery(discoveryDeps)
        appearance?.let(::observeAppearance)
        refreshStorage()
        refreshAutostart()
        updates?.let(::observeUpdates)
    }

    fun onEvent(event: SettingsEvent) {
        if (event is SettingsEvent.MessageShown) {
            mutableState.update { if (it.message?.key == event.key) it.copy(message = null) else it }
            return
        }
        phone?.let { if (onPhoneEvent(it, event)) return }
        clipboardDeps?.let { if (onClipboardEvent(it, event)) return }
        if (onStorageEvent(event)) return
        if (onUpdateEvent(event)) return
        if (onAppearanceEvent(event)) return
        if (event is SettingsEvent.StartWithWindowsChanged) {
            setAutostart(event.enabled)
            return
        }
        if (event is SettingsEvent.DiscoverableChanged) {
            discoveryDeps?.let { deps -> viewModelScope.launch { deps.saveEnabled(event.enabled) } }
            return
        }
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
            else -> Unit
        }
    }

    /** The Appearance switches. Returns true if [event] was one of them. */
    private fun onAppearanceEvent(event: SettingsEvent): Boolean {
        val deps = appearance ?: return false
        when (event) {
            is SettingsEvent.ReduceTransparencyChanged -> viewModelScope.launch { deps.saveReduceTransparency(event.enabled) }
            is SettingsEvent.ReduceMotionChanged -> viewModelScope.launch { deps.saveReduceMotion(event.enabled) }
            else -> return false
        }
        return true
    }

    private fun observeAppearance(deps: AppearanceDependencies) {
        viewModelScope.launch {
            combine(deps.reduceTransparency, deps.reduceMotion) { transparency, motion -> AppearanceSettingsState(transparency, motion) }
                .collect { appearance -> mutableState.update { it.copy(appearance = appearance) } }
        }
    }

    /** The update events. Returns true if [event] was one of them. */
    private fun onUpdateEvent(event: SettingsEvent): Boolean {
        val controller = updates ?: return false
        when (event) {
            SettingsEvent.CheckForUpdates -> controller.check()
            SettingsEvent.OpenLatestRelease -> if (!controller.openLatestRelease()) post { SettingsMessage.OpenFailed(it) }
            is SettingsEvent.AutoCheckUpdatesChanged -> controller.setAutoCheck(event.enabled)
            else -> return false
        }
        return true
    }

    private fun observeUpdates(controller: UpdateController) {
        viewModelScope.launch {
            combine(controller.status, controller.autoCheck) { status, auto -> status to auto }.collect { (status, auto) ->
                mutableState.update { state -> state.copy(about = state.about?.copy(status = status, autoCheck = auto)) }
            }
        }
    }

    /** Handles the phone section's events. Returns true if [event] belonged to it. */
    private fun onPhoneEvent(deps: PhoneSettingsDependencies, event: SettingsEvent): Boolean {
        when (event) {
            is SettingsEvent.DeviceNameChanged -> updatePhone {
                it.copy(deviceName = event.text, deviceNameError = validateDeviceName(event.text))
            }
            SettingsEvent.SaveDeviceName -> {
                val current = mutableState.value.phone ?: return true
                if (!current.canSaveName) return true
                val name = current.deviceName.trim()
                viewModelScope.launch {
                    deps.saveDeviceName(name)
                    post { SettingsMessage.NameSaved(it) }
                }
            }
            is SettingsEvent.StartOnBootChanged -> viewModelScope.launch { deps.saveStartOnBoot(event.enabled) }
            SettingsEvent.OpenBatterySettings -> deps.system.openBatteryOptimizationSettings()
            SettingsEvent.OpenNotificationSettings -> deps.system.openNotificationSettings()
            SettingsEvent.Refresh -> updatePhone { it.copy(notificationsEnabled = deps.system.notificationsEnabled()) }
            SettingsEvent.FindLaptopAgain -> deps.reconnect?.findLaptopNow()
            SettingsEvent.RequestUnpairPhone -> updatePhone { it.copy(confirmUnpair = true) }
            SettingsEvent.DismissUnpairPhone -> updatePhone { it.copy(confirmUnpair = false) }
            SettingsEvent.ConfirmUnpairPhone -> {
                updatePhone { it.copy(confirmUnpair = false) }
                viewModelScope.launch { deps.pairing.unpair() }
            }
            else -> return false
        }
        return true
    }

    /** Handles the desktop Clipboard section's events. Returns true if [event] belonged to it. */
    private fun onClipboardEvent(deps: ClipboardSettingsDependencies, event: SettingsEvent): Boolean {
        when (event) {
            is SettingsEvent.CaptureClipboardChanged -> viewModelScope.launch { deps.saveCaptureEnabled(event.enabled) }
            is SettingsEvent.AutoCopyChanged -> viewModelScope.launch { deps.saveAutoCopyEnabled(event.enabled) }
            SettingsEvent.ResumeCapture -> deps.control.setPaused(false)
            else -> return false
        }
        return true
    }

    private fun observeClipboard(deps: ClipboardSettingsDependencies) {
        viewModelScope.launch {
            combine(deps.captureEnabled, deps.autoCopyEnabled, deps.control.state) { capture, autoCopy, state ->
                ClipboardSettingsState(capture, autoCopy, paused = state == CaptureState.PAUSED)
            }.collect { clipboard -> mutableState.update { it.copy(clipboard = clipboard) } }
        }
    }

    /** Storage events; Refresh also re-reads the usage. Returns true if [event] belonged only to this section. */
    private fun onStorageEvent(event: SettingsEvent): Boolean {
        val deps = storage ?: return false
        when (event) {
            SettingsEvent.Refresh -> {
                refreshStorage()
                return false
            }
            SettingsEvent.RequestClearAll -> updateStorage { it.copy(confirmClear = true) }
            SettingsEvent.DismissClearAll -> updateStorage { it.copy(confirmClear = false) }
            SettingsEvent.ConfirmClearAll -> {
                updateStorage { it.copy(confirmClear = false, clearing = true) }
                viewModelScope.launch {
                    deps.clearAll()
                    updateStorage { it.copy(clearing = false) }
                    refreshStorage()
                    post { SettingsMessage.Cleared(it) }
                }
            }
            else -> return false
        }
        return true
    }

    private fun refreshStorage() {
        val deps = storage ?: return
        viewModelScope.launch {
            val used = deps.usedBytes()
            updateStorage { it.copy(usedBytes = used) }
        }
    }

    private fun updateStorage(change: (StorageSettingsState) -> StorageSettingsState) {
        mutableState.update { state -> state.storage?.let { state.copy(storage = change(it)) } ?: state }
    }

    private fun refreshAutostart() {
        val control = autostart ?: return
        viewModelScope.launch {
            val enabled = control.isEnabled()
            mutableState.update { it.copy(autostart = it.autostart?.copy(enabled = enabled, busy = false)) }
        }
    }

    private fun setAutostart(enabled: Boolean) {
        val control = autostart ?: return
        if (control.unavailableReason != null) return
        mutableState.update { it.copy(autostart = it.autostart?.copy(busy = true)) }
        viewModelScope.launch {
            if (!control.setEnabled(enabled)) post { SettingsMessage.AutostartFailed(it) }
            refreshAutostart()
        }
    }

    private fun observeDiscovery(deps: DiscoverySettingsDependencies) {
        viewModelScope.launch {
            combine(deps.enabled, deps.advertiser.state) { enabled, status -> DiscoverySettingsState(enabled, status) }
                .collect { discovery -> mutableState.update { it.copy(discovery = discovery) } }
        }
    }

    private fun observePhone(deps: PhoneSettingsDependencies) {
        updatePhone { it.copy(notificationsEnabled = deps.system.notificationsEnabled()) }
        viewModelScope.launch {
            deps.startOnBoot.collect { enabled -> updatePhone { it.copy(startOnBoot = enabled) } }
        }
        viewModelScope.launch {
            deps.pairing.pairingState.collect { state ->
                val info = (state as? PairingState.Paired)?.info
                updatePhone { it.copy(laptopName = info?.peerName, laptopAddress = info?.let { p -> "${p.host}:${p.port}" }) }
            }
        }
        viewModelScope.launch {
            deps.connection.collect { connection -> updatePhone { it.copy(connection = connection) } }
        }
        deps.reconnect?.let { reconnect ->
            viewModelScope.launch { reconnect.lastError.collect { error -> updatePhone { it.copy(lastError = error) } } }
        }
        viewModelScope.launch {
            deps.deviceName.collect { saved ->
                updatePhone { current ->
                    val untouched = current.deviceName == current.savedDeviceName
                    current.copy(
                        savedDeviceName = saved,
                        deviceName = if (untouched) saved else current.deviceName,
                        deviceNameError = if (untouched) null else current.deviceNameError,
                    )
                }
            }
        }
    }

    private fun updatePhone(change: (PhoneSettingsState) -> PhoneSettingsState) {
        mutableState.update { state -> state.phone?.let { state.copy(phone = change(it)) } ?: state }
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
            combine(controller.pairedDevices, controller.onlineDeviceIds) { devices, online ->
                devices.map { it.copy(online = it.deviceId in online) }
            }.collect { devices -> mutableState.update { it.copy(devices = devices) } }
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

    private fun validateDeviceName(text: String): DeviceNameError? = when {
        text.isBlank() -> DeviceNameError.BLANK
        text.trim().length > MAX_DEVICE_NAME_LENGTH -> DeviceNameError.TOO_LONG
        else -> null
    }

    private fun ServerState.portOrNull(): Int? = (this as? ServerState.Running)?.port

    companion object {
        const val TICK_MILLIS = 1_000L
        const val MAX_DEVICE_NAME_LENGTH = 40
        private const val MILLIS_PER_SECOND = 1_000L
    }
}
