package com.vishruth.linq.platform

import com.vishruth.linq.model.Item

sealed interface SaveResult {
    /** [location] is shown to the user, for example a folder path or "Pictures/Linq". */
    data class Saved(val location: String) : SaveResult

    data object Cancelled : SaveResult

    /** Android 7 to 9: the storage permission was refused. */
    data object PermissionDenied : SaveResult

    data object Failed : SaveResult
}

/** Saves a copy of a stored file outside the app (a save dialog on desktop, the gallery on Android). */
fun interface FileSaver {
    suspend fun save(item: Item): SaveResult
}
