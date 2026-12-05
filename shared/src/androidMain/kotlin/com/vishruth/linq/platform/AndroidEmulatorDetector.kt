package com.vishruth.linq.platform

import android.os.Build

/** Heuristic emulator check based on the usual build properties of Google and Genymotion emulators. */
class AndroidEmulatorDetector : EmulatorDetector {
    override fun isEmulator(): Boolean {
        val fingerprint = Build.FINGERPRINT.orEmpty()
        val product = Build.PRODUCT.orEmpty()
        val model = Build.MODEL.orEmpty()
        val hardware = Build.HARDWARE.orEmpty()
        return fingerprint.startsWith("generic") ||
            fingerprint.contains("emulator") ||
            fingerprint.contains("sdk_gphone") ||
            product.startsWith("sdk") ||
            product.contains("emulator") ||
            product.contains("simulator") ||
            model.contains("Emulator") ||
            model.contains("Android SDK built for") ||
            hardware == "goldfish" ||
            hardware == "ranchu" ||
            Build.MANUFACTURER.orEmpty().contains("Genymotion")
    }
}
