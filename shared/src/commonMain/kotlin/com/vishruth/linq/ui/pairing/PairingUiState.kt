package com.vishruth.linq.ui.pairing

import com.vishruth.linq.core.Constants
import com.vishruth.linq.net.client.AddressError
import com.vishruth.linq.net.client.ApiError
import com.vishruth.linq.net.discovery.DiscoveredServer

/** Result of "Test connection". */
sealed interface TestResult {
    data class Found(val deviceName: String) : TestResult

    data class Failed(val error: ApiError) : TestResult
}

/**
 * [addressError] is only set once the user typed something that is not valid.
 * [lockedSecondsLeft] > 0 while pairing is locked on the laptop; Pair is disabled until it reaches 0.
 */
data class PairingUiState(
    val host: String = "",
    val port: String = Constants.DEFAULT_PORT.toString(),
    val pin: String = "",
    val addressError: AddressError? = null,
    val isTesting: Boolean = false,
    val isPairing: Boolean = false,
    val testResult: TestResult? = null,
    val error: ApiError? = null,
    val lockedSecondsLeft: Int = 0,
    val showRevokedNotice: Boolean = false,
    val showEmulatorShortcut: Boolean = false,
    val canTest: Boolean = false,
    val canPair: Boolean = false,
    /** True when this platform can look for laptops (Android); the section is hidden otherwise. */
    val discoveryAvailable: Boolean = false,
    val discovered: List<DiscoveredServer> = emptyList(),
)
