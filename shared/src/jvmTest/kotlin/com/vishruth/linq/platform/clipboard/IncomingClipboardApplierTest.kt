package com.vishruth.linq.platform.clipboard

import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.ConsoleLogger
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class IncomingClipboardApplierTest {
    private val now = 10_000_000L
    private val incoming = MutableSharedFlow<List<Item>>(extraBufferCapacity = 8)
    private val autoCopy = MutableStateFlow(true)
    private val written = mutableListOf<String>()
    private val sink = ClipboardSink { written += it; true }
    private val registry = OwnWriteRegistry(Clock { now })

    private suspend fun TestScope.started() {
        IncomingClipboardApplier(
            incoming, autoCopy, sink, registry, Clock { now }, backgroundScope,
            UnconfinedTestDispatcher(testScheduler), ConsoleLogger,
        ).start()
        runCurrent()
    }

    private fun item(id: String, createdAt: Long, type: ItemType = ItemType.TEXT, text: String = "text $id") =
        Item(id, createdAt, DeviceSource.PHONE, type, text = text)

    @Test
    fun theNewestFreshTextOfABatchIsCopiedAndMarkedAsOwn() = runTest {
        started()
        incoming.emit(listOf(item("a", now - 3_000), item("c", now - 1_000, ItemType.LINK, "https://c.example"), item("b", now - 2_000)))
        runCurrent()
        assertEquals(listOf("https://c.example"), written)
        assertTrue(registry.isOwn(sha256Of("https://c.example")))
    }

    @Test
    fun itemsOlderThanTwoMinutesAreNotCopied() = runTest {
        started()
        incoming.emit(listOf(item("old", now - IncomingClipboardApplier.MAX_AGE_MILLIS - 1)))
        runCurrent()
        assertTrue(written.isEmpty())
        incoming.emit(listOf(item("edge", now - IncomingClipboardApplier.MAX_AGE_MILLIS)))
        runCurrent()
        assertEquals(listOf("text edge"), written)
    }

    @Test
    fun nothingIsCopiedWhenTheSettingIsOff() = runTest {
        started()
        autoCopy.value = false
        incoming.emit(listOf(item("a", now)))
        runCurrent()
        assertTrue(written.isEmpty())
        assertFalse(registry.isOwn(sha256Of("text a")))
        autoCopy.value = true
        incoming.emit(listOf(item("b", now)))
        runCurrent()
        assertEquals(listOf("text b"), written)
    }

    @Test
    fun tombstonesAndFilesAreNotCopied() = runTest {
        started()
        incoming.emit(listOf(item("i", now, ItemType.IMAGE), item("d", now).copy(deletedAt = now, text = null)))
        runCurrent()
        assertTrue(written.isEmpty())
    }
}
