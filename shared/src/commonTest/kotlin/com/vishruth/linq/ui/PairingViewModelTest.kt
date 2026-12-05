package com.vishruth.linq.ui

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.data.FakePairingRepository
import com.vishruth.linq.data.PairingInfo
import com.vishruth.linq.net.client.AddressError
import com.vishruth.linq.net.client.ApiError
import com.vishruth.linq.net.client.ServerAddress
import com.vishruth.linq.net.discovery.DiscoveredServer
import com.vishruth.linq.net.discovery.FakeDiscoveryService
import com.vishruth.linq.ui.pairing.PairingUiEvent
import com.vishruth.linq.ui.pairing.PairingViewModel
import com.vishruth.linq.ui.pairing.TestResult
import com.vishruth.linq.ui.pairing.text
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class PairingViewModelTest {
    private val repository = FakePairingRepository()
    private val paired = mutableListOf<PairingInfo>()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(emulator: Boolean = false) =
        PairingViewModel(repository, Clock { testScheduler.currentTime }, emulator, onPaired = { paired += it })

    private fun PairingViewModel.fill(host: String = "192.168.1.5", port: String = "48721", pin: String = "123456") {
        onEvent(PairingUiEvent.HostChanged(host))
        onEvent(PairingUiEvent.PortChanged(port))
        onEvent(PairingUiEvent.PinChanged(pin))
    }

    @Test
    fun startsEmptyWithTheDefaultPortAndButtonsDisabled() = runTest {
        val state = viewModel().uiState.value
        assertEquals("", state.host)
        assertEquals("48721", state.port)
        assertFalse(state.canTest)
        assertFalse(state.canPair)
        assertNull(state.addressError)
    }

    @Test
    fun restoresTheLastTypedAddressButNeverThePin() = runTest {
        repository.remembered = "10.0.2.2" to "48800"
        val state = viewModel().uiState.value
        assertEquals("10.0.2.2", state.host)
        assertEquals("48800", state.port)
        assertEquals("", state.pin)
        assertTrue(state.canTest)
    }

    @Test
    fun validationControlsTheButtons() = runTest {
        val vm = viewModel()
        vm.onEvent(PairingUiEvent.HostChanged("not an address"))
        assertEquals(AddressError.INVALID_HOST, vm.uiState.value.addressError)
        assertFalse(vm.uiState.value.canTest)

        vm.onEvent(PairingUiEvent.HostChanged("192.168.1.5"))
        assertNull(vm.uiState.value.addressError)
        assertTrue(vm.uiState.value.canTest)
        assertFalse(vm.uiState.value.canPair)

        vm.onEvent(PairingUiEvent.PinChanged("12345"))
        assertFalse(vm.uiState.value.canPair)
        vm.onEvent(PairingUiEvent.PinChanged("123456"))
        assertTrue(vm.uiState.value.canPair)

        vm.onEvent(PairingUiEvent.PortChanged("70000"))
        assertEquals(AddressError.INVALID_PORT, vm.uiState.value.addressError)
        assertFalse(vm.uiState.value.canPair)
    }

    @Test
    fun pinAndPortKeepOnlyDigitsAndAreLimited() = runTest {
        val vm = viewModel()
        vm.onEvent(PairingUiEvent.PinChanged("12a3 4-5678"))
        assertEquals("123456", vm.uiState.value.pin)
        vm.onEvent(PairingUiEvent.PortChanged("4x87211"))
        assertEquals("48721", vm.uiState.value.port)
    }

    @Test
    fun emulatorShortcutFillsTheHostAddress() = runTest {
        val vm = viewModel(emulator = true)
        assertTrue(vm.uiState.value.showEmulatorShortcut)
        vm.onEvent(PairingUiEvent.PortChanged("1"))
        vm.onEvent(PairingUiEvent.UseEmulatorAddress)
        assertEquals("10.0.2.2", vm.uiState.value.host)
        assertEquals("48721", vm.uiState.value.port)
        assertFalse(viewModel(emulator = false).uiState.value.showEmulatorShortcut)
    }

    @Test
    fun testConnectionShowsTheLaptopOrTheError() = runTest {
        val vm = viewModel()
        vm.fill()
        vm.onEvent(PairingUiEvent.TestConnection)
        assertEquals(TestResult.Found("LAPTOP"), vm.uiState.value.testResult)
        assertEquals("192.168.1.5" to "48721", repository.remembered)

        repository.nextTest = AppResult.Failure(ApiError.NotLinq)
        vm.onEvent(PairingUiEvent.TestConnection)
        assertEquals(TestResult.Failed(ApiError.NotLinq), vm.uiState.value.testResult)

        vm.onEvent(PairingUiEvent.HostChanged("192.168.1.6"))
        assertNull(vm.uiState.value.testResult)
    }

    @Test
    fun pairShowsProgressThenReportsSuccess() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.pairGate = gate
        val vm = viewModel()
        vm.fill(host = "http://10.0.2.2:48721/")
        vm.onEvent(PairingUiEvent.Pair)
        assertTrue(vm.uiState.value.isPairing)
        assertFalse(vm.uiState.value.canPair)
        assertFalse(vm.uiState.value.canTest)

        gate.complete(Unit)
        runCurrent()
        assertFalse(vm.uiState.value.isPairing)
        assertEquals(listOf(ServerAddress("10.0.2.2", 48721) to "123456"), repository.pairedWith)
        assertEquals("LAPTOP", paired.single().peerName)
        assertEquals("", vm.uiState.value.pin)
    }

    @Test
    fun pairErrorsAreShownAndCleared() = runTest {
        val vm = viewModel()
        vm.fill()
        repository.failPairWith(ApiError.WrongPin)
        vm.onEvent(PairingUiEvent.Pair)
        assertEquals(ApiError.WrongPin, vm.uiState.value.error)
        assertTrue(paired.isEmpty())
        vm.onEvent(PairingUiEvent.PinChanged("654321"))
        assertNull(vm.uiState.value.error)

        repository.failPairWith(ApiError.PinExpired)
        vm.onEvent(PairingUiEvent.Pair)
        assertEquals(ApiError.PinExpired, vm.uiState.value.error)
        assertTrue(vm.uiState.value.canPair)
    }

    @Test
    fun lockoutCountsDownAndDisablesPairUntilItEnds() = runTest {
        val vm = viewModel()
        vm.fill()
        repository.failPairWith(ApiError.LockedOut(3))
        vm.onEvent(PairingUiEvent.Pair)
        assertEquals(3, vm.uiState.value.lockedSecondsLeft)
        assertFalse(vm.uiState.value.canPair)
        assertTrue(vm.uiState.value.canTest)

        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(2, vm.uiState.value.lockedSecondsLeft)
        assertEquals(Strings.lockedOut(2), ApiError.LockedOut(3).text(vm.uiState.value.lockedSecondsLeft))

        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(0, vm.uiState.value.lockedSecondsLeft)
        assertNull(vm.uiState.value.error)
        assertTrue(vm.uiState.value.canPair)
    }

    @Test
    fun revokedNoticeIsShownUntilDismissed() = runTest {
        val info = PairingInfo("10.0.2.2", 48721, "token", "LAPTOP")
        repository.state.value = com.vishruth.linq.data.PairingState.Paired(info)
        repository.onRevoked("token")
        val vm = viewModel()
        assertTrue(vm.uiState.value.showRevokedNotice)
        vm.onEvent(PairingUiEvent.DismissRevokedNotice)
        assertFalse(vm.uiState.value.showRevokedNotice)
        assertFalse(repository.revokedNotice.value)
    }

    @Test
    fun everyErrorHasPlainText() {
        val errors = listOf(
            ApiError.Unreachable, ApiError.Timeout, ApiError.WrongPin, ApiError.PinExpired, ApiError.LockedOut(5),
            ApiError.Unauthorized, ApiError.RateLimited(null), ApiError.NotLinq, ApiError.Server("x"), ApiError.Unknown,
        )
        val texts = errors.map { it.text() }
        assertTrue(texts.all { it.isNotBlank() })
        assertEquals(texts.size, texts.toSet().size)
        assertTrue(ApiError.PinExpired.text().contains("Start pairing"))
    }

    @Test
    fun laptopsOnTheNetworkAreListedWhileVisibleAndATapOnlyFillsTheAddress() = runTest {
        val discovery = FakeDiscoveryService(listOf(DiscoveredServer("6f1c2b9a-3d4e-4f5a-8b6c-7d8e9f0a1b2c", "LAPTOP-1", "192.168.1.20", 48722, "1")))
        val vm = PairingViewModel(repository, Clock { testScheduler.currentTime }, false, onPaired = { paired += it }, discovery = discovery)
        assertTrue(vm.uiState.value.discoveryAvailable)
        assertTrue(vm.uiState.value.discovered.isEmpty())
        vm.onEvent(PairingUiEvent.ScreenVisible(true))
        runCurrent()
        assertTrue(discovery.running)
        val server = vm.uiState.value.discovered.single()
        vm.onEvent(PairingUiEvent.UseDiscovered(server))
        assertEquals("192.168.1.20", vm.uiState.value.host)
        assertEquals("48722", vm.uiState.value.port)
        assertTrue(repository.pairedWith.isEmpty(), "tapping does not pair")
        assertFalse(vm.uiState.value.canPair, "the PIN is still required")
        vm.onEvent(PairingUiEvent.ScreenVisible(false))
        runCurrent()
        assertFalse(discovery.running, "discovery stops when the screen is hidden")
        assertTrue(vm.uiState.value.discovered.isEmpty())
        assertFalse(viewModel().uiState.value.discoveryAvailable, "no discovery on the desktop")
    }
}