package com.vishruth.linq.debug

import com.vishruth.linq.core.AppError
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.data.FileStore
import com.vishruth.linq.data.ItemRepository
import com.vishruth.linq.data.StoredFile
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import kotlin.uuid.Uuid
import kotlinx.io.Buffer

/**
 * Debug-only helper that fills the feed with one item of every kind. Sample items are `localOnly`, so they
 * never get a sequence number and are never sent to the other device.
 */
class SampleData(
    private val repository: ItemRepository,
    private val fileStore: FileStore,
    private val clock: Clock,
    private val newId: () -> String = { Uuid.random().toString() },
) {
    /** Adds a text, link, long text, image and file item. Returns the number of items added. */
    suspend fun addSamples(): AppResult<Int> {
        val now = clock.nowMillis()
        val image = saveImage() ?: return AppResult.Failure(AppError("Could not store the sample image"))
        val file = saveFile() ?: return AppResult.Failure(AppError("Could not store the sample file"))
        val items = listOf(
            textItem(now, DeviceSource.PHONE, ItemType.TEXT, "Meeting notes: ship the sample build on Friday."),
            textItem(now - STEP_MILLIS, DeviceSource.LAPTOP, ItemType.LINK, "https://kotlinlang.org/docs/multiplatform.html"),
            textItem(now - 2 * STEP_MILLIS, DeviceSource.PHONE, ItemType.TEXT, LONG_TEXT),
            image.copy(createdAt = now - 3 * STEP_MILLIS, source = DeviceSource.LAPTOP),
            file.copy(createdAt = now - 4 * STEP_MILLIS, source = DeviceSource.PHONE),
        )
        return AppResult.Success(items.count { repository.insert(it) })
    }

    private suspend fun saveImage(): Item? {
        val id = newId()
        val png = PngEncoder.encodeRgb(IMAGE_WIDTH, IMAGE_HEIGHT) { x, y ->
            val r = x * 255 / (IMAGE_WIDTH - 1)
            val g = y * 255 / (IMAGE_HEIGHT - 1)
            (r shl 16) or (g shl 8) or (255 - r)
        }
        val stored = save(id, "Sample gradient.png", "image/png", png) ?: return null
        return fileItem(id, ItemType.IMAGE, "Sample gradient.png", "image/png", stored)
    }

    private suspend fun saveFile(): Item? {
        val id = newId()
        val bytes = "%PDF-1.4\n% Linq sample file\n".encodeToByteArray()
        val stored = save(id, "Quarterly report.pdf", "application/pdf", bytes) ?: return null
        return fileItem(id, ItemType.FILE, "Quarterly report.pdf", "application/pdf", stored)
    }

    private suspend fun save(id: String, name: String, mimeType: String, bytes: ByteArray): StoredFile? {
        val source = Buffer().apply { write(bytes) }
        return (fileStore.save(id, name, mimeType, source) as? AppResult.Success)?.value
    }

    private fun textItem(createdAt: Long, source: DeviceSource, type: ItemType, text: String) = Item(
        id = newId(),
        createdAt = createdAt,
        source = source,
        type = type,
        text = text,
        syncStatus = SyncStatus.SYNCED,
        localOnly = true,
    )

    private fun fileItem(id: String, type: ItemType, name: String, mimeType: String, stored: StoredFile) = Item(
        id = id,
        createdAt = 0L,
        source = DeviceSource.PHONE,
        type = type,
        fileName = name,
        mimeType = mimeType,
        sizeBytes = stored.sizeBytes,
        localPath = stored.relativePath,
        fileStatus = FileStatus.READY,
        syncStatus = SyncStatus.SYNCED,
        localOnly = true,
    )

    private companion object {
        const val STEP_MILLIS = 70_000L
        const val IMAGE_WIDTH = 320
        const val IMAGE_HEIGHT = 200
        val LONG_TEXT = (1..14).joinToString("\n") { "Line $it: the quick brown fox jumps over the lazy dog." }
    }
}
