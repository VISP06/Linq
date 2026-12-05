package com.vishruth.linq.platform

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.model.Item

/** Puts a stored image on the system clipboard as an image (not as text). */
fun interface ImageClipboard {
    suspend fun copyImage(item: Item): AppResult<Unit>
}
