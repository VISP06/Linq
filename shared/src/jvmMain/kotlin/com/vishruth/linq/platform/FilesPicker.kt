package com.vishruth.linq.platform

import java.io.File

/** Picks files to add, several at once. Empty when cancelled. Blocks the calling thread (never the AWT event thread). */
fun interface FilesPicker {
    fun pick(): List<File>
}
