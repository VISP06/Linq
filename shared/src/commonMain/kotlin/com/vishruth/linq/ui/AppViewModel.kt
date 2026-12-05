package com.vishruth.linq.ui

import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Holds which screen is showing. The Today screen is the root, every other screen goes back to it. */
class AppViewModel : ViewModel() {
    private val mutableScreen = MutableStateFlow<Screen>(Screen.Today)
    val screen: StateFlow<Screen> = mutableScreen.asStateFlow()

    fun openScreen(target: Screen) {
        mutableScreen.value = target
    }

    fun back() {
        mutableScreen.value = Screen.Today
    }
}
