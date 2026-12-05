package com.vishruth.linq.platform

import com.vishruth.linq.app.AppService
import com.vishruth.linq.core.Logger
import com.vishruth.linq.core.info
import com.vishruth.linq.net.ServerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * After a resume from sleep: announce the laptop again ([reannounce]), make sure the server still answers on its
 * own port ([serverAnswers], a short `/health` call) and restart it if not, and take a fresh clipboard baseline
 * ([rebaselineClipboard]) so whatever is on the clipboard after waking up is not captured as new.
 */
class ResumeHandler(
    private val resumes: Flow<Unit>,
    private val serverState: StateFlow<ServerState>,
    private val serverAnswers: suspend (port: Int) -> Boolean,
    private val restartServer: suspend () -> Unit,
    private val reannounce: () -> Unit,
    private val rebaselineClipboard: () -> Unit,
    private val scope: CoroutineScope,
    private val logger: Logger,
) : AppService {
    private var job: Job? = null

    override suspend fun start() {
        if (job != null) return
        job = scope.launch { resumes.collect { onResume() } }
    }

    override fun stop() {
        job?.cancel()
        job = null
    }

    internal suspend fun onResume() {
        logger.info(TAG, "Resumed from sleep")
        rebaselineClipboard()
        val port = (serverState.value as? ServerState.Running)?.port
        if (port == null || !serverAnswers(port)) {
            logger.info(TAG, "Server does not answer after resume, restarting it")
            restartServer()
        }
        reannounce()
    }

    private companion object {
        const val TAG = "Resume"
    }
}
