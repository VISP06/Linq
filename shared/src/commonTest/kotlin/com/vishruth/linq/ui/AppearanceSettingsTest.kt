package com.vishruth.linq.ui

import com.vishruth.linq.ui.settings.AppearanceDependencies
import com.vishruth.linq.ui.settings.AppearanceSettingsState
import com.vishruth.linq.ui.settings.SettingsEvent
import com.vishruth.linq.ui.settings.SettingsViewModel
import com.vishruth.linq.core.Clock
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class AppearanceSettingsTest {
    private val transparency = MutableStateFlow(false)
    private val motion = MutableStateFlow(false)

    @BeforeTest
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(withAppearance: Boolean = true) = SettingsViewModel(
        pairing = null,
        clipboard = object : com.vishruth.linq.platform.ClipboardManager {
            override fun copyText(text: String) = true
        },
        clock = Clock { 0L },
        appearance = if (withAppearance) {
            AppearanceDependencies(
                reduceTransparency = transparency,
                saveReduceTransparency = { transparency.value = it },
                reduceMotion = motion,
                saveReduceMotion = { motion.value = it },
            )
        } else {
            null
        },
    )

    @Test
    fun theSectionIsAbsentWithoutDependenciesAndShowsBothSwitchesOffByDefault() = runTest {
        assertNull(viewModel(withAppearance = false).uiState.value.appearance)
        assertEquals(AppearanceSettingsState(false, false), viewModel().uiState.value.appearance)
    }

    @Test
    fun theSwitchesAreSavedAndShownAsLiveState() = runTest {
        val vm = viewModel()
        vm.onEvent(SettingsEvent.ReduceTransparencyChanged(true))
        assertEquals(AppearanceSettingsState(reduceTransparency = true, reduceMotion = false), vm.uiState.value.appearance)
        vm.onEvent(SettingsEvent.ReduceMotionChanged(true))
        assertEquals(AppearanceSettingsState(true, true), vm.uiState.value.appearance)
        motion.value = false
        assertEquals(AppearanceSettingsState(true, false), vm.uiState.value.appearance)
    }

    @Test
    fun theSystemDefaultOfReduceMotionShowsInTheSwitch() = runTest {
        motion.value = true
        assertEquals(true, viewModel().uiState.value.appearance?.reduceMotion)
    }
}
