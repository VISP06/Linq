package com.vishruth.linq.platform

import com.vishruth.linq.model.Item

sealed interface SaveResult {
    /** [location] is shown to the user, for example a folder path or "Pictures/Linq"; [fileName] the saved name. */
    data class Saved(val location: String, val fileName: String? = null) : SaveResult

    data object Cancelled : SaveResult

    /** Android 7 to 9: the storage permission was refused. */
    data object PermissionDenied : SaveResult

    /** Desktop: the operating system refused to write in the chosen folder. */
    data object AccessDenied : SaveResult

    /** The target has less free space than the file plus a 50 MB margin. */
    data object NoSpace : SaveResult

    data object Failed : SaveResult
}

/** Saves a copy of a stored file outside the app (a save dialog on desktop, Pictures or Downloads on Android). */
fun interface FileSaver {
    suspend fun save(item: Item): SaveResult
}
