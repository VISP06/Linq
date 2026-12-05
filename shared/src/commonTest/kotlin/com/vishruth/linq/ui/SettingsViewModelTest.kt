package com.vishruth.linq.ui

import com.vishruth.linq.core.Clock
import com.vishruth.linq.net.PairedDeviceInfo
import com.vishruth.linq.net.PairingController
import com.vishruth.linq.net.PairingEvent
import com.vishruth.linq.net.PairingSession
import com.vishruth.linq.net.ServerState
import com.vishruth.linq.platform.ClipboardManager
import com.vishruth.linq.ui.settings.SettingsEvent
import com.vishruth.linq.ui.settings.SettingsMessage
import com.vishruth.linq.ui.settings.SettingsViewModel
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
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
}
