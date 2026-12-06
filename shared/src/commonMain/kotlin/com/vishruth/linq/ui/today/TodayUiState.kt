package com.vishruth.linq.ui.today

import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.FeedFilter
import com.vishruth.linq.model.Item
import com.vishruth.linq.net.ConnectionError
import com.vishruth.linq.net.client.TransferProgress
import com.vishruth.linq.ui.history.DayGroup
import com.vishruth.linq.update.LatestRelease

enum class MessageType {
    COPIED,
    COPY_FAILED,
    OPEN_FAILED,
    TEXT_TOO_LARGE,
    DELETED,
    ERROR,
    IMAGE_COPIED,
    IMAGE_COPY_FAILED,
    SAVED,
    SAVE_FAILED,
    SAVE_PERMISSION_DENIED,
    SAVE_ACCESS_DENIED,
    SAVE_NO_SPACE,
    OPEN_FILE_NO_APP,
    OPEN_FILE_BLOCKED,
    OPEN_FILE_FAILED,

    /** A message from the platform (clipboard watcher); the text is in [UiMessage.detail]. */
    NOTICE,
}

/**
 * One-shot message shown as a snackbar. [key] is unique per message; [itemId] is set for [MessageType.DELETED];
 * [detail] is the save location (and [fileName] the saved name) for [MessageType.SAVED]
 * or the text for [MessageType.NOTICE].
 */
data class UiMessage(
    val key: Long,
    val type: MessageType,
    val itemId: String? = null,
    val detail: String? = null,
    val fileName: String? = null,
)

data class TodayUiState(
    val items: List<Item> = emptyList(),
    val isLoaded: Boolean = false,
    val filter: FeedFilter = FeedFilter.ALL,
    val inputText: String = "",
    val connection: ConnectionState = ConnectionState.OFFLINE,
    val message: UiMessage? = null,
    val debugToolsEnabled: Boolean = false,
    val showSyncStatus: Boolean = false,
    val transfers: Map<String, TransferProgress> = emptyMap(),
    val fileFailures: Map<String, String> = emptyMap(),
    val previewItem: Item? = null,
    /** A file that can run code, waiting for the user to confirm Save. */
    val riskySaveItem: Item? = null,
    /** Desktop: the input bar shows the Add files button. */
    val canAddFiles: Boolean = false,
    /** History only: [items] grouped by local day, newest day first. */
    val groups: List<DayGroup> = emptyList(),
    /** Debug builds: the "Shift clock +1 day" menu entry. */
    val canShiftClock: Boolean = false,
    /** Phone: why the laptop cannot be reached right now (shown above the feed while not connected). */
    val connectionError: ConnectionError? = null,
    /** Phone: the banner offers "Find my laptop again". */
    val canFindLaptop: Boolean = false,
    /** A newer release found by an update check that the user has not dismissed: the top bar shows an "Update" pill. */
    val updateRelease: LatestRelease? = null,
) {
    /** The banner shows only while disconnected, so a stale error never sits above a working feed. */
    val visibleConnectionError: ConnectionError? get() = connectionError.takeIf { connection != ConnectionState.CONNECTED }
}
