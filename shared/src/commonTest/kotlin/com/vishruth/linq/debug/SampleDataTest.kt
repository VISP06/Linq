package com.vishruth.linq.debug

import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.data.FakeItemRepository
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.LinkDetector
import com.vishruth.linq.model.SyncStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class SampleDataTest {
    private val now = 5_000_000L
    private var ids = 0

    @Test
    fun addsOneOfEveryTypeWithAlternatingSourcesAndNeverSyncs() = runTest {
        val repository = FakeItemRepository()
        val files = FakeFileStore()
        val result = SampleData(repository, files, Clock { now }) { "s${ids++}" }.addSamples()

        assertEquals(AppResult.Success(5), result)
        val items = repository.items.value.sortedByDescending { it.createdAt }
        assertEquals(listOf(ItemType.TEXT, ItemType.LINK, ItemType.TEXT, ItemType.IMAGE, ItemType.FILE), items.map { it.type })
        assertEquals(
            listOf(DeviceSource.PHONE, DeviceSource.LAPTOP, DeviceSource.PHONE, DeviceSource.LAPTOP, DeviceSource.PHONE),
            items.map { it.source },
        )
        assertTrue(items.all { it.syncStatus == SyncStatus.SYNCED })
        assertTrue(items.all { it.createdAt <= now })
        assertTrue(LinkDetector.isLink(items[1].text.orEmpty()))
        assertTrue(items[2].text.orEmpty().lines().size > 6)
    }

    @Test
    fun storesImageAndFileThroughTheFileStore() = runTest {
        val repository = FakeItemRepository()
        val files = FakeFileStore()
        SampleData(repository, files, Clock { now }) { "s${ids++}" }.addSamples()

        val image = repository.items.value.first { it.type == ItemType.IMAGE }
        val file = repository.items.value.first { it.type == ItemType.FILE }
        assertEquals("image/png", image.mimeType)
        assertEquals("Quarterly report.pdf", file.fileName)
        assertEquals(files.files.getValue(assertNotNull(image.localPath)).size.toLong(), image.sizeBytes)
        assertEquals(files.files.getValue(assertNotNull(file.localPath)).size.toLong(), file.sizeBytes)
    }
}
