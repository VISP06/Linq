package com.vishruth.linq.platform

import kotlinx.coroutines.flow.Flow

/**
 * Desktop only: adds local files to Linq (the Add files button, drag and drop, Ctrl+V). Every call returns at once;
 * the copying runs in the background and each skipped file is reported on [notices].
 */
interface FileImporter {
    /** Short messages for the user, for example "Folders are not supported". */
    val notices: Flow<String>

    /** Opens the system file picker (multi-select) and imports the chosen files. */
    fun pickFiles()

    /** Imports the files at these absolute paths. */
    fun importPaths(paths: List<String>)
}
