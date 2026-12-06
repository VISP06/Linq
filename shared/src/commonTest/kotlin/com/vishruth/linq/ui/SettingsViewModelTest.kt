package com.vishruth.linq.ui

import com.vishruth.linq.core.Clock
import com.vishruth.linq.data.FakePairingRepository
import com.vishruth.linq.data.PairingInfo
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.net.PairedDeviceInfo
import com.vishruth.linq.net.PairingController
import com.vishruth.linq.net.PairingEvent
import com.vishruth.linq.net.PairingSession
import com.vishruth.linq.net.ServerState
import com.vishruth.linq.platform.AdvertiserState
import com.vishruth.linq.platform.Autostart
import com.vishruth.linq.platform.CaptureState
import com.vishruth.linq.platform.ClipboardCaptureControl
import com.vishruth.linq.platform.ClipboardManager
import com.vishruth.linq.platform.DiscoveryAdvertiser
import com.vishruth.linq.platform.PhoneSystemSettings
import com.vishruth.linq.ui.settings.ClipboardSettingsDependencies
import com.vishruth.linq.ui.settings.ClipboardSettingsState
import com.vishruth.linq.ui.settings.DeviceNameError
import com.vishruth.linq.ui.settings.DiscoverySettingsDependencies
import com.vishruth.linq.ui.settings.DiscoverySettingsState
import com.vishruth.linq.ui.settings.PhoneSettingsDependencies
import com.vishruth.linq.ui.settings.SettingsEvent
import com.vishruth.linq.ui.settings.SettingsMessage
import com.vishruth.linq.ui.settings.SettingsViewModel
import com.vishruth.linq.ui.settings.StorageDependencies
import com.vishruth.linq.update.FakeUpdateSettings
import com.vishruth.linq.update.RecordingUriOpener
import com.vishruth.linq.update.UpdateCheckResult
import com.vishruth.linq.update.UpdateChecker
import com.vishruth.linq.update.UpdateController
import com.vishruth.linq.update.UpdateFailure
import com.vishruth.linq.update.UpdatePlatform
import com.vishruth.linq.update.UpdateStatus
import com.vishruth.linq.update.release
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private class FakePairingController(private val clock: () -> Long) : PairingController {
    override val serverState = MutableStateFlow<ServerState>(ServerState.Running(48721))
    override val session = MutableStateFlow<PairingSession?>(null)
    override val addresses = MutableStateFlow(listOf("192.168.1.20", "10.0.0.5"))
    override val pairedDevices = MutableStateFlow<List<PairedDeviceInfo>>(emptyList())
    override val events = MutableSharedFlow<PairingEvent>(extraBufferCapacity = 4)
    override val onlineDeviceIds = MutableStateFlow<Set<String>>(emptySet())
    val unpaired = mutableListOf<String>()

    override fun startPairing() {
        session.value = PairingSession("123456", clock() + 120_000)
    }

    override fun cancelPairing() {
        session.value = null
    }

    override fun unpair(deviceId: String) {
        unpaired += deviceId
    }
}

private class RecordingClipboard : ClipboardManager {
    val copied = mutableListOf<String>()

    override fun copyText(text: String): Boolean {
        copied += text
        return true
    }
}

private class FakeAutostart(override val unavailableReason: String? = null, var succeeds: Boolean = true) : Autostart {
    var enabled = false
    val requests = mutableListOf<Boolean>()

    override suspend fun isEnabled(): Boolean = enabled

