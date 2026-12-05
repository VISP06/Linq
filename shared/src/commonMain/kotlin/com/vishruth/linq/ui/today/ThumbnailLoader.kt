package com.vishruth.linq.ui.today

import androidx.compose.ui.graphics.ImageBitmap
import com.vishruth.linq.core.AppDispatchers
import com.vishruth.linq.core.getOrNull
import com.vishruth.linq.core.appResultOf
import com.vishruth.linq.data.FileStore
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/**
 * Loads image thumbnails off the main thread and keeps the most recent ones in memory.
 * Call [load] from the main thread only, because the cache is not synchronized.
 */
class ThumbnailLoader(
    private val fileStore: FileStore,
    private val dispatchers: AppDispatchers,
) {
    private val cache = LinkedHashMap<String, ImageBitmap>()

    /** Returns the thumbnail for the stored file at [path], or null if it is missing or not a readable image. */
    suspend fun load(path: String): ImageBitmap? {
        cache[path]?.let { return it }
        val bitmap = withContext(dispatchers.default) {
            appResultOf { fileStore.thumbnailFor(path)?.decodeToImageBitmap() }.getOrNull()
        } ?: return null
        cache[path] = bitmap
        if (cache.size > MAX_CACHED) cache.remove(cache.keys.first())
        return bitmap
    }

    private companion object {
        const val MAX_CACHED = 64
    }
}
