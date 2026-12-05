package com.vishruth.linq.data

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Constants
import com.vishruth.linq.core.TestDispatchers
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import javax.imageio.ImageIO
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.io.Buffer
import kotlinx.io.RawSource
import kotlinx.io.Source
import kotlinx.io.buffered
import kotlinx.io.readByteArray

class LocalFileStoreTest {
    private lateinit var rootDir: File
    private lateinit var store: LocalFileStore

    @BeforeTest
    fun setUp() {
        rootDir = Files.createTempDirectory("linq-files").toFile()
        store = LocalFileStore(rootDir.absolutePath, TestDispatchers)
    }

    @AfterTest
    fun tearDown() {
        rootDir.deleteRecursively()
    }

    private fun sourceOf(bytes: ByteArray): Source = Buffer().apply { write(bytes) }

    private fun zeroSource(size: Long): Source = object : RawSource {
        private var remaining = size

        override fun readAtMostTo(sink: Buffer, byteCount: Long): Long {
            if (remaining == 0L) return -1
            val n = minOf(byteCount, remaining, 8192L).toInt()
            sink.write(ByteArray(n))
            remaining -= n
            return n.toLong()
        }

        override fun close() = Unit
    }.buffered()

    private fun tempFiles(): List<File> = File(rootDir, ".tmp").listFiles()?.toList().orEmpty()

    private fun pngBytes(width: Int, height: Int): ByteArray {
        val image = BufferedImage(width, height, BufferedImage.TYPE_INT_RGB)
        val out = java.io.ByteArrayOutputStream()
        ImageIO.write(image, "png", out)
        return out.toByteArray()
    }

    @Test
    fun saveOpenAndDeleteRoundTrip() = runTest {
        val data = ByteArray(100_000) { (it % 251).toByte() }
        val saved = assertIs<AppResult.Success<StoredFile>>(store.save("id-1", "doc.pdf", "application/pdf", sourceOf(data))).value
        assertEquals("id-1/doc.pdf", saved.relativePath)
        assertEquals(data.size.toLong(), saved.sizeBytes)
        assertEquals(data.size.toLong(), store.sizeOf(saved.relativePath))

        val opened = assertIs<AppResult.Success<Source>>(store.open(saved.relativePath)).value
        assertContentEquals(data, opened.use { it.readByteArray() })

        assertEquals(AppResult.Success(true), store.delete(saved.relativePath))
        assertNull(store.sizeOf(saved.relativePath))
        assertFalse(File(rootDir, "id-1").exists())
        assertEquals(AppResult.Success(false), store.delete(saved.relativePath))
    }

    @Test
    fun saveSanitizesFileName() = runTest {
        val saved = assertIs<AppResult.Success<StoredFile>>(
            store.save("id-2", "..\\..\\CON", null, sourceOf(byteArrayOf(1))),
        ).value
        assertEquals("id-2/_CON", saved.relativePath)
        assertTrue(File(rootDir, "id-2/_CON").isFile)
    }

    @Test
    fun saveLeavesNoTempFileAndNoPartialTarget() = runTest {
        store.save("id-3", "a.bin", null, sourceOf(ByteArray(1000)))
        assertEquals(emptyList(), tempFiles())
    }

    @Test
    fun failedSaveKeepsPreviousFileAndCleansTemp() = runTest {
        store.save("id-4", "a.bin", null, sourceOf(byteArrayOf(1, 2, 3)))
        val failing = object : RawSource {
            override fun readAtMostTo(sink: Buffer, byteCount: Long): Long = throw java.io.IOException("broken stream")
            override fun close() = Unit
        }.buffered()
        assertIs<AppResult.Failure>(store.save("id-4", "a.bin", null, failing))
        assertContentEquals(byteArrayOf(1, 2, 3), File(rootDir, "id-4/a.bin").readBytes())
        assertEquals(emptyList(), tempFiles())
    }

    @Test
    fun sizeCapAbortsAndCleansUp() = runTest {
        val limit = Constants.MAX_FILE_BYTES
        assertEquals(25L * 1024 * 1024, limit)

        val result = store.save("big", "big.bin", null, zeroSource(limit + 1))
        val failure = assertIs<AppResult.Failure>(result)
        assertIs<FileTooLargeException>(failure.error.cause)
        assertFalse(File(rootDir, "big/big.bin").exists())
        assertEquals(emptyList(), tempFiles())

        val exact = store.save("exact", "exact.bin", null, zeroSource(limit))
        assertEquals(limit, assertIs<AppResult.Success<StoredFile>>(exact).value.sizeBytes)
    }

    @Test
    fun rejectsInvalidIds() = runTest {
        for (id in listOf("", "../evil", "a/b", "a\\b", "..")) {
            assertIs<AppResult.Failure>(store.save(id, "x.txt", null, sourceOf(byteArrayOf(1))), "id: $id")
        }
        assertEquals(0L, store.totalSize())
    }

