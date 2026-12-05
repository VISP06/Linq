package com.vishruth.linq.platform

import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.net.ServerState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ResumeTest {
    private var wall = 1_000_000L
    private var monotonic = 50_000L

    @Test
    fun aWallClockJumpOrALateTickIsAResume() = runTest {
        val detector = SystemResumeDetector(Clock { wall }, { monotonic }, backgroundScope)
        // A normal tick.
        wall += 5_000
        monotonic += 5_000
        assertFalse(detector.check())
        // Slightly late or slow ticks are not a sleep.
        wall += 20_000
        monotonic += 20_000
        assertFalse(detector.check())
        // Sleep where the monotonic clock stops: wall +2 min, monotonic +5 s.
        wall += 120_000
        monotonic += 5_000
        assertTrue(detector.check())
        // Sleep where the monotonic clock keeps counting: the tick is 2 min late.
        wall += 120_000
        monotonic += 120_000
        assertTrue(detector.check())
        // Back to normal.
        wall += 5_000
        monotonic += 5_000
        assertFalse(detector.check())
    }

    @Test
    fun theDetectorEmitsFromItsTickLoop() = runTest {
        val detector = SystemResumeDetector(Clock { wall }, { monotonic }, backgroundScope)
        val seen = mutableListOf<Unit>()
        backgroundScope.launch { detector.resumes.collect { seen += it } }
        detector.start()
        runCurrent()
        // The virtual tick passes 5 s, but the wall clock says 3 minutes went by.
        wall += 180_000
        monotonic += 5_000
        advanceTimeBy(5_001)
        assertEquals(1, seen.size)
        wall += 5_000
        monotonic += 5_000
        advanceTimeBy(5_000)
        assertEquals(1, seen.size)
        detector.stop()
    }

    @Test
    fun onResumeRebaselinesRestartsADeadServerAndReannounces() = runTest {
        val calls = mutableListOf<String>()
        var answers = true
        val state = MutableStateFlow<ServerState>(ServerState.Running(48721))
        val handler = ResumeHandler(
            resumes = MutableSharedFlow(),
            serverState = state,
            serverAnswers = { port ->
                calls += "health $port"
                answers
            },
            restartServer = { calls += "restart" },
            reannounce = { calls += "announce" },
            rebaselineClipboard = { calls += "baseline" },
            scope = backgroundScope,
            logger = ConsoleLogger,
        )
        handler.onResume()
        assertEquals(listOf("baseline", "health 48721", "announce"), calls)
        calls.clear()
        answers = false
        handler.onResume()
        assertEquals(listOf("baseline", "health 48721", "restart", "announce"), calls)
        calls.clear()
        state.value = ServerState.Stopped
        handler.onResume()
        assertEquals(listOf("baseline", "restart", "announce"), calls)
    }
}
