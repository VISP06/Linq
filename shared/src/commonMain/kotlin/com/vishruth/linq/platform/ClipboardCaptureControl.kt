package com.vishruth.linq.platform

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

enum class CaptureState {
    /** Watching the clipboard. */
    RUNNING,

    /** Paused at runtime (tray menu). */
    PAUSED,

    /** Turned off by the "Capture clipboard" setting. */
    DISABLED,
}

/** Desktop only: lets the UI and the tray see and pause the clipboard watcher. */
interface ClipboardCaptureControl {
    val state: StateFlow<CaptureState>

    /** Short messages for the user, for example "Image too large to send". */
    val notices: SharedFlow<String>

    fun setPaused(paused: Boolean)
}
