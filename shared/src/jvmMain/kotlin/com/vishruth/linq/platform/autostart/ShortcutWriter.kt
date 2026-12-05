package com.vishruth.linq.platform.autostart

import java.io.File
import java.io.IOException

/** Writes a Windows shortcut (`.lnk`). Throws [IOException] on failure. Blocks. */
fun interface ShortcutWriter {
    fun write(link: File, target: File, arguments: String)
}
