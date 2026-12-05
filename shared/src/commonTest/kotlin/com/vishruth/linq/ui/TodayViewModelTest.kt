package com.vishruth.linq.ui

import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.Constants
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.data.FakeItemRepository
import com.vishruth.linq.debug.SampleData
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FeedFilter
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.platform.ClipboardManager
import com.vishruth.linq.platform.UriOpener
import com.vishruth.linq.ui.today.MessageType
import com.vishruth.linq.ui.today.TodayEvent
import com.vishruth.linq.ui.today.TodayViewModel
import com.vishruth.linq.ui.today.cards.SyncMarker
import com.vishruth.linq.ui.today.cards.syncMarker
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private class FakeClipboard(var succeeds: Boolean = true) : ClipboardManager {
    val copied = mutableListOf<String>()

    override fun copyText(text: String): Boolean {
        if (succeeds) copied += text
        return succeeds
    }
}

private class FakeUriOpener(var succeeds: Boolean = true) : UriOpener {
    val opened = mutableListOf<String>()

    override fun open(uri: String): Boolean {
        opened += uri
        return succeeds
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {
    private val now = 1_000_000L
    private val repository = FakeItemRepository()
    private val clipboard = FakeClipboard()
    private val opener = FakeUriOpener()
    private var ids = 0
    private val connection = MutableStateFlow(ConnectionState.OFFLINE)
    private var syncRequests = 0

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(sampleData: SampleData? = null, source: DeviceSource = DeviceSource.LAPTOP) = TodayViewModel(
        repository = repository,
        clipboard = clipboard,
        uriOpener = opener,
        clock = Clock { now },
        localSource = source,
        sampleData = sampleData,
        purgeScope = backgroundScope,
        connection = connection,
        requestSync = { syncRequests++ },
        newId = { "id-${ids++}" },
    )

    private fun item(id: String, source: DeviceSource, createdAt: Long, type: ItemType = ItemType.TEXT) = Item(
        id = id,
        createdAt = createdAt,
        source = source,
        type = type,
        text = if (type == ItemType.TEXT || type == ItemType.LINK) "text $id" else null,
        syncStatus = SyncStatus.SYNCED,
    )

    @Test
    fun startsEmptyOfflineAndLoadsItemsNewestFirst() = runTest {
        repository.insert(item("a", DeviceSource.PHONE, 1))
        repository.insert(item("b", DeviceSource.LAPTOP, 2))
        val state = viewModel().uiState.value
        assertTrue(state.isLoaded)
        assertEquals(listOf("b", "a"), state.items.map { it.id })
        assertEquals(ConnectionState.OFFLINE, state.connection)
        assertEquals(FeedFilter.ALL, state.filter)
        assertFalse(state.debugToolsEnabled)
    }

    @Test
    fun connectionChipFollowsTheConnectionStatus() = runTest {
        val vm = viewModel()
        assertEquals(ConnectionState.OFFLINE, vm.uiState.value.connection)
        connection.value = ConnectionState.CONNECTED
        assertEquals(ConnectionState.CONNECTED, vm.uiState.value.connection)
        connection.value = ConnectionState.SEARCHING
        assertEquals(ConnectionState.SEARCHING, vm.uiState.value.connection)
    }

    @Test
    fun filterAppliesToTheFlowAndFollowsNewItems() = runTest {
        repository.insert(item("p1", DeviceSource.PHONE, 1))
        repository.insert(item("l1", DeviceSource.LAPTOP, 2))
        val vm = viewModel()

        vm.onEvent(TodayEvent.FilterSelected(FeedFilter.PHONE))
        assertEquals(listOf("p1"), vm.uiState.value.items.map { it.id })

        vm.onEvent(TodayEvent.FilterSelected(FeedFilter.LAPTOP))
        assertEquals(listOf("l1"), vm.uiState.value.items.map { it.id })

        repository.insert(item("l2", DeviceSource.LAPTOP, 3))
        repository.insert(item("p2", DeviceSource.PHONE, 4))
        assertEquals(listOf("l2", "l1"), vm.uiState.value.items.map { it.id })

        vm.onEvent(TodayEvent.FilterSelected(FeedFilter.ALL))
        assertEquals(listOf("p2", "l2", "l1", "p1"), vm.uiState.value.items.map { it.id })
    }

    @Test
    fun sendTrimsCreatesPendingItemAndClearsInput() = runTest {
        val vm = viewModel()
        vm.onEvent(TodayEvent.InputChanged("  hello world \n"))
        assertEquals("  hello world \n", vm.uiState.value.inputText)
        vm.onEvent(TodayEvent.Send)

        val created = repository.live.single()
        assertEquals("hello world", created.text)
        assertEquals(ItemType.TEXT, created.type)
        assertEquals(DeviceSource.LAPTOP, created.source)
        assertEquals(SyncStatus.SYNCED, created.syncStatus)
        assertEquals(now, created.createdAt)
        assertEquals("id-0", created.id)
        assertEquals("", vm.uiState.value.inputText)
        assertEquals(listOf("id-0"), vm.uiState.value.items.map { it.id })
    }

    @Test
    fun blankInputIsIgnored() = runTest {
        val vm = viewModel()
        vm.onEvent(TodayEvent.InputChanged(" \n\t "))
        vm.onEvent(TodayEvent.Send)
        assertTrue(repository.live.isEmpty())
        assertNull(vm.uiState.value.message)
    }

    @Test
    fun singleUrlIsStoredAsLink() = runTest {
        val vm = viewModel()
        vm.onEvent(TodayEvent.InputChanged(" https://example.com/page "))
        vm.onEvent(TodayEvent.Send)
        vm.onEvent(TodayEvent.InputChanged("see https://example.com"))
        vm.onEvent(TodayEvent.Send)

        val byText = repository.live.associateBy { it.text }
        assertEquals(ItemType.LINK, byText.getValue("https://example.com/page").type)
        assertEquals(ItemType.TEXT, byText.getValue("see https://example.com").type)
    }

    @Test
    fun textOverOneMegabyteIsRejectedAndKeptInTheField() = runTest {
        val vm = viewModel()
        val tooBig = "a".repeat(Constants.MAX_TEXT_BYTES.toInt() + 1)
        vm.onEvent(TodayEvent.InputChanged(tooBig))
        vm.onEvent(TodayEvent.Send)
        assertTrue(repository.live.isEmpty())
        assertEquals(MessageType.TEXT_TOO_LARGE, vm.uiState.value.message?.type)
        assertEquals(tooBig, vm.uiState.value.inputText)
    }

    @Test
    fun textOfExactlyOneMegabyteIsAccepted() = runTest {
        val vm = viewModel()
        vm.onEvent(TodayEvent.InputChanged("a".repeat(Constants.MAX_TEXT_BYTES.toInt())))
        vm.onEvent(TodayEvent.Send)
        assertEquals(1, repository.live.size)
    }

    @Test
    fun limitIsMeasuredInBytesNotCharacters() = runTest {
        val vm = viewModel()
        vm.onEvent(TodayEvent.InputChanged("\u00E9".repeat(Constants.MAX_TEXT_BYTES.toInt() / 2 + 1)))
        vm.onEvent(TodayEvent.Send)
        assertTrue(repository.live.isEmpty())
        assertEquals(MessageType.TEXT_TOO_LARGE, vm.uiState.value.message?.type)
    }

    @Test
    fun failedInsertKeepsInputAndShowsError() = runTest {
        val vm = viewModel()
        repository.failInserts = true
        vm.onEvent(TodayEvent.InputChanged("hello"))
        vm.onEvent(TodayEvent.Send)
        assertEquals("hello", vm.uiState.value.inputText)
        assertEquals(MessageType.ERROR, vm.uiState.value.message?.type)
    }

    @Test
    fun copyUsesClipboardAndReportsResult() = runTest {
        val vm = viewModel()
        val text = item("a", DeviceSource.PHONE, 1)
        vm.onEvent(TodayEvent.CopyText(text))
        assertEquals(listOf("text a"), clipboard.copied)
        assertEquals(MessageType.COPIED, vm.uiState.value.message?.type)

        clipboard.succeeds = false
        vm.onEvent(TodayEvent.CopyText(text))
        assertEquals(MessageType.COPY_FAILED, vm.uiState.value.message?.type)
    }

    @Test
    fun openLinkUsesOpenerAndReportsFailure() = runTest {
        val vm = viewModel()
        val link = item("l", DeviceSource.PHONE, 1, ItemType.LINK).copy(text = " https://example.com ")
        vm.onEvent(TodayEvent.OpenLink(link))
        assertEquals(listOf("https://example.com"), opener.opened)
        assertNull(vm.uiState.value.message)

        opener.succeeds = false
        vm.onEvent(TodayEvent.OpenLink(link))
        assertEquals(MessageType.OPEN_FAILED, vm.uiState.value.message?.type)
    }

    @Test
    fun messageShownClearsOnlyThatMessage() = runTest {
        val vm = viewModel()
        vm.onEvent(TodayEvent.CopyText(item("a", DeviceSource.PHONE, 1)))
        val first = assertNotNull(vm.uiState.value.message)
        vm.onEvent(TodayEvent.CopyText(item("a", DeviceSource.PHONE, 1)))
        vm.onEvent(TodayEvent.MessageShown(first.key))
        assertNotNull(vm.uiState.value.message)
        vm.onEvent(TodayEvent.MessageShown(vm.uiState.value.message!!.key))
        assertNull(vm.uiState.value.message)
    }

    @Test
    fun deleteHidesImmediatelyAndOnlyDeletesAfterTheUndoWindow() = runTest {
        val file = item("f", DeviceSource.PHONE, 1, ItemType.FILE).copy(localPath = "f/doc.pdf")
        repository.insert(file)
        val vm = viewModel()

        vm.onEvent(TodayEvent.Delete(file))
        assertTrue(vm.uiState.value.items.isEmpty())
        assertEquals(MessageType.DELETED, vm.uiState.value.message?.type)
        assertEquals("f", vm.uiState.value.message?.itemId)
        assertTrue(repository.deleted.isEmpty())
        assertEquals(listOf("f"), repository.live.map { it.id })

        advanceTimeBy(TodayViewModel.UNDO_WINDOW_MILLIS - 1)
        runCurrent()
        assertTrue(repository.deleted.isEmpty())

        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf("f"), repository.deleted)
        assertTrue(repository.live.isEmpty())
        assertTrue(repository.get("f")?.isDeleted == true)
        assertTrue(vm.uiState.value.items.isEmpty())
    }

    @Test
    fun undoCancelsTheDeleteSoNothingIsEverDeleted() = runTest {
        val file = item("f", DeviceSource.PHONE, 1, ItemType.FILE).copy(localPath = "f/doc.pdf")
        repository.insert(file)
        val vm = viewModel()

        vm.onEvent(TodayEvent.Delete(file))
        vm.onEvent(TodayEvent.UndoDelete("f"))
        assertEquals(listOf(file), vm.uiState.value.items)

        advanceTimeBy(TodayViewModel.UNDO_WINDOW_MILLIS * 2)
        runCurrent()
        assertTrue(repository.deleted.isEmpty())
        assertEquals(listOf(file), repository.live)
    }

    @Test
    fun undoAfterTheWindowDoesNothing() = runTest {
        val text = item("t", DeviceSource.PHONE, 1)
        repository.insert(text)
        val vm = viewModel()
        vm.onEvent(TodayEvent.Delete(text))
        advanceTimeBy(TodayViewModel.UNDO_WINDOW_MILLIS + 1)
        runCurrent()
        vm.onEvent(TodayEvent.UndoDelete("t"))
        assertTrue(vm.uiState.value.items.isEmpty())
        assertTrue(repository.live.isEmpty())
    }

    @Test
    fun deletingTwiceKeepsOneTimer() = runTest {
        val text = item("t", DeviceSource.PHONE, 1)
        repository.insert(text)
        val vm = viewModel()
        vm.onEvent(TodayEvent.Delete(text))
        vm.onEvent(TodayEvent.Delete(text))
        advanceTimeBy(TodayViewModel.UNDO_WINDOW_MILLIS + 1)
        runCurrent()
        assertEquals(listOf("t"), repository.deleted)
    }

    @Test
    fun failedDeleteShowsErrorAndBringsTheItemBack() = runTest {
        val text = item("t", DeviceSource.PHONE, 1)
        repository.insert(text)
        val vm = viewModel()
        repository.failDeletes = true
        vm.onEvent(TodayEvent.Delete(text))
        advanceTimeBy(TodayViewModel.UNDO_WINDOW_MILLIS + 1)
        runCurrent()
        assertEquals(MessageType.ERROR, vm.uiState.value.message?.type)
        assertEquals(listOf("t"), vm.uiState.value.items.map { it.id })
    }

    @Test
    fun clearingTheViewModelDeletesPendingItemsImmediately() = runTest {
        val file = item("f", DeviceSource.PHONE, 1, ItemType.FILE).copy(localPath = "f/doc.pdf")
        repository.insert(file)
        val vm = viewModel()
        vm.onEvent(TodayEvent.Delete(file))
        vm.flushPendingDeletes()
        runCurrent()
        assertEquals(listOf("f"), repository.deleted)
        vm.onEvent(TodayEvent.UndoDelete("f"))
        assertTrue(repository.live.isEmpty())
    }
    @Test
    fun sampleActionsAreIgnoredWithoutDebugTools() = runTest {
        val vm = viewModel(sampleData = null)
        vm.onEvent(TodayEvent.AddSampleItems)
        vm.onEvent(TodayEvent.ClearAll)
        assertTrue(repository.live.isEmpty())
        assertFalse(vm.uiState.value.debugToolsEnabled)
    }

    @Test
    fun sampleItemsCanBeAddedAndCleared() = runTest {
        val files = FakeFileStore()
        val vm = viewModel(SampleData(repository, files, Clock { now }))
        assertTrue(vm.uiState.value.debugToolsEnabled)

        vm.onEvent(TodayEvent.AddSampleItems)
        assertEquals(5, vm.uiState.value.items.size)
        assertEquals(2, files.files.size)

        vm.onEvent(TodayEvent.ClearAll)
        assertTrue(vm.uiState.value.items.isEmpty())
        assertEquals(5, repository.deleted.size)
    }

    @Test
    fun failedSampleCreationShowsError() = runTest {
        val files = FakeFileStore().apply { failSaves = true }
        val vm = viewModel(SampleData(repository, files, Clock { now }))
        vm.onEvent(TodayEvent.AddSampleItems)
        assertEquals(MessageType.ERROR, vm.uiState.value.message?.type)
        assertTrue(repository.live.isEmpty())
    }

    @Test
    fun phoneItemsStartPendingAndRequestASync() = runTest {
        val vm = viewModel(source = DeviceSource.PHONE)
        assertTrue(vm.uiState.value.showSyncStatus)
        vm.onEvent(TodayEvent.InputChanged("hi"))
        vm.onEvent(TodayEvent.Send)
        assertEquals(SyncStatus.PENDING, repository.live.single().syncStatus)
        assertEquals(DeviceSource.PHONE, repository.live.single().source)
        assertEquals(1, syncRequests)
    }

    @Test
    fun theLaptopShowsNoSyncMarkers() = runTest {
        assertFalse(viewModel(source = DeviceSource.LAPTOP).uiState.value.showSyncStatus)
    }

    @Test
    fun aFinishedDeleteRequestsASync() = runTest {
        val text = item("t", DeviceSource.PHONE, 1)
        repository.insert(text)
        val vm = viewModel(source = DeviceSource.PHONE)
        vm.onEvent(TodayEvent.Delete(text))
        assertEquals(0, syncRequests)
        advanceTimeBy(TodayViewModel.UNDO_WINDOW_MILLIS + 1)
        runCurrent()
        assertEquals(1, syncRequests)
    }

    @Test
    fun retrySetsAFailedItemBackToPendingAndRequestsASync() = runTest {
        val failed = item("f", DeviceSource.PHONE, 1).copy(syncStatus = SyncStatus.FAILED)
        repository.insert(failed)
        val vm = viewModel(source = DeviceSource.PHONE)
        assertEquals(SyncMarker.FAILED, vm.uiState.value.items.single().syncMarker())
        vm.onEvent(TodayEvent.Retry(failed))
        assertEquals(SyncStatus.PENDING, repository.get("f")?.syncStatus)
        assertEquals(SyncMarker.PENDING, vm.uiState.value.items.single().syncMarker())
        assertEquals(1, syncRequests)
    }

    @Test
    fun syncMarkersFollowTheStatus() {
        assertEquals(SyncMarker.PENDING, item("a", DeviceSource.PHONE, 1).copy(syncStatus = SyncStatus.PENDING).syncMarker())
        assertEquals(SyncMarker.FAILED, item("a", DeviceSource.PHONE, 1).copy(syncStatus = SyncStatus.FAILED).syncMarker())
        assertNull(item("a", DeviceSource.PHONE, 1).syncMarker())
    }
}