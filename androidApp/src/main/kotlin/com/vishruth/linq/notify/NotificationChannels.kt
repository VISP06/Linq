package com.vishruth.linq.notify

import android.content.Context
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationManagerCompat
import com.vishruth.linq.ui.Strings

/**
 * Two channels: the silent, LOW "Sync status" channel for the ongoing service notification, and the DEFAULT
 * "Incoming items" channel, which makes the usual sound and shows in the status bar but does not pop up over
 * other apps (HIGH would interrupt every time the laptop sends something).
 */
object NotificationChannels {
    const val SYNC = "sync_status"
    const val INCOMING = "incoming_items"

    fun create(context: Context) {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(SYNC, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName(Strings.CHANNEL_SYNC_NAME)
                .setDescription(Strings.CHANNEL_SYNC_DESCRIPTION)
                .setShowBadge(false)
                .setSound(null, null)
                .setVibrationEnabled(false)
                .build(),
        )
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(INCOMING, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(Strings.CHANNEL_INCOMING_NAME)
                .setDescription(Strings.CHANNEL_INCOMING_DESCRIPTION)
                .build(),
        )
    }
}
