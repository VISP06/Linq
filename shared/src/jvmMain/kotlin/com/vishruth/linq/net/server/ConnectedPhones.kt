package com.vishruth.linq.net.server

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * Counts open WebSocket sessions per paired device (a device is online while it has at least one), and tells
 * the sessions of an unpaired device to close.
 */
class ConnectedPhones {
    private val sessions = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val mutableIds = MutableStateFlow<Set<String>>(emptySet())
    private val mutableRevoked = MutableSharedFlow<String>(extraBufferCapacity = REVOKE_BUFFER)

    val ids: StateFlow<Set<String>> = mutableIds

    /** Device ids whose sessions must close because the device was unpaired. */
    val revoked: SharedFlow<String> = mutableRevoked

    fun revoke(deviceId: String) {
        mutableRevoked.tryEmit(deviceId)
    }

    fun opened(deviceId: String) {
        sessions.update { it + (deviceId to (it[deviceId] ?: 0) + 1) }
        mutableIds.value = sessions.value.keys
    }

    fun closed(deviceId: String) {
        sessions.update { current ->
            val left = (current[deviceId] ?: 0) - 1
            if (left > 0) current + (deviceId to left) else current - deviceId
        }
        mutableIds.value = sessions.value.keys
    }

    private companion object {
        const val REVOKE_BUFFER = 16
    }
}