    override suspend fun setEnabled(enabled: Boolean): Boolean {
        requests += enabled
        if (succeeds) this.enabled = enabled
        return succeeds
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private var now = 0L

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.nowFromScheduler(): () -> Long = { testScheduler.currentTime }

    @Test
    fun withoutAControllerThePairingSectionIsHiddenAndEventsAreIgnored() = runTest {
        val vm = SettingsViewModel(pairing = null, clipboard = RecordingClipboard(), clock = Clock { now })
        assertFalse(vm.uiState.value.pairingAvailable)
        vm.onEvent(SettingsEvent.StartPairing)
        assertNull(vm.uiState.value.pairing.pin)
    }

    @Test
    fun showsServerStateAddressesAndDevices() = runTest {
        val controller = FakePairingController(nowFromScheduler())
        val vm = SettingsViewModel(controller, RecordingClipboard(), Clock { testScheduler.currentTime })
        val state = vm.uiState.value
        assertTrue(state.pairingAvailable)
        assertEquals(ServerState.Running(48721), state.server)
        assertEquals(48721, state.pairing.port)
        assertEquals(listOf("192.168.1.20", "10.0.0.5"), state.pairing.addresses)

        val device = PairedDeviceInfo("d1", "Pixel", 1, 2)
        controller.pairedDevices.value = listOf(device)
        assertEquals(listOf(device), vm.uiState.value.devices)

        controller.serverState.value = ServerState.Failed("no port")
        assertNull(vm.uiState.value.pairing.port)
    }

    @Test
    fun countdownTicksAndThePinIsClearedWhenItExpires() = runTest {
        val controller = FakePairingController(nowFromScheduler())
        val vm = SettingsViewModel(controller, RecordingClipboard(), Clock { testScheduler.currentTime })

        vm.onEvent(SettingsEvent.StartPairing)
        assertEquals("123456", vm.uiState.value.pairing.pin)
        assertEquals(120, vm.uiState.value.pairing.secondsLeft)

        advanceTimeBy(30_000)
        runCurrent()
        assertEquals(90, vm.uiState.value.pairing.secondsLeft)

        advanceTimeBy(90_000)
        runCurrent()
        assertNull(vm.uiState.value.pairing.pin)
        assertNull(controller.session.value)
        assertIs<SettingsMessage.PinExpired>(vm.uiState.value.message)
    }

    @Test
    fun aPairedEventShowsTheDeviceNameAndCancelHidesThePin() = runTest {
        val controller = FakePairingController(nowFromScheduler())
        val vm = SettingsViewModel(controller, RecordingClipboard(), Clock { testScheduler.currentTime })
        vm.onEvent(SettingsEvent.StartPairing)
        controller.session.value = null
        controller.events.emit(PairingEvent.Paired("Pixel 8"))
        assertNull(vm.uiState.value.pairing.pin)
        val message = assertIs<SettingsMessage.Paired>(vm.uiState.value.message)
        assertEquals("Pixel 8", message.deviceName)

        vm.onEvent(SettingsEvent.MessageShown(message.key))
        assertNull(vm.uiState.value.message)

        vm.onEvent(SettingsEvent.StartPairing)
        vm.onEvent(SettingsEvent.CancelPairing)
        assertNull(vm.uiState.value.pairing.pin)
    }

    @Test
    fun copyPutsTheGroupedPinAndFirstAddressOnTheClipboard() = runTest {
        val clipboard = RecordingClipboard()
        val controller = FakePairingController(nowFromScheduler())
        val vm = SettingsViewModel(controller, clipboard, Clock { testScheduler.currentTime })
        vm.onEvent(SettingsEvent.CopyPairingInfo)
        assertTrue(clipboard.copied.isEmpty())

        vm.onEvent(SettingsEvent.StartPairing)
        vm.onEvent(SettingsEvent.CopyPairingInfo)
        assertEquals(listOf("PIN 123 456, address 192.168.1.20:48721"), clipboard.copied)
        assertIs<SettingsMessage.Copied>(vm.uiState.value.message)
    }

    @Test
    fun unpairNeedsConfirmation() = runTest {
        val controller = FakePairingController(nowFromScheduler())
        val vm = SettingsViewModel(controller, RecordingClipboard(), Clock { testScheduler.currentTime })
        val device = PairedDeviceInfo("d1", "Pixel", 1, 2)

        vm.onEvent(SettingsEvent.RequestUnpair(device))
        assertEquals(device, vm.uiState.value.confirmUnpair)
        vm.onEvent(SettingsEvent.DismissUnpair)
        assertNull(vm.uiState.value.confirmUnpair)
        assertTrue(controller.unpaired.isEmpty())

        vm.onEvent(SettingsEvent.RequestUnpair(device))
        vm.onEvent(SettingsEvent.ConfirmUnpair)
        assertEquals(listOf("d1"), controller.unpaired)
        assertNull(vm.uiState.value.confirmUnpair)
    }

    private fun phoneDeps(pairing: FakePairingRepository, names: MutableStateFlow<String>, connection: MutableStateFlow<ConnectionState>) =
        PhoneSettingsDependencies(
            pairing = pairing,
            connection = connection,
            deviceName = names,
            saveDeviceName = { names.value = it },
            startOnBoot = bootSetting,
            saveStartOnBoot = { bootSetting.value = it },
            system = system,
        )

    private val bootSetting = MutableStateFlow(true)
    private val system = FakeSystemSettings()

    private class FakeSystemSettings : PhoneSystemSettings {
        var enabled = true
        val opened = mutableListOf<String>()

        override fun notificationsEnabled(): Boolean = enabled

        override fun openNotificationSettings() {
            opened += "notifications"
        }

        override fun openBatteryOptimizationSettings() {
            opened += "battery"
        }
    }

    @Test
    fun startOnBootAndSystemLinksWork() = runTest {
        system.enabled = false
        val vm = SettingsViewModel(
            null, RecordingClipboard(), Clock { 0 },
            phoneDeps(FakePairingRepository(), MutableStateFlow("Pixel"), MutableStateFlow(ConnectionState.OFFLINE)),
        )
        val phone = assertNotNull(vm.uiState.value.phone)
        assertTrue(phone.startOnBoot)
        assertFalse(phone.notificationsEnabled)

        vm.onEvent(SettingsEvent.StartOnBootChanged(false))
        assertFalse(bootSetting.value)
        assertFalse(vm.uiState.value.phone?.startOnBoot == true)

        vm.onEvent(SettingsEvent.OpenBatterySettings)
        vm.onEvent(SettingsEvent.OpenNotificationSettings)
        assertEquals(listOf("battery", "notifications"), system.opened)

        system.enabled = true
        vm.onEvent(SettingsEvent.Refresh)
        assertTrue(vm.uiState.value.phone?.notificationsEnabled == true)
    }

    @Test
    fun phoneSectionShowsTheLaptopAndConnection() = runTest {
        val pairing = FakePairingRepository(PairingInfo("10.0.2.2", 48721, "t", "LAPTOP-1"))
        val connection = MutableStateFlow(ConnectionState.SEARCHING)
        val vm = SettingsViewModel(null, RecordingClipboard(), Clock { 0 }, phoneDeps(pairing, MutableStateFlow("Pixel"), connection))
        val phone = assertNotNull(vm.uiState.value.phone)
        assertFalse(vm.uiState.value.pairingAvailable)
        assertEquals("LAPTOP-1", phone.laptopName)
        assertEquals("10.0.2.2:48721", phone.laptopAddress)
        assertEquals(ConnectionState.SEARCHING, phone.connection)
        connection.value = ConnectionState.CONNECTED
        assertEquals(ConnectionState.CONNECTED, vm.uiState.value.phone?.connection)
    }

    @Test
    fun laptopHasNoPhoneSection() = runTest {
        val vm = SettingsViewModel(FakePairingController(nowFromScheduler()), RecordingClipboard(), Clock { 0 })
        assertNull(vm.uiState.value.phone)
    }

    @Test
    fun unpairThisPhoneNeedsConfirmation() = runTest {
        val pairing = FakePairingRepository(PairingInfo("10.0.2.2", 48721, "t", "LAPTOP-1"))
        val vm = SettingsViewModel(
            null, RecordingClipboard(), Clock { 0 },
            phoneDeps(pairing, MutableStateFlow("Pixel"), MutableStateFlow(ConnectionState.CONNECTED)),
        )
        vm.onEvent(SettingsEvent.RequestUnpairPhone)
        assertTrue(vm.uiState.value.phone?.confirmUnpair == true)
        vm.onEvent(SettingsEvent.DismissUnpairPhone)
        assertEquals(0, pairing.unpairCalls)

        vm.onEvent(SettingsEvent.RequestUnpairPhone)
        vm.onEvent(SettingsEvent.ConfirmUnpairPhone)
        assertEquals(1, pairing.unpairCalls)
        assertFalse(vm.uiState.value.phone?.confirmUnpair == true)
        assertNull(vm.uiState.value.phone?.laptopName)
    }

    @Test
    fun deviceNameIsValidatedAndSaved() = runTest {
        val names = MutableStateFlow("Pixel")
        val vm = SettingsViewModel(
            null, RecordingClipboard(), Clock { 0 },
            phoneDeps(FakePairingRepository(), names, MutableStateFlow(ConnectionState.OFFLINE)),
        )
        assertEquals("Pixel", vm.uiState.value.phone?.deviceName)
        assertFalse(vm.uiState.value.phone?.canSaveName == true)

        vm.onEvent(SettingsEvent.DeviceNameChanged("   "))
        assertEquals(DeviceNameError.BLANK, vm.uiState.value.phone?.deviceNameError)
        vm.onEvent(SettingsEvent.SaveDeviceName)
        assertEquals("Pixel", names.value)

        vm.onEvent(SettingsEvent.DeviceNameChanged("x".repeat(41)))
        assertEquals(DeviceNameError.TOO_LONG, vm.uiState.value.phone?.deviceNameError)

        vm.onEvent(SettingsEvent.DeviceNameChanged("  My Pixel  "))
        assertNull(vm.uiState.value.phone?.deviceNameError)
        assertTrue(vm.uiState.value.phone?.canSaveName == true)
        vm.onEvent(SettingsEvent.SaveDeviceName)
        assertEquals("My Pixel", names.value)
        assertIs<SettingsMessage.NameSaved>(vm.uiState.value.message)
        assertFalse(vm.uiState.value.phone?.canSaveName == true)
    }

    private class FakeCaptureControl : ClipboardCaptureControl {
        override val state = MutableStateFlow(CaptureState.RUNNING)
        override val notices = MutableSharedFlow<String>()

        override fun setPaused(paused: Boolean) {
            state.value = if (paused) CaptureState.PAUSED else CaptureState.RUNNING
        }
    }

    @Test
    fun desktopClipboardSectionShowsSwitchesAndResumes() = runTest {
        val capture = MutableStateFlow(true)
        val autoCopy = MutableStateFlow(true)
        val control = FakeCaptureControl()
        val vm = SettingsViewModel(
            FakePairingController(nowFromScheduler()), RecordingClipboard(), Clock { 0 },
            clipboardDeps = ClipboardSettingsDependencies(
                captureEnabled = capture,
                saveCaptureEnabled = { capture.value = it },
                autoCopyEnabled = autoCopy,
                saveAutoCopyEnabled = { autoCopy.value = it },
                control = control,
            ),
        )
        assertEquals(ClipboardSettingsState(captureEnabled = true, autoCopyEnabled = true, paused = false), vm.uiState.value.clipboard)

        vm.onEvent(SettingsEvent.CaptureClipboardChanged(false))
        vm.onEvent(SettingsEvent.AutoCopyChanged(false))
        assertEquals(false, capture.value)
        assertEquals(false, autoCopy.value)
        assertEquals(ClipboardSettingsState(captureEnabled = false, autoCopyEnabled = false), vm.uiState.value.clipboard)

        control.setPaused(true)
        assertTrue(vm.uiState.value.clipboard?.paused == true)
        vm.onEvent(SettingsEvent.ResumeCapture)
        assertEquals(CaptureState.RUNNING, control.state.value)
        assertFalse(vm.uiState.value.clipboard?.paused == true)
    }

    @Test
    fun thePhoneHasNoClipboardSection() = runTest {
        val vm = SettingsViewModel(
            null, RecordingClipboard(), Clock { 0 },
            phoneDeps(FakePairingRepository(), MutableStateFlow("Pixel"), MutableStateFlow(ConnectionState.OFFLINE)),
        )
        assertNull(vm.uiState.value.clipboard)
    }

    @Test
    fun theDiscoverySwitchAndStatusFollowTheAdvertiser() = runTest {
        val enabled = MutableStateFlow(true)
        val status = MutableStateFlow<AdvertiserState>(AdvertiserState.Advertising(listOf("192.168.1.20")))
        val saved = mutableListOf<Boolean>()
        val deps = DiscoverySettingsDependencies(
            enabled = enabled,
            saveEnabled = { saved += it; enabled.value = it },
            advertiser = object : DiscoveryAdvertiser {
                override val state = status
            },
        )
        val vm = SettingsViewModel(pairing = null, clipboard = RecordingClipboard(), clock = Clock { now }, discoveryDeps = deps)
        runCurrent()
        assertEquals(DiscoverySettingsState(true, AdvertiserState.Advertising(listOf("192.168.1.20"))), vm.uiState.value.discovery)
        vm.onEvent(SettingsEvent.DiscoverableChanged(false))
        status.value = AdvertiserState.Off
        runCurrent()
        assertEquals(listOf(false), saved)
        assertEquals(DiscoverySettingsState(false, AdvertiserState.Off), vm.uiState.value.discovery)
        assertNull(SettingsViewModel(pairing = null, clipboard = RecordingClipboard(), clock = Clock { now }).uiState.value.discovery)
    }

    @Test
    fun storageShowsUsedBytesAndClearAllNeedsConfirmation() = runTest {
        var used = 4_096L
        var clears = 0
        val storage = StorageDependencies(usedBytes = { used }, clearAll = { clears++; used = 0L })
        val vm = SettingsViewModel(pairing = null, clipboard = RecordingClipboard(), clock = Clock { now }, storage = storage)
        assertEquals(4_096L, vm.uiState.value.storage?.usedBytes)
        assertNull(SettingsViewModel(pairing = null, clipboard = RecordingClipboard(), clock = Clock { now }).uiState.value.storage)

        vm.onEvent(SettingsEvent.RequestClearAll)
        assertEquals(true, vm.uiState.value.storage?.confirmClear)
        vm.onEvent(SettingsEvent.DismissClearAll)
        assertEquals(false, vm.uiState.value.storage?.confirmClear)
        assertEquals(0, clears)

        vm.onEvent(SettingsEvent.RequestClearAll)
        vm.onEvent(SettingsEvent.ConfirmClearAll)
        assertEquals(1, clears)
        val state = assertNotNull(vm.uiState.value.storage)
        assertFalse(state.confirmClear)
        assertFalse(state.clearing)
        assertEquals(0L, state.usedBytes)
        assertIs<SettingsMessage.Cleared>(vm.uiState.value.message)

        used = 10L
        vm.onEvent(SettingsEvent.Refresh)
        assertEquals(10L, vm.uiState.value.storage?.usedBytes)
    }

    @Test
    fun startWithWindowsTogglesTheShortcut() = runTest {
        val autostart = FakeAutostart()
        val vm = SettingsViewModel(pairing = null, clipboard = RecordingClipboard(), clock = Clock { now }, autostart = autostart)
        val initial = assertNotNull(vm.uiState.value.autostart)
        assertFalse(initial.enabled)
        assertNull(initial.unavailableReason)

        vm.onEvent(SettingsEvent.StartWithWindowsChanged(true))
        assertEquals(listOf(true), autostart.requests)
        assertEquals(true, vm.uiState.value.autostart?.enabled)
        assertEquals(false, vm.uiState.value.autostart?.busy)

        vm.onEvent(SettingsEvent.StartWithWindowsChanged(false))
        assertEquals(false, vm.uiState.value.autostart?.enabled)
        assertNull(SettingsViewModel(pairing = null, clipboard = RecordingClipboard(), clock = Clock { now }).uiState.value.autostart)
    }

    @Test
    fun aFailedOrUnavailableAutostartIsReported() = runTest {
        val failing = FakeAutostart(succeeds = false)
        val vm = SettingsViewModel(pairing = null, clipboard = RecordingClipboard(), clock = Clock { now }, autostart = failing)
        vm.onEvent(SettingsEvent.StartWithWindowsChanged(true))
        assertIs<SettingsMessage.AutostartFailed>(vm.uiState.value.message)
        assertEquals(false, vm.uiState.value.autostart?.enabled)

        val unavailable = FakeAutostart(unavailableReason = "not installed")
        val disabled = SettingsViewModel(pairing = null, clipboard = RecordingClipboard(), clock = Clock { now }, autostart = unavailable)
        assertEquals("not installed", disabled.uiState.value.autostart?.unavailableReason)
        disabled.onEvent(SettingsEvent.StartWithWindowsChanged(true))
        assertTrue(unavailable.requests.isEmpty())
    }

    private fun TestScope.updateController(
        platform: UpdatePlatform = UpdatePlatform.ANDROID,
        settings: FakeUpdateSettings = FakeUpdateSettings(),
        opener: RecordingUriOpener = RecordingUriOpener(),
        checker: UpdateChecker,
    ) = UpdateController(checker, settings, Clock { now }, backgroundScope, opener, platform, "1.0.1")

    @Test
    fun aboutShowsTheVersionAndTheDebugApkNoteOnlyOnAndroid() = runTest {
        val android = SettingsViewModel(null, RecordingClipboard(), Clock { now }, updates = updateController { UpdateCheckResult.Failed(UpdateFailure.OFFLINE) })
        val about = assertNotNull(android.uiState.value.about)
        assertEquals("1.0.1", about.version)
        assertTrue(about.showDebugApkNote)
        assertEquals(UpdateStatus.Idle, about.status, "nothing is checked until the user asks")

        val desktop = SettingsViewModel(null, RecordingClipboard(), Clock { now }, updates = updateController(UpdatePlatform.WINDOWS) { UpdateCheckResult.Failed(UpdateFailure.OFFLINE) })
        assertFalse(assertNotNull(desktop.uiState.value.about).showDebugApkNote)
        assertNull(SettingsViewModel(null, RecordingClipboard(), Clock { now }).uiState.value.about)
    }

    @Test
    fun checkForUpdatesGoesThroughCheckingToAvailableAndOpensTheRelease() = runTest {
        val gate = CompletableDeferred<Unit>()
        val opener = RecordingUriOpener()
        val vm = SettingsViewModel(null, RecordingClipboard(), Clock { now }, updates = updateController(opener = opener) {
            gate.await()
            UpdateCheckResult.Available(release("v1.2.0"))
        })
        vm.onEvent(SettingsEvent.CheckForUpdates)
        runCurrent()
        assertEquals(UpdateStatus.Checking, vm.uiState.value.about?.status)
        gate.complete(Unit)
        runCurrent()
        val result = assertIs<UpdateStatus.Done>(vm.uiState.value.about?.status).result
        assertEquals("v1.2.0", assertIs<UpdateCheckResult.Available>(result).latest.tag)

        vm.onEvent(SettingsEvent.OpenLatestRelease)
        assertEquals(listOf("https://github.com/VISP06/Linq/releases/download/v1.2.0/Linq-android.apk"), opener.opened)
        opener.succeeds = false
        vm.onEvent(SettingsEvent.OpenLatestRelease)
        assertIs<SettingsMessage.OpenFailed>(vm.uiState.value.message)
    }

    @Test
    fun aFailedCheckCanBeRetriedAndTheAutoSwitchIsSaved() = runTest {
        val results = mutableListOf<UpdateCheckResult>(
            UpdateCheckResult.Failed(UpdateFailure.RATE_LIMITED, 403),
            UpdateCheckResult.UpToDate(release("v1.0.1")),
        )
        val settings = FakeUpdateSettings()
        val vm = SettingsViewModel(null, RecordingClipboard(), Clock { now }, updates = updateController(settings = settings) { results.removeAt(0) })
        vm.onEvent(SettingsEvent.CheckForUpdates)
        runCurrent()
        assertEquals(UpdateFailure.RATE_LIMITED, assertIs<UpdateCheckResult.Failed>(assertIs<UpdateStatus.Done>(vm.uiState.value.about?.status).result).reason)
        vm.onEvent(SettingsEvent.CheckForUpdates)
        runCurrent()
        assertIs<UpdateCheckResult.UpToDate>(assertIs<UpdateStatus.Done>(vm.uiState.value.about?.status).result)

        vm.onEvent(SettingsEvent.AutoCheckUpdatesChanged(true))
        runCurrent()
        assertTrue(settings.autoCheckUpdates.value)
        assertEquals(true, vm.uiState.value.about?.autoCheck)
    }
}