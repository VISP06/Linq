package com.vishruth.linq.platform

import kotlinx.coroutines.flow.StateFlow

/** Whether the desktop is announcing itself on the local network (mDNS). */
sealed interface AdvertiserState {
    /** Turned off in Settings, or the server is not running. */
    data object Off : AdvertiserState

    /** Announced on these local addresses. */
    data class Advertising(val addresses: List<String>) : AdvertiserState

    /** No address could be announced; [message] is a short reason for Settings (no secrets). */
    data class Failed(val message: String) : AdvertiserState
}

/** Desktop only: the mDNS announcement status for Settings. */
interface DiscoveryAdvertiser {
    val state: StateFlow<AdvertiserState>
}
