package com.vishruth.linq.platform

/**
 * Write access to shared storage on Android 7 to 9 (`WRITE_EXTERNAL_STORAGE`, declared with `maxSdkVersion=28`).
 * Implemented by the app shell, which asks the user at runtime only when the permission is missing.
 */
fun interface StoragePermission {
    /** True when Linq may write to shared storage, asking the user first if needed. */
    suspend fun ensureGranted(): Boolean
}
