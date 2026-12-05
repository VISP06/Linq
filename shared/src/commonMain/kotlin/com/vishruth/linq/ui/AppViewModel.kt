package com.vishruth.linq.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vishruth.linq.app.AppRole
import com.vishruth.linq.data.PairingState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * Holds which screen is showing. The Today screen is the root, every other screen goes back to it.
 * For the phone role, an unpaired phone always sees the pairing screen (the laptop role never does).
 * [notice] is a one-time message for the Today screen, for example "Paired with ...".
 */
class AppViewModel(
    role: AppRole,
    pairingState: Flow<PairingState>?,
) : ViewModel() {
    private val selected = MutableStateFlow<Screen>(Screen.Today)
    private val mutableNotice = MutableStateFlow<String?>(null)

    private val paired: Flow<Boolean> =
        if (role == AppRole.PHONE && pairingState != null) pairingState.map { it is PairingState.Paired } else flowOf(true)

    val screen: StateFlow<Screen> = combine(selected, paired) { chosen, isPaired ->
        if (isPaired) chosen else Screen.Pairing
    }.stateIn(viewModelScope, SharingStarted.Eagerly, if (role == AppRole.PHONE) Screen.Starting else Screen.Today)

    val notice: StateFlow<String?> = mutableNotice.asStateFlow()

    fun openScreen(target: Screen) {
        if (target == Screen.Today || target == Screen.History || target == Screen.Settings) selected.value = target
    }

    fun back() {
        selected.value = Screen.Today
    }

    /** Called when pairing succeeded: show Today with a message. */
    fun onPaired(message: String) {
        selected.value = Screen.Today
        mutableNotice.value = message
    }

    fun noticeShown() {
        mutableNotice.value = null
    }
}
