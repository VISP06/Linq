package com.vishruth.linq.platform

/** Tells whether the app runs on an Android emulator, which reaches the host computer at `10.0.2.2`. */
fun interface EmulatorDetector {
    fun isEmulator(): Boolean
}
