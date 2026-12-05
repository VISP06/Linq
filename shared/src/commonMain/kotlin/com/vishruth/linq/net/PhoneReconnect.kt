package com.vishruth.linq.net

import kotlinx.coroutines.flow.StateFlow

/** Phone only: what Settings shows and triggers about reconnecting to the laptop (implemented by the sync engine). */
interface PhoneReconnect {
    /** Why the phone is not connected, or null. */
    val lastError: StateFlow<ConnectionError?>

    /** Looks for the laptop again now (saved address, port scan, discovery). */
    fun findLaptopNow()
}
