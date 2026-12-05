package com.vishruth.linq.net

import com.vishruth.linq.model.ConnectionState
import kotlinx.coroutines.flow.StateFlow

/** The connection state shown in the top bar. On the phone this is the sync engine. */
interface ConnectionStatus {
    val state: StateFlow<ConnectionState>

    /** Called by the UI when the app comes to the foreground (true) or leaves it (false). */
    fun setForeground(inForeground: Boolean)

    /** Something changed locally (new item, app resumed, network back): sync now instead of waiting. */
    fun kick()
}
