package com.vishruth.linq.platform.clipboard

import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.data.FakeItemRepository
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.platform.CaptureState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class ClipboardWatcherTest {
    private class FakeSource(var current: ClipboardRead = ClipboardRead.Empty) : ClipboardSource {
        var reads = 0
        val readTimes = mutableListOf<Long>()
        var now: () -> Long = { 0 }

        fun copy(text: String) {
            current = ClipboardRead.Text(text)
        }

        override fun read(): ClipboardRead {
            reads++
            readTimes += now()
            return current
        }
    }

    private val source = FakeSource(ClipboardRead.Text("already on the clipboard"))
    private var sequenceNumber: Long? = null
    private val files = FakeFileStore()
    private val repository = FakeItemRepository()
    private val captureSetting = MutableStateFlow(true)
    private var ids = 0

    private fun TestScope.watcher(registry: OwnWriteRegistry = OwnWriteRegistry(Clock { testScheduler.currentTime })): ClipboardWatcher {
        source.now = { testScheduler.currentTime }
        return ClipboardWatcher(
            source = source,
            sequence = { sequenceNumber },
            ownWrites = registry,
            repository = repository,
            fileStore = files,
            captureEnabled = captureSetting,
            clock = Clock { testScheduler.currentTime },
            scope = backgroundScope,
            readDispatcher = StandardTestDispatcher(testScheduler),
            logger = ConsoleLogger,
            newId = { "id-${ids++}" },
            zone = java.time.ZoneOffset.UTC,
        )
    }

    private suspend fun TestScope.started(registry: OwnWriteRegistry? = null): ClipboardWatcher {
        val watcher = if (registry == null) watcher() else watcher(registry)
        watcher.start()
        runCurrent()
        return watcher
    }

    private fun TestScope.tick(times: Int = 1) {
        repeat(times) {
            advanceTimeBy(ClipboardWatcher.POLL_MILLIS)
            runCurrent()
        }
    }

    private fun captured() = repository.live.map { it.text }

    @Test
    fun theBaselineIsNeverCaptured() = runTest {
        val watcher = started()
        tick(5)
        assertTrue(repository.live.isEmpty())
        assertEquals(CaptureState.RUNNING, watcher.state.value)
    }

    @Test
    fun eachNewTextIsCapturedOnceAsALaptopItem() = runTest {
        started()
        source.copy("first")
        tick(3)
        source.copy("second")
        tick(3)
        assertEquals(listOf("first", "second"), captured())
        val item = repository.live.first()
        assertEquals(DeviceSource.LAPTOP, item.source)
        assertEquals(ItemType.TEXT, item.type)
        assertEquals(SyncStatus.SYNCED, item.syncStatus)
    }

    @Test
    fun copyingTheSameTextAgainIsNotADuplicate() = runTest {
        started()
        source.copy("same")
        tick()
        source.copy("same")
        tick(3)
        source.current = ClipboardRead.Empty
        tick()
        source.copy("same")
        tick()
        assertEquals(listOf("same"), captured())
    }

    @Test
    fun linksAreDetectedAndTrimmedTextKeepsItsWhitespace() = runTest {
        started()
        source.copy(" https://example.com/x \n")
        tick()
        source.copy("  indented code\n")
        tick()
        assertEquals(ItemType.LINK, repository.live.first { it.type == ItemType.LINK }.type)
        assertEquals(listOf("https://example.com/x", "  indented code\n"), captured())
    }

    @Test
    fun ownWritesAreIgnoredUntilTheyExpire() = runTest {
        val registry = OwnWriteRegistry(Clock { testScheduler.currentTime })
        started(registry)
        registry.record("from linq")
        source.copy("from linq")
        tick()
        assertTrue(repository.live.isEmpty())

        source.copy("user text")
        tick()
        advanceTimeBy(OwnWriteRegistry.DEFAULT_TTL_MILLIS)
        source.copy("from linq")
        tick()
        assertEquals(listOf("user text", "from linq"), captured())
    }

    @Test
    fun blankAndTooLargeTextIsIgnored() = runTest {
        started()
        source.copy("   \n\t ")
        tick()
        source.copy("a".repeat(1024 * 1024 + 1))
        tick()
        source.copy("ok")
        tick()
        assertEquals(listOf("ok"), captured())
    }

    @Test
    fun textCopiedWhilePausedIsNeverSentAfterResuming() = runTest {
        val watcher = started()
        watcher.setPaused(true)
        runCurrent()
        assertEquals(CaptureState.PAUSED, watcher.state.value)
        source.copy("while paused")
        tick(4)
        watcher.setPaused(false)
        runCurrent()
        tick(4)
        assertTrue(repository.live.isEmpty())
        assertEquals(CaptureState.RUNNING, watcher.state.value)

        source.copy("after resume")
        tick()
        assertEquals(listOf("after resume"), captured())
    }

    @Test
    fun theSettingTurnsCaptureOffAndOnWithAFreshBaseline() = runTest {
        val watcher = started()
        captureSetting.value = false
        runCurrent()
        assertEquals(CaptureState.DISABLED, watcher.state.value)
        val readsWhileOff = source.reads
        source.copy("while off")
        tick(4)
        assertEquals(readsWhileOff, source.reads)

        captureSetting.value = true
        runCurrent()
        tick(2)
        assertTrue(repository.live.isEmpty())
        source.copy("on again")
        tick()
        assertEquals(listOf("on again"), captured())
    }

    @Test
    fun busyReadsAreRetriedAndExcludedContentIsSkipped() = runTest {
        started()
        source.current = ClipboardRead.Busy
        tick(3)
        source.copy("after busy")
        tick()
        source.current = ClipboardRead.Excluded
        tick()
        source.current = ClipboardRead.Error
        tick()
        source.copy("next")
        tick()
        assertEquals(listOf("after busy", "next"), captured())
    }

    @Test
    fun aBusyClipboardAtStartDelaysTheBaseline() = runTest {
        source.current = ClipboardRead.Busy
        started()
        tick(2)
        source.copy("stale but first readable")
        tick(2)
        assertTrue(repository.live.isEmpty())
    }

    @Test
    fun afterTwentyFailuresPollingSlowsDownUntilAReadSucceeds() = runTest {
        source.current = ClipboardRead.Busy
        started()
        advanceTimeBy(ClipboardWatcher.POLL_MILLIS * 19 + 1)
        runCurrent()
        assertEquals(20, source.reads)
        advanceTimeBy(ClipboardWatcher.SLOW_POLL_MILLIS * 3)
        runCurrent()
        val gaps = source.readTimes.zipWithNext { a, b -> b - a }
        assertTrue(gaps.take(19).all { it == ClipboardWatcher.POLL_MILLIS }, gaps.toString())
        assertTrue(gaps.drop(19).all { it == ClipboardWatcher.SLOW_POLL_MILLIS }, gaps.toString())

        source.copy("readable")
        advanceTimeBy(ClipboardWatcher.SLOW_POLL_MILLIS)
        runCurrent()
        val before = source.reads
        advanceTimeBy(ClipboardWatcher.POLL_MILLIS)
        runCurrent()
        assertEquals(before + 1, source.reads)
    }

    @Test
    fun stopEndsPolling() = runTest {
        val watcher = started()
        watcher.stop()
        val reads = source.reads
        tick(5)
        assertEquals(reads, source.reads)
    }

    private fun image(seed: Int, width: Int = 20, height: Int = 10): ClipboardRead.Image {
        val buffered = java.awt.image.BufferedImage(width, height, java.awt.image.BufferedImage.TYPE_INT_ARGB)
        buffered.setRGB(0, 0, seed)
        return ClipboardImages.encode(buffered) as ClipboardRead.Image
    }

    @Test
    fun anImageIsCapturedOnceAsAReadyLaptopImage() = runTest {
        started()
        val shot = image(seed = 1)
        source.current = shot
        tick(3)
        val item = repository.live.single()
        assertEquals(ItemType.IMAGE, item.type)
        assertEquals(DeviceSource.LAPTOP, item.source)
        assertEquals(com.vishruth.linq.model.FileStatus.READY, item.fileStatus)
        assertEquals("image/png", item.mimeType)
        assertEquals(shot.png.size.toLong(), item.sizeBytes)
        assertTrue(item.fileName.orEmpty().matches(Regex("Screenshot \\d{4}-\\d{2}-\\d{2} \\d{2}-\\d{2}-\\d{2}\\.png")), item.fileName)
        assertTrue(files.files.getValue(item.localPath.orEmpty()).contentEquals(shot.png))

        source.current = image(seed = 1)
        tick(2)
        assertEquals(1, repository.live.size)
    }

    @Test
    fun theBaselineImageIsNotCapturedAndOwnImagesAreIgnored() = runTest {
        val registry = OwnWriteRegistry(Clock { testScheduler.currentTime })
        source.current = image(seed = 5)
        started(registry)
        tick(2)
        assertTrue(repository.live.isEmpty())

        val own = image(seed = 6)
        registry.recordHash(own.pixelHash)
        source.current = own
        tick(2)
        assertTrue(repository.live.isEmpty())
    }

    @Test
    fun aTooLargeImageShowsAMessageAndIsNotCaptured() = runTest {
        val watcher = started()
        val notices = mutableListOf<String>()
        backgroundScope.launch(kotlinx.coroutines.test.UnconfinedTestDispatcher(testScheduler)) { watcher.notices.collect { notices += it } }
        source.current = ClipboardRead.ImageTooLarge("big", pixels = 30_000_000, pngBytes = 31L * 1024 * 1024)
        tick(3)
        assertTrue(repository.live.isEmpty())
        assertEquals(listOf("Image too large to send: 31 MB, limit 25 MB"), notices)
    }

    @Test
    fun theClipboardIsOnlyReadWhenTheSequenceNumberChanges() = runTest {
        sequenceNumber = 7
        started()
        val readsAfterBaseline = source.reads
        tick(5)
        assertEquals(readsAfterBaseline, source.reads)

        source.copy("new text")
        sequenceNumber = 8
        tick()
        assertEquals(readsAfterBaseline + 1, source.reads)
        assertEquals(listOf("new text"), captured())

        sequenceNumber = null
        tick(3)
        assertEquals(readsAfterBaseline + 4, source.reads)
    }
}