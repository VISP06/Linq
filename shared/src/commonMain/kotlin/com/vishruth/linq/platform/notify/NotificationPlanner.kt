package com.vishruth.linq.platform.notify

import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.format.formatFileSize

/**
 * One notification for one incoming item. [notificationId] is stable for the item id. [isImage] items get a
 * "Copy image" action instead of "Copy"; [isFile] items get no copy action.
 */
data class ItemNotification(
    val notificationId: Int,
    val itemId: String,
    val title: String,
    val preview: String,
    val bigText: String,
    val linkUrl: String?,
    val isImage: Boolean = false,
    val isFile: Boolean = false,
)

/**
 * What to post for one incoming batch. Either [items] (1 to 3 new items) or a [summaryCount] (more than 3), plus
 * the item notifications to remove so at most [NotificationPlanner.MAX_ACTIVE] stay, and the resulting active ids
 * (newest first). [showGroupSummary] is true when two or more item notifications remain, so they bundle.
 */
data class NotificationPlan(
    val items: List<ItemNotification> = emptyList(),
    val summaryCount: Int? = null,
    val cancelIds: List<Int> = emptyList(),
    val activeIds: List<Int> = emptyList(),
    val showGroupSummary: Boolean = false,
) {
    val isEmpty: Boolean get() = items.isEmpty() && summaryCount == null && cancelIds.isEmpty()
}

/** Decides which notifications to show for incoming items. Pure, so it can be tested without Android. */
object NotificationPlanner {
    const val MAX_INDIVIDUAL = 3
    const val MAX_ACTIVE = 5
    const val PREVIEW_LENGTH = 100
    const val BIG_TEXT_LENGTH = 500

    /** Ids below this are reserved for fixed notifications (service, summaries). */
    const val FIRST_ITEM_ID = 1_000
    private const val ITEM_ID_RANGE = 1_000_000_000

    /**
     * @param activeIds item notifications currently shown, newest first.
     * @param appInForeground nothing is shown while the user is looking at the app.
     */
    fun plan(
        items: List<Item>,
        laptopName: String,
        appInForeground: Boolean,
        activeIds: List<Int>,
    ): NotificationPlan {
        val texts = items.filter { !it.isDeleted && it.type in NOTIFIED_TYPES && (!it.isFile || it.fileStatus == FileStatus.READY) }
        if (appInForeground || texts.isEmpty()) return NotificationPlan(activeIds = activeIds)
        if (texts.size > MAX_INDIVIDUAL) {
            return NotificationPlan(summaryCount = texts.size, activeIds = activeIds, showGroupSummary = activeIds.size >= 2)
        }
        val newest = texts.sortedByDescending { it.createdAt }.map { it.toNotification(laptopName) }
        val combined = (newest.map { it.notificationId } + activeIds).distinct()
        val kept = combined.take(MAX_ACTIVE)
        return NotificationPlan(
            items = newest,
            cancelIds = combined.drop(MAX_ACTIVE),
            activeIds = kept,
            showGroupSummary = kept.size >= 2,
        )
    }

    /** A stable notification id for [itemId], never below [FIRST_ITEM_ID]. */
    fun notificationIdFor(itemId: String): Int = FIRST_ITEM_ID + (itemId.hashCode() and Int.MAX_VALUE) % ITEM_ID_RANGE

    /** Collapses whitespace and cuts [text] to [max] characters, ending with an ellipsis when cut. */
    fun truncate(text: String, max: Int, singleLine: Boolean): String {
        val cleaned = if (singleLine) text.trim().replace(Regex("\\s+"), " ") else text.trim()
        return if (cleaned.length <= max) cleaned else cleaned.take(max - 1).trimEnd() + "\u2026"
    }

    private fun Item.toNotification(laptopName: String): ItemNotification {
        if (type == ItemType.IMAGE || type == ItemType.FILE) return toFileNotification(laptopName)
        val content = text.orEmpty()
        return ItemNotification(
            notificationId = notificationIdFor(id),
            itemId = id,
            title = Strings.fromLaptop(laptopName),
            preview = truncate(content, PREVIEW_LENGTH, singleLine = true),
            bigText = truncate(content, BIG_TEXT_LENGTH, singleLine = false),
            linkUrl = if (type == ItemType.LINK) content.trim() else null,
        )
    }

    /**
     * Title "Image from <laptop>" or "File from <laptop>", text = file name and size. No big-picture style (no
     * decoding here). Files get no copy action.
     */
    private fun Item.toFileNotification(laptopName: String): ItemNotification {
        val isImage = type == ItemType.IMAGE
        val fallback = if (isImage) Strings.IMAGE_FALLBACK_NAME else Strings.FILE_FALLBACK_NAME
        val name = truncate(fileName ?: fallback, PREVIEW_LENGTH, singleLine = true)
        val details = listOfNotNull(name, sizeBytes?.let(::formatFileSize)).joinToString(", ")
        return ItemNotification(
            notificationId = notificationIdFor(id),
            itemId = id,
            title = if (isImage) Strings.imageFromLaptop(laptopName) else Strings.fileFromLaptop(laptopName),
            preview = details,
            bigText = details,
            linkUrl = null,
            isImage = isImage,
            isFile = !isImage,
        )
    }

    private val NOTIFIED_TYPES = setOf(ItemType.TEXT, ItemType.LINK, ItemType.IMAGE, ItemType.FILE)
}
