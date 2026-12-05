package com.vishruth.linq.sync

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.data.PairingRepository
import com.vishruth.linq.data.PairingState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Starts [SyncService] while the phone is paired and stops it on unpair.
 *
 * Android 12+ forbids starting a foreground service from the background, so the service is only started when
 * a Linq activity is visible ([isVisible]), when the user pairs, or from the boot receiver (an allowed exemption).
 * A refused start is logged and retried the next time an activity becomes visible.
 */
class SyncServiceController(
    private val context: Context,
    private val pairing: PairingRepository,
    private val isVisible: StateFlow<Boolean>,
    private val scope: CoroutineScope,
    private val logger: Logger,
) {
    @Volatile
    private var paired = false

    fun start() {
        scope.launch(Dispatchers.Main) {
            pairing.pairingState.map { it is PairingState.Paired }.distinctUntilChanged().collect { isPaired ->
                paired = isPaired
                when {
                    !isPaired -> context.stopService(intent())
                    isVisible.value -> ensureRunning()
                }
            }
        }
    }

    /** Starts the service if the phone is paired. Safe to call often. */
    fun ensureRunning() {
        if (paired) startService()
    }

    /** Starts the service without checking the cached pairing state. The caller has checked that it is paired. */
    fun startService() {
        try {
            ContextCompat.startForegroundService(context, intent())
        } catch (e: IllegalStateException) {
            // ForegroundServiceStartNotAllowedException (Android 12+) extends IllegalStateException.
            logger.info(TAG, "Sync service start not allowed now (${e::class.simpleName}), will retry when the app is visible")
        }
    }

    private fun intent() = Intent(context, SyncService::class.java)

    private companion object {
        const val TAG = "SyncService"
    }
}
