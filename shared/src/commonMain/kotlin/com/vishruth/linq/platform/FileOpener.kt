package com.vishruth.linq.platform

import com.vishruth.linq.model.Item

sealed interface OpenResult {
    data object Opened : OpenResult

    /** No installed app handles this type. */
    data object NoApp : OpenResult

    /** The file type can run code ([com.vishruth.linq.model.isRiskyForOpen]), so Linq never opens it. */
    data object Blocked : OpenResult

    data object Failed : OpenResult
}

/** Opens a stored file in the default app for its type. */
fun interface FileOpener {
    suspend fun open(item: Item): OpenResult
}
