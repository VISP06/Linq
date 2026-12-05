package com.vishruth.linq.platform

import androidx.room.Room
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.core.TestDispatchers
import com.vishruth.linq.data.LinqDatabase
import com.vishruth.linq.data.LocalFileStore
import com.vishruth.linq.data.RoomItemRepository
import com.vishruth.linq.data.buildLinqDatabase
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.client.TransferDirection
import com.vishruth.linq.net.client.TransferProgress
import com.vishruth.linq.net.client.TransferTracker
import com.vishruth.linq.platform.clipboard.ClipboardImages
import com.vishruth.linq.testing.TestImages
import java.awt.image.BufferedImage
import java.io.File
import java.nio.file.Files
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class DesktopFileImporterTest {
    private val root: File = Files.createTempDirectory("linq-import").toFile()
    private val sources = File(root, "explorer").apply { mkdirs() }
    private val db: LinqDatabase = buildLinqDatabase(Room.inMemoryDatabaseBuilder<LinqDatabase>())
    private val store = LocalFileStore(File(root, "store").absolutePath, TestDispatchers)
    private val repository = RoomItemRepository(db.itemDao(), store, Clock { 10_000L }, zoneId = { "UTC" }, assignsSeq = true)
    private val tracker = TransferTracker(Clock { 10_000L })
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var paste: PasteContent = PasteContent.Other
    private var pasteKind = PasteKind.OTHER
    private var captured: String? = null
    private var picked: List<File> = emptyList()
    private var ids = 0

    private fun importer(maxBytes: Long = 25L * 1024 * 1024) = DesktopFileImporter(
        fileStore = store,
        repository = repository,
        tracker = tracker,
        clock = Clock { 10_000L },
        scope = scope,
        ioDispatcher = Dispatchers.IO,
        logger = ConsoleLogger,
        picker = { picked },
        paste = object : PasteSource {
            override fun kind() = pasteKind

            override fun read() = paste
        },
        alreadyCaptured = { it == captured },
        maxBytes = maxBytes,
        zone = ZoneOffset.UTC,
        newId = { "00000000-0000-4000-8000-%012d".format(ids++) },
    )

    private fun source(name: String, bytes: ByteArray) = File(sources, name).apply { writeBytes(bytes) }

    private suspend fun noticesOf(importer: DesktopFileImporter, block: suspend () -> Unit): List<String> {
        val seen = CopyOnWriteArrayList<String>()
        val collector = scope.launch { importer.notices.collect { seen += it } }
        delay(50)
        block()
        delay(100)
        collector.cancel()
        return seen.toList()
    }

    @AfterTest
    fun cleanUp() {
        scope.cancel()
        db.close()
        root.deleteRecursively()
    }

    @Test
    fun filesBecomeReadyNumberedItemsWithTheirBytesAndType() = runBlocking {
        val pdf = source("Quarterly report.pdf", TestImages.pseudoPdf(200_000))
        val png = source("shot.png", TestImages.png(40, 30))
        val fakePng = source("fake.png", "not an image".encodeToByteArray())
        val ids = importer().importFiles(listOf(pdf, png, fakePng))
        assertEquals(3, ids.size)
        val items = ids.map { assertNotNull(repository.get(it)) }
        assertEquals(listOf(ItemType.FILE, ItemType.IMAGE, ItemType.FILE), items.map { it.type })
        assertEquals(listOf("application/pdf", "image/png"), items.take(2).map { it.mimeType })
        assertTrue(items.all { it.source == DeviceSource.LAPTOP && it.fileStatus == FileStatus.READY && it.syncStatus == SyncStatus.SYNCED })
        assertEquals(listOf(1L, 2L, 3L), items.map { it.syncSeq }, "numbered once the bytes are in, in order")
        assertEquals("Quarterly report.pdf", items[0].fileName)
        val stored = File(root, "store/${items[0].localPath}")
        assertEquals(TestImages.sha256(pdf.readBytes()), TestImages.sha256(stored.readBytes()))
        assertTrue(File(root, "store/${items[1].id}/${items[1].id}.thumb.jpg").isFile, "images get a thumbnail")
        assertTrue(tracker.transfers.value.isEmpty())
    }

    @Test
    fun foldersEmptyAndTooLargeFilesAreSkippedWithNamedMessages() = runBlocking {
        val importer = importer(maxBytes = 1_000)
        val folder = File(sources, "Holiday photos").apply { mkdirs() }
        val empty = source("empty.txt", ByteArray(0))
        val big = source("movie.mp4", ByteArray(1_001))
        val exact = source("exact.bin", ByteArray(1_000) { 1 })
        val missing = File(sources, "gone.txt")
        var created = emptyList<String>()
        val notices = noticesOf(importer) { created = importer.importFiles(listOf(folder, empty, big, exact, missing)) }
        assertEquals(
            listOf(
                "Folders are not supported",
                "Empty file skipped: empty.txt",
                "File too large, max 25 MB: movie.mp4",
                "Could not read gone.txt",
            ),
            notices,
        )
        assertEquals(1, created.size)
        assertEquals("exact.bin", repository.get(created.single())?.fileName)
        assertEquals(1, repository.observeAll().first().size)
        assertEquals(listOf("store/${created.single()}/exact.bin"), File(root, "store").walkTopDown().filter { it.isFile }
            .map { it.relativeTo(root).invariantSeparatorsPath }.toList())
    }

    @Test
    fun theButtonAndDropPathsUseTheSameImport() = runBlocking {
        val importer = importer()
        picked = listOf(source("a.txt", "a".encodeToByteArray()), source("b.txt", "b".encodeToByteArray()))
        importer.pickFiles()
        withTimeout(5_000) { while (repository.observeAll().first().size < 2) delay(10) }
        importer.importPaths(listOf(source("c.txt", "c".encodeToByteArray()).absolutePath))
        withTimeout(5_000) { while (repository.observeAll().first().size < 3) delay(10) }
        assertEquals(setOf("a.txt", "b.txt", "c.txt"), repository.observeAll().first().map { it.fileName }.toSet())
    }

    @Test
    fun pasteImportsFilesAndPicturesButLeavesTextToTheTextField() = runBlocking {
        val importer = importer()
        pasteKind = PasteKind.OTHER
        assertFalse(importer.pasteFromClipboard())

        pasteKind = PasteKind.FILES
        paste = PasteContent.Files(listOf(source("copied.docx", "doc".encodeToByteArray())))
        assertTrue(importer.pasteFromClipboard())
        withTimeout(5_000) { while (repository.observeAll().first().isEmpty()) delay(10) }

        val picture = BufferedImage(8, 6, BufferedImage.TYPE_INT_ARGB).apply { setRGB(1, 1, 0xFF00FF00.toInt()) }
        pasteKind = PasteKind.PICTURE
        paste = PasteContent.Picture(picture)
        assertTrue(importer.pasteFromClipboard())
        withTimeout(5_000) { while (repository.observeAll().first().size < 2) delay(10) }
        val image = repository.observeAll().first().single { it.type == ItemType.IMAGE }
        assertEquals("Pasted image 1970-01-01 00-00-10.png", image.fileName)
        assertEquals("image/png", image.mimeType)

        captured = ClipboardImages.pixelHash(picture)
        assertTrue(importer.pasteFromClipboard())
        delay(300)
        assertEquals(2, repository.observeAll().first().size, "a picture the watcher already captured is not added twice")
    }

    @Test
    fun anImportInProgressIsVisibleWithProgressAndUnfinishedOnesAreCleanedAtStart() = runBlocking {
        val item = Item(
            id = "00000000-0000-4000-8000-999999999999", createdAt = 5, source = DeviceSource.LAPTOP, type = ItemType.FILE,
            fileName = "half.zip", sizeBytes = 10, syncStatus = SyncStatus.PENDING, fileStatus = FileStatus.MISSING,
        )
        repository.insert(item)
        assertEquals(listOf(item.id), repository.observeAll().first().map { it.id }, "the card is shown while it is added")
        assertEquals(null, repository.get(item.id)?.syncSeq, "but it is not published yet")
        assertEquals(0, repository.itemsAfterSeq(0, 10).size)
        UnfinishedImportCleanup(repository, ConsoleLogger).start()
        assertTrue(repository.observeAll().first().isEmpty())

        tracker.start("x", TransferDirection.IMPORT, 100)
        assertEquals(TransferProgress(TransferDirection.IMPORT, 0, 100), tracker.transfers.value["x"])
    }
}
