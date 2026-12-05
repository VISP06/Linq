package com.vishruth.linq.net.client

import com.vishruth.linq.core.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** UPLOAD and DOWNLOAD are network transfers on the phone; IMPORT is a local file being added on the desktop. */
enum class TransferDirection { UPLOAD, DOWNLOAD, IMPORT }

data class TransferProgress(val direction: TransferDirection, val bytesDone: Long, val totalBytes: Long?) {
    /** 0..1, or null when the total is unknown. */
    val fraction: Float? get() = totalBytes?.takeIf { it > 0 }?.let { (bytesDone.toFloat() / it).coerceIn(0f, 1f) }
}

/**
 * Running file transfers (itemId -> progress) and the last permanent failure reason per item, for the UI.
 * Progress updates are throttled to one per [minIntervalMillis] per transfer.
 */
class TransferTracker(private val clock: Clock, private val minIntervalMillis: Long = MIN_INTERVAL_MILLIS) {
    private val mutableTransfers = MutableStateFlow<Map<String, TransferProgress>>(emptyMap())
    private val mutableFailures = MutableStateFlow<Map<String, String>>(emptyMap())
    private val lastUpdate = MutableStateFlow<Map<String, Long>>(emptyMap())

    val transfers: StateFlow<Map<String, TransferProgress>> = mutableTransfers.asStateFlow()

    /** itemId -> error code of the last permanent failure (for example `file_too_large`). */
    val failures: StateFlow<Map<String, String>> = mutableFailures.asStateFlow()

    fun start(itemId: String, direction: TransferDirection, totalBytes: Long?) {
        mutableFailures.update { it - itemId }
        lastUpdate.update { it + (itemId to clock.nowMillis()) }
        mutableTransfers.update { it + (itemId to TransferProgress(direction, 0, totalBytes)) }
    }

    fun progress(itemId: String, bytesDone: Long) {
        val now = clock.nowMillis()
        val last = lastUpdate.value[itemId] ?: return
        if (now - last < minIntervalMillis) return
        lastUpdate.update { it + (itemId to now) }
        mutableTransfers.update { current ->
            val progress = current[itemId] ?: return@update current
            current + (itemId to progress.copy(bytesDone = bytesDone))
        }
    }

    fun finish(itemId: String) {
        lastUpdate.update { it - itemId }
        mutableTransfers.update { it - itemId }
    }

    fun fail(itemId: String, reason: String) {
        mutableFailures.update { it + (itemId to reason) }
    }

    fun clearFailure(itemId: String) {
        mutableFailures.update { it - itemId }
    }

    companion object {
        const val MIN_INTERVAL_MILLIS = 100L
    }
}
