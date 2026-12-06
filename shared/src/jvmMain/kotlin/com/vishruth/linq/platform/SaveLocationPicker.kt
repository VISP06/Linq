package com.vishruth.linq.platform

import java.io.File

/** What the save dialog offers: the suggested file name and its type list (the file's own type first). */
data class SaveRequest(val suggestedName: String, val filters: List<DialogFilter>)

/** Asks the user where to save a file. Returns the chosen file, or null when cancelled. Blocks the calling thread. */
fun interface SaveLocationPicker {
    fun pick(request: SaveRequest): File?
}