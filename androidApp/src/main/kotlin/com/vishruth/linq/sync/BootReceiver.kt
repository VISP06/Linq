package com.vishruth.linq.sync

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.vishruth.linq.LinqApplication
import com.vishruth.linq.data.PairingState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Starts the sync service after boot when the phone is paired and "Start when phone boots" is on.
 * `specialUse` services may be started from BOOT_COMPLETED (Android 15 only blocks dataSync, camera,
 * mediaPlayback, phoneCall, mediaProjection and microphone).
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val app = context.applicationContext as LinqApplication
        val container = app.graph.container
        val pending = goAsync()
        container.scope.launch {
            try {
                val paired = container.phonePairing?.pairingState?.first() is PairingState.Paired
                if (paired && container.settings.startOnBoot.first()) app.serviceController.startService()
            } finally {
                pending.finish()
            }
        }
    }
}
