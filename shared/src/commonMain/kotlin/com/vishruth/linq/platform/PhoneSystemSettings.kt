package com.vishruth.linq.platform

/** Phone system screens and state that the Settings screen links to. */
interface PhoneSystemSettings {
    /** Whether this app may post notifications right now (permission granted and not blocked). */
    fun notificationsEnabled(): Boolean

    /** Opens this app's notification settings. */
    fun openNotificationSettings()

    /** Opens the system list where the user can exempt apps from battery optimization. */
    fun openBatteryOptimizationSettings()
}
