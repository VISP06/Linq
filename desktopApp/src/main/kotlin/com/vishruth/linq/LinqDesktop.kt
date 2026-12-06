package com.vishruth.linq

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberWindowState
import com.vishruth.linq.app.DesktopAppGraph
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.platform.CaptureState
import com.vishruth.linq.platform.ClipboardCaptureControl
import com.vishruth.linq.ui.App
import com.vishruth.linq.ui.FileDropArea
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.BackdropBase
import java.awt.Dimension
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

private const val MIN_WINDOW_WIDTH = 420
private const val MIN_WINDOW_HEIGHT = 600
private val DEFAULT_WINDOW_SIZE = DpSize(520.dp, 760.dp)

/**
 * The desktop app (outside any window, so state is collected with `collectAsState`; there is no lifecycle owner
 * at this level): one window that hides to the tray when closed, and a tray icon with Open, Pause/Resume
 * capture and Quit. Each emission of [showRequests] (a second launch) shows and focuses the window. Files can be
 * dropped on the window, and Ctrl+V of copied files (or a picture) adds them.
 */
@Composable
fun ApplicationScope.LinqDesktop(
    graph: DesktopAppGraph,
    capture: ClipboardCaptureControl,
    startHidden: Boolean,
    showRequests: Flow<Unit>,
    onQuit: () -> Unit,
) {
    val container = graph.container
    val trayAvailable = remember { isTraySupported }
    var windowVisible by remember { mutableStateOf(!startHidden || !trayAvailable) }
    var focusRequests by remember { mutableIntStateOf(0) }
    val windowState = rememberWindowState(size = DEFAULT_WINDOW_SIZE)
    val captureState by capture.state.collectAsState()
    val connection by container.connection.state.collectAsState()
    val backRequests = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST) }

    val show: () -> Unit = {
        windowVisible = true
        windowState.isMinimized = false
        focusRequests += 1
    }
    LaunchedEffect(showRequests) { showRequests.collect { show() } }

    if (trayAvailable) {
        Tray(
            icon = remember { AppIcons.tray() },
            tooltip = Strings.trayTooltip(trayStatus(connection, captureState)),
            onAction = show,
            menu = {
                Item(Strings.TRAY_OPEN, onClick = show)
                Item(
                    text = if (captureState == CaptureState.PAUSED) Strings.TRAY_RESUME else Strings.TRAY_PAUSE,
                    enabled = captureState != CaptureState.DISABLED,
                    onClick = { capture.setPaused(captureState != CaptureState.PAUSED) },
                )
                Separator()
                Item(Strings.TRAY_QUIT, onClick = onQuit)
            },
        )
    }

    Window(
        onCloseRequest = { if (trayAvailable) windowVisible = false else onQuit() },
        visible = windowVisible,
        state = windowState,
        title = Strings.APP_NAME,
        icon = remember { AppIcons.window() },
        onPreviewKeyEvent = { event ->
            val keyDown = event.type == KeyEventType.KeyDown
            // Esc goes back from History/Settings wherever the focus is; it is not consumed, so an open dialog closes too.
            if (keyDown && event.key == Key.Escape) backRequests.tryEmit(Unit)
            val isPaste = keyDown && event.key == Key.V && event.isCtrlPressed && !event.isAltPressed
            isPaste && graph.importer.pasteFromClipboard()
        },
    ) {
        LaunchedEffect(window) {
            window.minimumSize = Dimension(MIN_WINDOW_WIDTH, MIN_WINDOW_HEIGHT)
            window.background = java.awt.Color(BackdropBase.toArgb())
            graph.window.frame = window
        }
        LaunchedEffect(focusRequests) {
            if (focusRequests > 0) {
                window.toFront()
                window.requestFocus()
            }
        }
        FileDropArea(onFilesDropped = graph.importer::importPaths) { App(container, backRequests = backRequests) }
    }
}

private fun trayStatus(connection: ConnectionState, capture: CaptureState): String = when {
    capture == CaptureState.PAUSED -> Strings.CAPTURE_PAUSED
    connection == ConnectionState.CONNECTED -> Strings.TRAY_PHONE_CONNECTED
    connection == ConnectionState.OFFLINE -> Strings.TRAY_SERVER_OFFLINE
    else -> Strings.WAITING_FOR_PHONE
}
