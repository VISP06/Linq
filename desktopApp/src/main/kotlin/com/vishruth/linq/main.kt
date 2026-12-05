package com.vishruth.linq

import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import com.vishruth.linq.ui.App

fun main() = application {
    Window(
        onCloseRequest = ::exitApplication,
        title = "Linq",
    ) {
        App()
    }
}