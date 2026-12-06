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

    /** Sends (or downloads) a FAILED item again. */
    data class Retry(val item: Item) : TodayEvent

    data class CopyImage(val item: Item) : TodayEvent

    /** Saves an image or file; a file that can run code asks first ([ConfirmRiskySave]). */
    data class Save(val item: Item) : TodayEvent

    data object ConfirmRiskySave : TodayEvent

    data object DismissRiskySave : TodayEvent

    data class OpenFile(val item: Item) : TodayEvent

    /** Desktop: the Add files button. */
    data object AddFiles : TodayEvent

    data class OpenPreview(val item: Item) : TodayEvent

    data object ClosePreview : TodayEvent

    data class MessageShown(val key: Long) : TodayEvent

    data object AddSampleItems : TodayEvent

    data object ClearAll : TodayEvent

    /** Debug: move the app clock forward by one day. */
    data object ShiftClock : TodayEvent

    /** Phone: "Find my laptop again" in the connection banner. */
    data object FindLaptop : TodayEvent

    /** The top bar's "Update" pill: opens the newer release in the browser. */
    data object OpenUpdate : TodayEvent

    /** Hides the "Update" pill for this release (it comes back for a newer one). */
    data object DismissUpdate : TodayEvent
}
