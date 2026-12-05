package com.vishruth.linq.ui

import kotlin.test.Test
import kotlin.test.assertEquals

class AppViewModelTest {

    @Test
    fun startsOnTodayAndBackReturnsFromAnyScreen() {
        val vm = AppViewModel()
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
}
