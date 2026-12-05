package com.vishruth.linq.ui.today

import androidx.compose.ui.graphics.ImageBitmap
import com.vishruth.linq.core.AppDispatchers
import com.vishruth.linq.core.appResultOf
import com.vishruth.linq.core.getOrNull
import com.vishruth.linq.data.FileStore
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/** A decoded thumbnail plus the original image's size (read from its header). */
data class LoadedThumbnail(val bitmap: ImageBitmap, val width: Int?, val height: Int?)

/**
 * Loads the cached thumbnail files off the main thread and keeps the most recent decoded ones in memory. Full-size
 * images are never decoded here; the preview uses a separate down-sampled copy.
 * Call [load] from the main thread only, because the cache is not synchronized.
 */
class ThumbnailLoader(
    private val fileStore: FileStore,
    private val dispatchers: AppDispatchers,
) {
    private val cache = LinkedHashMap<String, LoadedThumbnail>()

    /** Returns the thumbnail for the stored file at [path], or null if it is missing or not a readable image. */
    suspend fun load(path: String): LoadedThumbnail? {
        cache.remove(path)?.let {
            cache[path] = it
            return it
        }
        val loaded = withContext(dispatchers.default) {
            appResultOf {
                val bitmap = fileStore.thumbnailFor(path)?.decodeToImageBitmap() ?: return@appResultOf null
                val info = fileStore.imageInfo(path)
                LoadedThumbnail(bitmap, info?.width, info?.height)
            }.getOrNull()
        } ?: return null
        cache[path] = loaded
        if (cache.size > MAX_CACHED) cache.remove(cache.keys.first())
        return loaded
    }

    /** A down-sampled (at most 2048 px) copy for the preview dialog. Not cached. */
    suspend fun loadPreview(path: String): ImageBitmap? = withContext(dispatchers.default) {
        appResultOf { fileStore.previewFor(path)?.decodeToImageBitmap() }.getOrNull()
    }

    private companion object {
        const val MAX_CACHED = 64
    }
}
