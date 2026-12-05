package com.vishruth.linq

import androidx.compose.ui.window.application
import com.vishruth.linq.app.DesktopAppContainer
import com.vishruth.linq.app.InstanceRole
import com.vishruth.linq.app.SingleInstanceGuard
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.info
import com.vishruth.linq.core.warn
import kotlin.system.exitProcess
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow

/** Start with only the tray icon, no window (used by autostart in M12). */
private const val ARG_MINIMIZED = "--minimized"
private const val TAG = "Main"

fun main(args: Array<String>) {
    val showRequests = Channel<Unit>(Channel.CONFLATED)
    val guard = SingleInstanceGuard(onShowRequested = { showRequests.trySend(Unit) })
    when (guard.acquire()) {
        InstanceRole.SECONDARY -> {
            ConsoleLogger.info(TAG, "Linq is already running, asked it to show its window")
            exitProcess(0)
        }
        InstanceRole.GUARD_UNAVAILABLE -> ConsoleLogger.warn(
            TAG,
            "Port ${SingleInstanceGuard.DEFAULT_PORT} is used by another program, running without the single-instance guard",
        )
        InstanceRole.PRIMARY -> Unit
    }

    val graph = DesktopAppContainer.create(debugTools = System.getProperty("linq.debug") == "true")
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
    ConsoleLogger.info(TAG, "Shut down")
    exitProcess(0)
}