    @Test
    fun rejectsTraversalOnEveryPathOperation() = runTest {
        val outside = File(rootDir.parentFile, "outside-${System.nanoTime()}.txt").apply { writeText("secret") }
        try {
            val relative = "../${outside.name}"
            assertIs<AppResult.Failure>(store.open(relative))
            assertIs<AppResult.Failure>(store.delete(relative))
            assertNull(store.sizeOf(relative))
            assertNull(store.thumbnailFor(relative))
            assertTrue(outside.exists())
        } finally {
            outside.delete()
        }
    }

    @Test
    fun openMissingFileFails() = runTest {
        assertIs<AppResult.Failure>(store.open("nope/file.txt"))
    }

    @Test
    fun totalSizeSumsFilesAndIgnoresTempDir() = runTest {
        assertEquals(0L, store.totalSize())
        store.save("a", "one.bin", null, sourceOf(ByteArray(100)))
        store.save("b", "two.bin", null, sourceOf(ByteArray(250)))
        File(rootDir, ".tmp").mkdirs()
        File(rootDir, ".tmp/stale.part").writeBytes(ByteArray(999))
        assertEquals(350L, store.totalSize())
    }

    @Test
    fun thumbnailIsDownscaledPng() = runTest {
        store.save("img", "wide.png", "image/png", sourceOf(pngBytes(2000, 1000)))
        val thumb = assertNotNull(store.thumbnailFor("img/wide.png"))
        val decoded = assertNotNull(ImageIO.read(ByteArrayInputStream(thumb)))
        assertEquals(512, maxOf(decoded.width, decoded.height))
        assertEquals(2, decoded.width / decoded.height)
    }

    @Test
    fun smallImageThumbnailKeepsSize() = runTest {
        store.save("img2", "small.png", "image/png", sourceOf(pngBytes(40, 30)))
        val decoded = assertNotNull(ImageIO.read(ByteArrayInputStream(assertNotNull(store.thumbnailFor("img2/small.png")))))
        assertEquals(40, decoded.width)
        assertEquals(30, decoded.height)
    }

    @Test
    fun thumbnailOfNonImageIsNull() = runTest {
        store.save("txt", "note.txt", "text/plain", sourceOf("hello".encodeToByteArray()))
        assertNull(store.thumbnailFor("txt/note.txt"))
        assertNull(store.thumbnailFor("txt/missing.png"))
    }

    @Test
    fun aWriterCommitsAtomicallyAndAbortLeavesNothing() = runTest {
        val writer = assertIs<AppResult.Success<FileWriter>>(store.openWriter("w1", "a.bin", null, 100)).value
        writer.write(ByteArray(40) { 1 })
        writer.write(ByteArray(60) { 2 })
        assertFalse(File(rootDir, "w1/a.bin").exists())
        val stored = assertIs<AppResult.Success<StoredFile>>(writer.commit()).value
        assertEquals(StoredFile("w1/a.bin", 100), stored)
        assertEquals(100, File(rootDir, "w1/a.bin").length())
        assertEquals(emptyList(), tempFiles())

        val aborted = assertIs<AppResult.Success<FileWriter>>(store.openWriter("w2", "b.bin", null, 100)).value
        aborted.write(ByteArray(10))
        aborted.abort()
        assertFalse(File(rootDir, "w2/b.bin").exists())
        assertEquals(emptyList(), tempFiles())
    }

    @Test
    fun aWriterStopsAtItsLimitAndDeletesThePartialFile() = runTest {
        val writer = assertIs<AppResult.Success<FileWriter>>(store.openWriter("w3", "c.bin", null, 10)).value
        writer.write(ByteArray(10))
        assertFailsWith<FileTooLargeException> { writer.write(ByteArray(1)) }
        assertEquals(emptyList(), tempFiles())
        assertFalse(File(rootDir, "w3/c.bin").exists())
    }

    @Test
    fun theThumbnailIsAJpegCachedNextToTheFileAndDeletedWithIt() = runTest {
        store.save("img3", "alpha.png", "image/png", sourceOf(pngBytes(1200, 600)))
        val first = assertNotNull(store.thumbnailFor("img3/alpha.png"))
        val cached = File(rootDir, "img3/img3.thumb.jpg")
        assertTrue(cached.isFile)
        assertEquals(0xFF.toByte(), first[0])
        assertEquals(0xD8.toByte(), first[1])
        val decoded = assertNotNull(ImageIO.read(ByteArrayInputStream(first)))
        assertEquals(512, decoded.width)
        assertContentEquals(first, store.thumbnailFor("img3/alpha.png"))

        assertEquals(ImageInfo(ImageFormat.PNG, 1200, 600), store.imageInfo("img3/alpha.png"))
        store.delete("img3/alpha.png")
        assertFalse(cached.exists())
        assertFalse(File(rootDir, "img3").exists())
    }
}