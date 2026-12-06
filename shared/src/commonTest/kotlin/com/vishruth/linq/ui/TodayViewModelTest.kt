package com.vishruth.linq.ui

import com.vishruth.linq.core.AppError
import com.vishruth.linq.core.AppResult
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.Constants
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.data.FakeItemRepository
import com.vishruth.linq.debug.SampleData
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FeedFilter
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.ConnectionError
import com.vishruth.linq.net.client.TransferDirection
import com.vishruth.linq.net.client.TransferProgress
import com.vishruth.linq.net.client.TransferTracker
import com.vishruth.linq.platform.ClipboardManager
import com.vishruth.linq.platform.FileImporter
import com.vishruth.linq.platform.FileOpener
import com.vishruth.linq.platform.FileSaver
import com.vishruth.linq.platform.ImageClipboard
import com.vishruth.linq.platform.OpenResult
import com.vishruth.linq.platform.SaveResult
import com.vishruth.linq.platform.UriOpener
import com.vishruth.linq.ui.today.Feed
import com.vishruth.linq.update.FakeUpdateSettings
import com.vishruth.linq.update.RecordingUriOpener
import com.vishruth.linq.update.UpdateCheckResult
import com.vishruth.linq.update.UpdateController
import com.vishruth.linq.update.UpdatePlatform
import com.vishruth.linq.update.release
import com.vishruth.linq.ui.today.MessageType
import com.vishruth.linq.ui.today.TodayEvent
import com.vishruth.linq.ui.today.TodayViewModel
import com.vishruth.linq.ui.today.cards.FileCardState
import com.vishruth.linq.ui.today.cards.fileCardState
import com.vishruth.linq.ui.today.text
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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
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

    private fun TestScope.viewModel(
        sampleData: SampleData? = null,
        source: DeviceSource = DeviceSource.LAPTOP,
        transfers: TransferTracker? = null,
        imageClipboard: ImageClipboard? = null,
        fileSaver: FileSaver? = null,
        notices: Flow<String> = emptyFlow(),
        fileOpener: FileOpener? = null,
        fileImporter: FileImporter? = null,
        feed: Feed = Feed.TODAY,
        shiftClock: (() -> Unit)? = null,
        connectionError: StateFlow<ConnectionError?>? = null,
        findLaptop: (() -> Unit)? = null,
        updates: UpdateController? = null,
    ) = TodayViewModel(
        repository = repository,
        clipboard = clipboard,
        uriOpener = opener,
        clock = Clock { now },
        localSource = source,
        sampleData = sampleData,
        purgeScope = backgroundScope,
        connection = connection,
        requestSync = { syncRequests++ },
        transfers = transfers,
        imageClipboard = imageClipboard,
        fileSaver = fileSaver,
        notices = notices,
        fileOpener = fileOpener,
        fileImporter = fileImporter,
        feed = feed,
        zoneId = { "UTC" },
        shiftClock = shiftClock,
        connectionError = connectionError,
        findLaptop = findLaptop,
        updates = updates,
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

    private fun image(id: String, source: DeviceSource = DeviceSource.LAPTOP) = Item(
        id = id,
        createdAt = 1,
        source = source,
        type = ItemType.IMAGE,
        fileName = "$id.png",
        mimeType = "image/png",
        sizeBytes = 2_048,
        localPath = "$id/$id.png",
        syncStatus = SyncStatus.SYNCED,
        fileStatus = FileStatus.READY,
    )

    @Test
    fun fileCardStatesFollowTheFileTheSendAndTheTransfer() {
        val upload = TransferProgress(TransferDirection.UPLOAD, 10, 100)
        val download = TransferProgress(TransferDirection.DOWNLOAD, 10, 100)
        val cases = listOf(
            fileCardState(image("a"), null) to FileCardState.READY,
            fileCardState(image("a").copy(fileStatus = FileStatus.MISSING, localPath = null), download) to FileCardState.MISSING,
            fileCardState(image("a").copy(fileStatus = FileStatus.MISSING, localPath = null), null) to FileCardState.MISSING,
            fileCardState(image("a").copy(fileStatus = FileStatus.FAILED), null) to FileCardState.FAILED,
            fileCardState(image("a", DeviceSource.PHONE).copy(syncStatus = SyncStatus.PENDING), null) to FileCardState.PENDING,
            fileCardState(image("a", DeviceSource.PHONE).copy(syncStatus = SyncStatus.PENDING), upload) to FileCardState.PENDING,
            fileCardState(image("a", DeviceSource.PHONE).copy(syncStatus = SyncStatus.FAILED), null) to FileCardState.FAILED,
        )
        cases.forEachIndexed { index, (actual, expected) -> assertEquals(expected, actual, "case $index") }
    }

    @Test
    fun transfersAndFailuresReachTheState() = runTest {
        val tracker = TransferTracker(Clock { now })
        val vm = viewModel(transfers = tracker)
        tracker.start("a", TransferDirection.DOWNLOAD, 100)
        assertEquals(TransferProgress(TransferDirection.DOWNLOAD, 0, 100), vm.uiState.value.transfers["a"])
        tracker.finish("a")
        tracker.fail("a", "file_too_large")
        assertTrue(vm.uiState.value.transfers.isEmpty())
        assertEquals("file_too_large", vm.uiState.value.fileFailures["a"])
    }

    @Test
    fun retryOfAFailedDownloadMarksItMissingAndClearsTheFailure() = runTest {
        val tracker = TransferTracker(Clock { now })
        val failed = image("f").copy(fileStatus = FileStatus.FAILED, localPath = null)
        repository.insert(failed)
        tracker.fail("f", "unsupported_media_type")
        val vm = viewModel(source = DeviceSource.PHONE, transfers = tracker)
        vm.onEvent(TodayEvent.Retry(failed))
        assertEquals(FileStatus.MISSING, repository.get("f")?.fileStatus)
        assertEquals(SyncStatus.SYNCED, repository.get("f")?.syncStatus)
        assertTrue(vm.uiState.value.fileFailures.isEmpty())
        assertEquals(1, syncRequests)
    }

    @Test
    fun retryOfAFailedImageSendMarksItPending() = runTest {
        val failed = image("s", DeviceSource.PHONE).copy(syncStatus = SyncStatus.FAILED)
        repository.insert(failed)
        val vm = viewModel(source = DeviceSource.PHONE)
        vm.onEvent(TodayEvent.Retry(failed))
        assertEquals(SyncStatus.PENDING, repository.get("s")?.syncStatus)
        assertEquals(FileStatus.READY, repository.get("s")?.fileStatus)
    }

    @Test
    fun copyImageShowsCopiedOrTheError() = runTest {
        val copied = mutableListOf<String>()
        var result: AppResult<Unit> = AppResult.Success(Unit)
        val vm = viewModel(imageClipboard = { item -> copied += item.id; result })
        vm.onEvent(TodayEvent.CopyImage(image("a")))
        assertEquals(listOf("a"), copied)
        assertEquals(MessageType.IMAGE_COPIED, vm.uiState.value.message?.type)
        result = AppResult.Failure(AppError("busy"))
        vm.onEvent(TodayEvent.CopyImage(image("a")))
        assertEquals(MessageType.IMAGE_COPY_FAILED, vm.uiState.value.message?.type)
        val throwing = viewModel(imageClipboard = { error("boom") })
        throwing.onEvent(TodayEvent.CopyImage(image("a")))
        assertEquals(MessageType.IMAGE_COPY_FAILED, throwing.uiState.value.message?.type)
    }

    @Test
    fun saveShowsTheLocationOrTheErrorAndNothingWhenCancelled() = runTest {
        var result: SaveResult = SaveResult.Saved("C:\\Users\\me\\Downloads")
        val vm = viewModel(fileSaver = { result })
        vm.onEvent(TodayEvent.Save(image("a")))
        val saved = assertNotNull(vm.uiState.value.message)
        assertEquals(MessageType.SAVED, saved.type)
        assertEquals("Saved to C:\\Users\\me\\Downloads", saved.text())
        result = SaveResult.Saved("Downloads/Linq", "Report (1).pdf")
        vm.onEvent(TodayEvent.Save(image("a")))
        assertEquals("Saved Report (1).pdf to Downloads/Linq", vm.uiState.value.message?.text())
        vm.onEvent(TodayEvent.MessageShown(assertNotNull(vm.uiState.value.message).key))
        vm.onEvent(TodayEvent.MessageShown(saved.key))
        result = SaveResult.Cancelled
        vm.onEvent(TodayEvent.Save(image("a")))
        assertNull(vm.uiState.value.message)
        result = SaveResult.Failed
        vm.onEvent(TodayEvent.Save(image("a")))
        assertEquals(MessageType.SAVE_FAILED, vm.uiState.value.message?.type)
        result = SaveResult.PermissionDenied
        vm.onEvent(TodayEvent.Save(image("a")))
        assertEquals(Strings.SAVE_PERMISSION_DENIED, vm.uiState.value.message?.text())
    }

    @Test
    fun withoutPlatformSupportImageActionsDoNothing() = runTest {
        val vm = viewModel()
        vm.onEvent(TodayEvent.CopyImage(image("a")))
        vm.onEvent(TodayEvent.Save(image("a")))
        assertNull(vm.uiState.value.message)
    }

    @Test
    fun previewOpensAndCloses() = runTest {
        val vm = viewModel()
        vm.onEvent(TodayEvent.OpenPreview(image("a")))
        assertEquals("a", vm.uiState.value.previewItem?.id)
        vm.onEvent(TodayEvent.ClosePreview)
        assertNull(vm.uiState.value.previewItem)
    }

    @Test
    fun platformNoticesBecomeSnackbars() = runTest {
        val notices = MutableSharedFlow<String>(extraBufferCapacity = 1)
        val vm = viewModel(notices = notices)
        notices.emit(Strings.imageTooLarge(30))
        val message = assertNotNull(vm.uiState.value.message)
        assertEquals(MessageType.NOTICE, message.type)
        assertEquals("Image too large to send: 30 MB, limit 25 MB", message.text())
    }

    private fun fileItem(id: String, name: String) = image(id).copy(type = ItemType.FILE, fileName = name, mimeType = "application/pdf", localPath = "$id/$name")

    @Test
    fun openFileShowsWhyItCouldNotOpen() = runTest {
        var result: OpenResult = OpenResult.Opened
        val opened = mutableListOf<String>()
        val vm = viewModel(fileOpener = { item -> opened += item.id; result })
        vm.onEvent(TodayEvent.OpenFile(fileItem("f", "a.pdf")))
        assertEquals(listOf("f"), opened)
        assertNull(vm.uiState.value.message)
        val cases = listOf(
            OpenResult.NoApp to "No app can open this file",
            OpenResult.Blocked to "Linq does not open this type of file",
            OpenResult.Failed to "Could not open the file",
        )
        for ((outcome, text) in cases) {
            result = outcome
            vm.onEvent(TodayEvent.OpenFile(fileItem("f", "a.pdf")))
            assertEquals(text, vm.uiState.value.message?.text())
        }
        val throwing = viewModel(fileOpener = { error("boom") })
        throwing.onEvent(TodayEvent.OpenFile(fileItem("f", "a.pdf")))
        assertEquals(MessageType.OPEN_FILE_FAILED, throwing.uiState.value.message?.type)
    }

    @Test
    fun savingARiskyFileAsksFirstAndCancelSavesNothing() = runTest {
        val saved = mutableListOf<String>()
        val vm = viewModel(fileSaver = { item -> saved += item.id; SaveResult.Saved("C:\\Downloads", item.fileName) })
        val risky = fileItem("r", "invoice.pdf.exe")
        vm.onEvent(TodayEvent.Save(risky))
        assertEquals(risky, vm.uiState.value.riskySaveItem)
        assertTrue(saved.isEmpty())
        vm.onEvent(TodayEvent.DismissRiskySave)
        assertNull(vm.uiState.value.riskySaveItem)
        assertTrue(saved.isEmpty())

        vm.onEvent(TodayEvent.Save(risky))
        vm.onEvent(TodayEvent.ConfirmRiskySave)
        assertEquals(listOf("r"), saved)
        assertNull(vm.uiState.value.riskySaveItem)
        assertEquals("Saved invoice.pdf.exe to C:\\Downloads", vm.uiState.value.message?.text())

        vm.onEvent(TodayEvent.Save(fileItem("s", "report.pdf")))
        assertEquals(listOf("r", "s"), saved, "safe files are saved without asking")
        vm.onEvent(TodayEvent.ConfirmRiskySave)
        assertEquals(listOf("r", "s"), saved, "a stray confirm saves nothing")
    }

    @Test
    fun aFullDiskIsReportedWhenSaving() = runTest {
        val vm = viewModel(fileSaver = { SaveResult.NoSpace })
        vm.onEvent(TodayEvent.Save(fileItem("f", "a.pdf")))
        assertEquals("Not enough storage to save the file", vm.uiState.value.message?.text())
    }

    @Test
    fun addFilesIsOfferedOnlyWithAnImporter() = runTest {
        assertFalse(viewModel().uiState.value.canAddFiles)
        var picks = 0
        val importer = object : FileImporter {
            override val notices: Flow<String> = emptyFlow()

            override fun pickFiles() {
                picks++
            }

            override fun importPaths(paths: List<String>) = Unit
        }
        val vm = viewModel(fileImporter = importer)
        assertTrue(vm.uiState.value.canAddFiles)
        vm.onEvent(TodayEvent.AddFiles)
        assertEquals(1, picks)
    }

    @Test
    fun fileCardStatesMatchImageCards() {
        val file = fileItem("f", "a.pdf")
        assertEquals(FileCardState.READY, fileCardState(file, null))
        assertEquals(FileCardState.MISSING, fileCardState(file.copy(fileStatus = FileStatus.MISSING), null))
        assertEquals(FileCardState.FAILED, fileCardState(file.copy(fileStatus = FileStatus.FAILED), null))
        val importing = file.copy(source = DeviceSource.LAPTOP, syncStatus = SyncStatus.PENDING, fileStatus = FileStatus.MISSING)
        assertEquals(FileCardState.MISSING, fileCardState(importing, TransferProgress(TransferDirection.IMPORT, 5, 10)))
    }

    @Test
    fun historyFeedShowsOlderItemsGroupedByDayWithoutAddFiles() = runTest {
        val dayMillis = 24 * 3_600_000L
        repository.insert(item("today", DeviceSource.LAPTOP, now))
        repository.history.value = listOf(
            item("yesterday", DeviceSource.PHONE, now - dayMillis),
            item("older", DeviceSource.LAPTOP, now - 3 * dayMillis),
        )
        val importer = object : FileImporter {
            override val notices: Flow<String> = emptyFlow()

            override fun pickFiles() = Unit

            override fun importPaths(paths: List<String>) = Unit
        }
        val state = viewModel(feed = Feed.HISTORY, fileImporter = importer).uiState.value
        assertEquals(listOf("yesterday", "older"), state.items.map { it.id })
        assertEquals(listOf("Yesterday", "Dec 29, 1969"), state.groups.map { it.label })
        assertEquals(listOf(listOf("yesterday"), listOf("older")), state.groups.map { group -> group.items.map { it.id } })
        assertFalse(state.canAddFiles)

        val today = viewModel(fileImporter = importer).uiState.value
        assertEquals(listOf("today"), today.items.map { it.id })
        assertTrue(today.groups.isEmpty())
        assertTrue(today.canAddFiles)
    }

    @Test
    fun shiftClockIsOfferedOnlyWhenAvailable() = runTest {
        var shifts = 0
        val vm = viewModel(shiftClock = { shifts++ })
        assertTrue(vm.uiState.value.canShiftClock)
        vm.onEvent(TodayEvent.ShiftClock)
        assertEquals(1, shifts)

        val plain = viewModel()
        assertFalse(plain.uiState.value.canShiftClock)
        plain.onEvent(TodayEvent.ShiftClock)
        assertEquals(1, shifts)
    }

    @Test
    fun aDeniedFolderIsReportedWhenSaving() = runTest {
        val vm = viewModel(fileSaver = { SaveResult.AccessDenied })
        vm.onEvent(TodayEvent.Save(fileItem("f", "a.pdf")))
        assertEquals(Strings.SAVE_ACCESS_DENIED, vm.uiState.value.message?.text())
    }

    @Test
    fun theConnectionProblemShowsOnlyWhileDisconnectedAndCanSearchAgain() = runTest {
        val error = MutableStateFlow<ConnectionError?>(ConnectionError.HOST_UNREACHABLE)
        var searches = 0
        val vm = viewModel(source = DeviceSource.PHONE, connectionError = error, findLaptop = { searches++ })
        assertEquals(ConnectionError.HOST_UNREACHABLE, vm.uiState.value.visibleConnectionError)
        assertTrue(vm.uiState.value.canFindLaptop)
        vm.onEvent(TodayEvent.FindLaptop)
        assertEquals(1, searches)

        connection.value = ConnectionState.CONNECTED
        assertNull(vm.uiState.value.visibleConnectionError)
        connection.value = ConnectionState.OFFLINE
        error.value = null
        assertNull(vm.uiState.value.visibleConnectionError)

        val desktop = viewModel()
        assertNull(desktop.uiState.value.visibleConnectionError)
        assertFalse(desktop.uiState.value.canFindLaptop)
    }

    @Test
    fun theUpdatePillAppearsOnlyAfterACheckFoundANewerReleaseAndCanBeDismissed() = runTest {
        val settings = FakeUpdateSettings()
        val updateOpener = RecordingUriOpener()
        var result: UpdateCheckResult = UpdateCheckResult.UpToDate(release("v1.0.1"))
        val updates = UpdateController({ result }, settings, Clock { now }, backgroundScope, updateOpener, UpdatePlatform.ANDROID, "1.0.1")
        val vm = viewModel(updates = updates)
        runCurrent()
        assertNull(vm.uiState.value.updateRelease, "no pill before any check")

        updates.check()
        runCurrent()
        assertNull(vm.uiState.value.updateRelease, "no pill when up to date")

        result = UpdateCheckResult.Available(release("v1.2.0"))
        updates.check()
        runCurrent()
        assertEquals("v1.2.0", vm.uiState.value.updateRelease?.tag)

        vm.onEvent(TodayEvent.OpenUpdate)
        assertEquals(listOf("https://github.com/VISP06/Linq/releases/download/v1.2.0/Linq-android.apk"), updateOpener.opened)

        vm.onEvent(TodayEvent.DismissUpdate)
        runCurrent()
        assertNull(vm.uiState.value.updateRelease)
        assertEquals("v1.2.0", settings.dismissedUpdateTag.value)

        val history = viewModel(feed = Feed.HISTORY)
        assertNull(history.uiState.value.updateRelease, "History never shows the pill")
    }
}