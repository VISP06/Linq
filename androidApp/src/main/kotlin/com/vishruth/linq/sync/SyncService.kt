package com.vishruth.linq.sync

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import com.vishruth.linq.LinqApplication
import com.vishruth.linq.MainActivity
import com.vishruth.linq.R
import com.vishruth.linq.core.info
import com.vishruth.linq.data.PairingState
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.notify.NotificationChannels
import com.vishruth.linq.notify.NotificationIds
import com.vishruth.linq.notify.notifyIfAllowed
import com.vishruth.linq.ui.Strings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground service (type `specialUse`) that keeps the process, and with it the app-owned sync engine, alive
 * while the phone is paired. It only shows the connection state; the engine itself lives in the container.
 */
class SyncService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as LinqApplication

    override fun onCreate() {
        super.onCreate()
        if (!enterForeground(buildNotification(Strings.SYNC_LOOKING))) return
        observe()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        scope.launch {
            app.graph.sync.start()
            app.graph.sync.kick()
        }
        val container = app.graph.container
        container.cleanup?.let { cleanup -> container.scope.launch { cleanup.runIfDue() } }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** Calls startForeground. Returns false (and stops) if Android refuses, for example after a background restart. */
    private fun enterForeground(notification: Notification): Boolean = try {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NotificationIds.SYNC_SERVICE, notification, type)
        true
    } catch (e: IllegalStateException) {
        app.logger.info(TAG, "Could not enter the foreground (${e::class.simpleName}), stopping")
        stopSelf()
        false
    }

    private fun observe() {
        val container = app.graph.container
        val pairing = requireNotNull(container.phonePairing) { "the phone container has a pairing repository" }
        val pendingCount = container.repository.observePending().map { it.size }.distinctUntilChanged()
        scope.launch {
            combine(app.graph.sync.state, pairing.pairingState, pendingCount) { state, pairingState, pending ->
                val info = (pairingState as? PairingState.Paired)?.info ?: return@combine null
                when (state) {
                    ConnectionState.CONNECTED -> Strings.connectedAt(info.peerName, info.host, info.port)
                    ConnectionState.SEARCHING -> Strings.SYNC_LOOKING
                    ConnectionState.OFFLINE, ConnectionState.QUEUED -> Strings.offlineWaiting(pending)
                }
            }.distinctUntilChanged().collect { text ->
                if (text == null) {
                    ServiceCompat.stopForeground(this@SyncService, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf()
                } else {
                    NotificationManagerCompat.from(this@SyncService)
                        .notifyIfAllowed(this@SyncService, NotificationIds.SYNC_SERVICE, buildNotification(text))
                }
            }
        }
    }

    private fun buildNotification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, NotificationChannels.SYNC)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(Strings.APP_NAME)
            .setContentText(text)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(open)
            .build()
    }

    private companion object {
        const val TAG = "SyncService"
    }
}
