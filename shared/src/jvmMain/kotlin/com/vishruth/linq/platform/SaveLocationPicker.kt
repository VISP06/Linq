package com.vishruth.linq.platform

import java.io.File

/** Asks the user where to save a file. Returns the chosen file, or null when cancelled. Blocks the calling thread. */
fun interface SaveLocationPicker {
    fun pick(suggestedName: String): File?
}
