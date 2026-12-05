package com.vishruth.linq.ui.today

import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.FeedFilter
import com.vishruth.linq.model.Item

enum class MessageType { COPIED, COPY_FAILED, OPEN_FAILED, TEXT_TOO_LARGE, DELETED, ERROR }

/** One-shot message shown as a snackbar. [key] is unique per message; [itemId] is set for [MessageType.DELETED]. */
data class UiMessage(val key: Long, val type: MessageType, val itemId: String? = null)

data class TodayUiState(
    val items: List<Item> = emptyList(),
    val isLoaded: Boolean = false,
    val filter: FeedFilter = FeedFilter.ALL,
    val inputText: String = "",
    val connection: ConnectionState = ConnectionState.OFFLINE,
    val message: UiMessage? = null,
    val debugToolsEnabled: Boolean = false,
    val showSyncStatus: Boolean = false,
)
