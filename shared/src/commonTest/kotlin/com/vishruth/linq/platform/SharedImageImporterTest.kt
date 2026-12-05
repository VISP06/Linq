package com.vishruth.linq.platform

import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.data.FakeItemRepository
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.platform.share.ImportSummary
import com.vishruth.linq.platform.share.SharedImageImporter
import com.vishruth.linq.platform.share.SharedImageInput
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer
import kotlinx.io.IOException
import kotlinx.io.RawSource
import kotlinx.io.Source
import kotlinx.io.buffered

class SharedImageImporterTest {
    private val files = FakeFileStore()
    private val repository = FakeItemRepository()
    private var ids = 0

    private fun importer(maxBytes: Long = 1024) = SharedImageImporter(
        fileStore = files,
        repository = repository,
        clock = Clock { 5_000L },
        source = DeviceSource.PHONE,
        ioDispatcher = Dispatchers.Unconfined,
        logger = ConsoleLogger,
        maxBytes = maxBytes,
        newId = { "img-${ids++}" },
    )

    private val pngHead = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val jpegHead = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())

    private fun bytes(head: ByteArray, size: Int) = ByteArray(size) { if (it < head.size) head[it] else it.toByte() }

    private fun source(bytes: ByteArray): Source = Buffer().apply { write(bytes) }

    @Test
    fun savesEachImageAsAPendingReadyItemWithSniffedType() = runTest {
        val png = bytes(pngHead, 300)
        val jpeg = bytes(jpegHead, 200)
        val summary = importer().import(
            listOf(SharedImageInput("holiday.png", source(png)), SharedImageInput(null, source(jpeg))),
        )
        assertEquals(ImportSummary(saved = 2), summary)
        val first = repository.items.value.single { it.id == "img-0" }
        assertEquals(ItemType.IMAGE, first.type)
        assertEquals(SyncStatus.PENDING, first.syncStatus)
        assertEquals(FileStatus.READY, first.fileStatus)
        assertEquals("holiday.png", first.fileName)
        assertEquals("image/png", first.mimeType)
        assertEquals(300L, first.sizeBytes)
        assertEquals(DeviceSource.PHONE, first.source)
        assertContentEquals(png, files.files.getValue("img-0/holiday.png"))
        val second = repository.items.value.single { it.id == "img-1" }
        assertEquals("image.jpg", second.fileName)
        assertEquals("image/jpeg", second.mimeType)
        assertTrue(second.createdAt > first.createdAt, "share order is kept")
    }

    @Test
    fun displayNamesAreSanitized() = runTest {
        importer().import(listOf(SharedImageInput("..\\..\\evil/../CON", source(bytes(pngHead, 50)))))
        val item = repository.items.value.single()
        assertEquals("_CON.png", item.fileName)
    }

    @Test
    fun tooLargeImagesAreNotSavedAndLeaveNoFile() = runTest {
        val summary = importer(maxBytes = 100).import(listOf(SharedImageInput("big.png", source(bytes(pngHead, 101)))))
        assertEquals(ImportSummary(tooLarge = 1), summary)
        assertTrue(repository.items.value.isEmpty())
        assertTrue(files.files.isEmpty())
    }

    @Test
    fun nonImageBytesAreRejected() = runTest {
        val summary = importer().import(listOf(SharedImageInput("fake.png", source("%PDF-1.4".encodeToByteArray()))))
        assertEquals(ImportSummary(notAnImage = 1), summary)
        assertTrue(repository.items.value.isEmpty())
    }

    @Test
    fun unopenedReadErrorsAndStoreFailuresCountAsFailed() = runTest {
        val broken = object : RawSource {
            private var calls = 0

            override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
                if (calls++ == 0) {
                    sink.write(bytes(pngHead, 16))
                    return 16
                }
                throw IOException("gone")
            }

            override fun close() = Unit
        }.buffered()
        val summary = importer().import(
            listOf(SharedImageInput("denied.png", null), SharedImageInput("broken.png", broken)),
        )
        assertEquals(ImportSummary(failed = 2), summary)
        files.failSaves = true
        assertEquals(ImportSummary(failed = 1), importer().import(listOf(SharedImageInput("x.png", source(bytes(pngHead, 20))))))
        assertTrue(repository.items.value.isEmpty())
    }

    @Test
    fun aFailedInsertDeletesTheCopiedFile() = runTest {
        repository.failInserts = true
        val summary = importer().import(listOf(SharedImageInput("a.png", source(bytes(pngHead, 20)))))
        assertEquals(ImportSummary(failed = 1), summary)
        assertTrue(files.files.isEmpty())
    }
}
