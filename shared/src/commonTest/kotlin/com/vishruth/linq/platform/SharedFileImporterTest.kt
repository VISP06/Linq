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
import com.vishruth.linq.platform.share.SharedFileImporter
import com.vishruth.linq.platform.share.SharedFileInput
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

class SharedFileImporterTest {
    private val files = FakeFileStore()
    private val repository = FakeItemRepository()
    private var ids = 0

    private fun importer(maxBytes: Long = 1024) = SharedFileImporter(
        fileStore = files,
        repository = repository,
        clock = Clock { 5_000L },
        localSource = DeviceSource.PHONE,
        ioDispatcher = Dispatchers.Unconfined,
        logger = ConsoleLogger,
        maxBytes = maxBytes,
        newId = { "id-${ids++}" },
    )

    /** A PNG signature and an IHDR of [width] x [height], padded to [size] bytes. */
    private fun png(size: Int = 100, width: Int = 10, height: Int = 10): ByteArray {
        val bytes = ByteArray(size) { (it % 7).toByte() }
        byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 13, 0x49, 0x48, 0x44, 0x52).copyInto(bytes)
        intBytes(width).copyInto(bytes, 16)
        intBytes(height).copyInto(bytes, 20)
        return bytes
    }

    private fun intBytes(value: Int) = byteArrayOf((value ushr 24).toByte(), (value ushr 16).toByte(), (value ushr 8).toByte(), value.toByte())

    private val heic = byteArrayOf(0, 0, 0, 0x18) + "ftypheic".encodeToByteArray() + ByteArray(40)
    private val pdf = "%PDF-1.7\n".encodeToByteArray() + ByteArray(200) { it.toByte() }

    private fun source(bytes: ByteArray): Source = Buffer().apply { write(bytes) }

    private fun input(name: String?, mime: String?, bytes: ByteArray) = SharedFileInput(name, mime, source(bytes))

    @Test
    fun imagesAndFilesAreSavedAsPendingReadyItemsOfTheRightType() = runTest {
        val summary = importer().import(
            listOf(
                input("holiday.png", "image/png", png()),
                input("IMG_0001.HEIC", "image/heic", heic),
                input("Report.pdf", "application/pdf", pdf),
                input(null, null, pdf),
            ),
        )
        assertEquals(ImportSummary(saved = 4), summary)
        val items = repository.items.value.sortedBy { it.id }
        assertEquals(listOf(ItemType.IMAGE, ItemType.FILE, ItemType.FILE, ItemType.FILE), items.map { it.type })
        assertEquals(listOf("image/png", "image/heic", "application/pdf", "application/octet-stream"), items.map { it.mimeType })
        assertEquals(listOf("holiday.png", "IMG_0001.HEIC", "Report.pdf", "file"), items.map { it.fileName })
        assertTrue(items.all { it.syncStatus == SyncStatus.PENDING && it.fileStatus == FileStatus.READY && it.source == DeviceSource.PHONE })
        assertContentEquals(pdf, files.files.getValue("id-2/Report.pdf"))
        assertEquals(items.map { it.createdAt }.sorted(), items.map { it.createdAt }, "share order is kept")
    }

    @Test
    fun aPngNameWithOtherBytesIsAFile() = runTest {
        importer().import(listOf(input("fake.png", "image/png", pdf)))
        val item = repository.items.value.single()
        assertEquals(ItemType.FILE, item.type)
        assertEquals("image/png", item.mimeType, "the reported type is kept for a FILE")
    }

    @Test
    fun aHugeImageHeaderBecomesAFile() = runTest {
        importer().import(listOf(input("bomb.png", "image/png", png(width = 20_000, height = 20_000))))
        assertEquals(ItemType.FILE, repository.items.value.single().type)
    }

    @Test
    fun namesAreSanitized() = runTest {
        importer().import(listOf(input("..\\..\\evil/../CON", "application/pdf", pdf), input("  ", "image/png", png())))
        assertEquals(setOf("_CON.pdf", "image.png"), repository.items.value.map { it.fileName }.toSet())
    }

    @Test
    fun aDottedNameWithoutARealExtensionGetsOneFromTheType() = runTest {
        importer().import(listOf(input("Scan 13.55.08", "image/png", png()), input("Version 1.2", "application/pdf", pdf)))
        assertEquals(setOf("Scan 13.55.08.png", "Version 1.2.pdf"), repository.items.value.map { it.fileName }.toSet())
    }

    @Test
    fun tooLargeAndEmptyStreamsLeaveNothing() = runTest {
        val summary = importer(maxBytes = 100).import(
            listOf(input("big.pdf", "application/pdf", ByteArray(101) { 1 }), input("empty.txt", "text/plain", ByteArray(0))),
        )
        assertEquals(ImportSummary(tooLarge = 1, empty = 1, tooLargeNames = listOf("big.pdf")), summary)
        assertTrue(repository.items.value.isEmpty())
        assertTrue(files.files.isEmpty())
    }

    @Test
    fun unopenedReadErrorsAndStoreFailuresCountAsFailed() = runTest {
        val broken = object : RawSource {
            private var calls = 0

            override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
                if (calls++ == 0) {
                    sink.write(pdf, 0, 40)
                    return 40
                }
                throw IOException("gone")
            }

            override fun close() = Unit
        }.buffered()
        val summary = importer().import(listOf(SharedFileInput("denied.pdf", null, null), SharedFileInput("broken.pdf", null, broken)))
        assertEquals(ImportSummary(failed = 2), summary)
        files.failSaves = true
        assertEquals(ImportSummary(failed = 1), importer().import(listOf(input("x.pdf", null, pdf))))
        assertTrue(repository.items.value.isEmpty())
    }

    @Test
    fun aFailedInsertDeletesTheCopiedFile() = runTest {
        repository.failInserts = true
        assertEquals(ImportSummary(failed = 1), importer().import(listOf(input("a.pdf", null, pdf))))
        assertTrue(files.files.isEmpty())
    }
}
