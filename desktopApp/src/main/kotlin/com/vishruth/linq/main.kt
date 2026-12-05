package com.vishruth.linq

import androidx.compose.ui.window.application
import com.vishruth.linq.app.DesktopAppContainer
import com.vishruth.linq.app.InstanceRole
import com.vishruth.linq.app.SingleInstanceGuard
import com.vishruth.linq.core.CompositeLogger
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.RotatingFileLogger
import com.vishruth.linq.core.error
import com.vishruth.linq.core.info
import com.vishruth.linq.core.warn
import com.vishruth.linq.data.DesktopData
import kotlin.system.exitProcess
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/** Start with only the tray icon, no window (used by "Start with Windows"). */
private const val ARG_MINIMIZED = "--minimized"
private const val TAG = "Main"

/** Set only by the Gradle `run` task: packaged builds never have the debug menu or sample data. */
private const val DEBUG_PROPERTY = "linq.debug"

fun main(args: Array<String>) {
    val fileLogger = RotatingFileLogger(DesktopData.logsDir())
    val logger = CompositeLogger(ConsoleLogger, fileLogger)
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        logger.error(TAG, "Uncaught exception in thread ${thread.name}", throwable)
    }

    val showRequests = Channel<Unit>(Channel.CONFLATED)
    val guard = SingleInstanceGuard(onShowRequested = { showRequests.trySend(Unit) })
    when (guard.acquire()) {
        InstanceRole.SECONDARY -> {
            logger.info(TAG, "Linq is already running, asked it to show its window")
            fileLogger.close()
            exitProcess(0)
        }
        InstanceRole.GUARD_UNAVAILABLE -> logger.warn(
            TAG,
            "Port ${SingleInstanceGuard.DEFAULT_PORT} is used by another program, running without the single-instance guard",
        )
        InstanceRole.PRIMARY -> Unit
    }

    val debugTools = System.getProperty(DEBUG_PROPERTY) == "true"
    logger.info(TAG, "Starting Linq ${Constants.APP_VERSION}${if (debugTools) " with debug tools" else ""}")
    val graph = DesktopAppContainer.create(debugTools = debugTools, logger = logger)
    val container = graph.container
    val capture = requireNotNull(container.clipboardCapture) { "the desktop container has a clipboard watcher" }
    container.start()

    application(exitProcessOnExit = false) {
        LinqDesktop(
            graph = graph,
            capture = capture,
            startHidden = ARG_MINIMIZED in args,
            showRequests = showRequests.receiveAsFlow(),
            onQuit = ::exitApplication,
        )
    }

    // Quit: stop the watcher and the server, close the database, free the guard port, then end the JVM.
    container.close()
    guard.release()
    logger.info(TAG, "Shut down")
    fileLogger.close()
    exitProcess(0)
}