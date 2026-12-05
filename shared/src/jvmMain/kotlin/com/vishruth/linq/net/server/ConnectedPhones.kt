package com.vishruth.linq.net.server

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Counts open WebSocket sessions per paired device. A device is online while it has at least one. */
class ConnectedPhones {
    private val sessions = MutableStateFlow<Map<String, Int>>(emptyMap())
    private val mutableIds = MutableStateFlow<Set<String>>(emptySet())

    val ids: StateFlow<Set<String>> = mutableIds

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
}
