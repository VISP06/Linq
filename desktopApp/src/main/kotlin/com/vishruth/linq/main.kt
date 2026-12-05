package com.vishruth.linq

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.vishruth.linq.app.DesktopAppContainer
import com.vishruth.linq.ui.App
import java.awt.Dimension

private const val MIN_WINDOW_WIDTH = 420
private const val MIN_WINDOW_HEIGHT = 600

fun main() {
    val container = DesktopAppContainer.create(debugTools = System.getProperty("linq.debug") == "true")
    container.start()
    application {
        val windowState = rememberWindowState(size = DpSize(520.dp, 760.dp))
        Window(
            onCloseRequest = {
                container.close()
                exitApplication()
            },
            state = windowState,
            title = "Linq",
        ) {
            LaunchedEffect(window) {
                window.minimumSize = Dimension(MIN_WINDOW_WIDTH, MIN_WINDOW_HEIGHT)
            }
            App(container)
        }
    }
}
