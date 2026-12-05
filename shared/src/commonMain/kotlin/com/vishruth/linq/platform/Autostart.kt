package com.vishruth.linq.platform

/** Desktop only: start the app (minimized to the tray) when the user signs in. */
interface Autostart {
    /** Null when autostart can be used; otherwise a short reason shown next to the disabled switch. */
    val unavailableReason: String?

    suspend fun isEnabled(): Boolean

    /** Creates or removes the startup entry. Returns false when that failed. */
    suspend fun setEnabled(enabled: Boolean): Boolean
}
