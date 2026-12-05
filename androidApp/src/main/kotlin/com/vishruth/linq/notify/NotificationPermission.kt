package com.vishruth.linq.notify

import android.Manifest
import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** True when notifications may be posted: always below Android 13, otherwise only with POST_NOTIFICATIONS. */
fun Context.canPostNotifications(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

/**
 * Posts [notification] if allowed. The permission can be revoked at any moment, so a [SecurityException] is
 * treated as "not allowed". Returns whether it was posted.
 */
fun NotificationManagerCompat.notifyIfAllowed(context: Context, id: Int, notification: Notification): Boolean {
    if (!context.canPostNotifications()) return false
    return try {
        notify(id, notification)
        true
    } catch (_: SecurityException) {
        false
    }
}
