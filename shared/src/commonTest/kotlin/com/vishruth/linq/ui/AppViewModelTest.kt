package com.vishruth.linq.ui

import com.vishruth.linq.app.AppRole
import com.vishruth.linq.data.PairingInfo
import com.vishruth.linq.data.PairingState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    private val info = PairingInfo("10.0.2.2", 48721, "token", "LAPTOP")

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun laptopStartsOnTodayAndBackReturnsFromAnyScreen() {
        val vm = AppViewModel(AppRole.LAPTOP, pairingState = null)
        assertEquals(Screen.Today, vm.screen.value)
        vm.openScreen(Screen.History)
        assertEquals(Screen.History, vm.screen.value)
        vm.back()
        assertEquals(Screen.Today, vm.screen.value)
        vm.openScreen(Screen.Settings)
        assertEquals(Screen.Settings, vm.screen.value)
        vm.back()
        assertEquals(Screen.Today, vm.screen.value)
    }

    @Test
    fun laptopNeverShowsThePairingScreen() {
        val vm = AppViewModel(AppRole.LAPTOP, MutableStateFlow(PairingState.Unpaired))
        assertEquals(Screen.Today, vm.screen.value)
        vm.openScreen(Screen.Pairing)
        assertEquals(Screen.Today, vm.screen.value)
    }

    @Test
    fun phoneWaitsForThePairingStateThenGates() {
        assertEquals(Screen.Starting, AppViewModel(AppRole.PHONE, emptyFlow()).screen.value)

        val state = MutableStateFlow<PairingState>(PairingState.Unpaired)
        val vm = AppViewModel(AppRole.PHONE, state)
        assertEquals(Screen.Pairing, vm.screen.value)
        vm.openScreen(Screen.Settings)
        assertEquals(Screen.Pairing, vm.screen.value)

        state.value = PairingState.Paired(info)
        assertEquals(Screen.Settings, vm.screen.value)

        state.value = PairingState.Unpaired
        assertEquals(Screen.Pairing, vm.screen.value)
    }

    @Test
    fun onPairedShowsTodayWithANotice() {
        val state = MutableStateFlow<PairingState>(PairingState.Unpaired)
        val vm = AppViewModel(AppRole.PHONE, state)
        vm.openScreen(Screen.Settings)
        vm.onPaired("Paired with LAPTOP")
        state.value = PairingState.Paired(info)
        assertEquals(Screen.Today, vm.screen.value)
        assertEquals("Paired with LAPTOP", vm.notice.value)
        vm.noticeShown()
        assertNull(vm.notice.value)
    }
}
