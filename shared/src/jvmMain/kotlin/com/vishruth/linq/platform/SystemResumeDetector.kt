package com.vishruth.linq.platform

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * Notices that the laptop slept (or the process was suspended) without any native hook: it ticks every
 * [tickMillis] and emits on [resumes] when, since the previous tick, the wall clock moved more than
 * [thresholdMillis] further than the monotonic clock, or more than [thresholdMillis] beyond the expected tick
 * (on Windows the monotonic clock can keep counting during sleep, so the late tick is the reliable signal).
 */
class SystemResumeDetector(
    private val wallClock: Clock,
    private val monotonicMillis: () -> Long,
    private val scope: CoroutineScope,
    private val tickMillis: Long = TICK_MILLIS,
    private val thresholdMillis: Long = THRESHOLD_MILLIS,
) : AppService {
    private val mutableResumes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val resumes: SharedFlow<Unit> = mutableResumes.asSharedFlow()

    private var lastWall = wallClock.nowMillis()
    private var lastMonotonic = monotonicMillis()
    private var job: Job? = null

    override suspend fun start() {
        if (job != null) return
        reset()
        job = scope.launch {
            while (true) {
                delay(tickMillis)
                if (check()) mutableResumes.tryEmit(Unit)
            }
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
    }

    /** Takes a new reading. True when the time since the last reading looks like a sleep. */
    fun check(): Boolean {
        val wall = wallClock.nowMillis()
        val monotonic = monotonicMillis()
        val wallDelta = wall - lastWall
        val monotonicDelta = monotonic - lastMonotonic
        lastWall = wall
        lastMonotonic = monotonic
        return wallDelta - monotonicDelta > thresholdMillis || wallDelta - tickMillis > thresholdMillis
    }

    private fun reset() {
        lastWall = wallClock.nowMillis()
        lastMonotonic = monotonicMillis()
    }

    companion object {
        const val TICK_MILLIS = 5_000L
        const val THRESHOLD_MILLIS = 30_000L
    }
}
