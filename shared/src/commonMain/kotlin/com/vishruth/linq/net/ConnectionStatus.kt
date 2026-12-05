package com.vishruth.linq.net

import com.vishruth.linq.model.ConnectionState
import kotlinx.coroutines.flow.StateFlow

/** The connection state shown in the top bar. M5's sync engine replaces the phone implementation. */
interface ConnectionStatus {
    val state: StateFlow<ConnectionState>

    /** Called by the UI when the app comes to the foreground (true) or leaves it (false). */
    fun setForeground(inForeground: Boolean)
}
