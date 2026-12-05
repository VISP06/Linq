package com.vishruth.linq.ui.today

import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.FeedFilter
import com.vishruth.linq.model.Item
import com.vishruth.linq.net.client.TransferProgress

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

    /** A message from the platform (clipboard watcher); the text is in [UiMessage.detail]. */
    NOTICE,
}

/**
 * One-shot message shown as a snackbar. [key] is unique per message; [itemId] is set for [MessageType.DELETED];
 * [detail] is the save location for [MessageType.SAVED]
 * or the text for [MessageType.NOTICE].
 */
data class UiMessage(val key: Long, val type: MessageType, val itemId: String? = null, val detail: String? = null)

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
)
