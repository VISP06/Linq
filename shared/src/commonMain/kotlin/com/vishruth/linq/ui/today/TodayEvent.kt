package com.vishruth.linq.ui.today

import com.vishruth.linq.model.FeedFilter
import com.vishruth.linq.model.Item

sealed interface TodayEvent {
    data class InputChanged(val text: String) : TodayEvent

    data object Send : TodayEvent

    data class FilterSelected(val filter: FeedFilter) : TodayEvent

    data class CopyText(val item: Item) : TodayEvent

    data class OpenLink(val item: Item) : TodayEvent

    data class Delete(val item: Item) : TodayEvent

    data class UndoDelete(val itemId: String) : TodayEvent

    /** Sends a FAILED item again. */
    data class Retry(val item: Item) : TodayEvent

    data class MessageShown(val key: Long) : TodayEvent

    data object AddSampleItems : TodayEvent

    data object ClearAll : TodayEvent
}
