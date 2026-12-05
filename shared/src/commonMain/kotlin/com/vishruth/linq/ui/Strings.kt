package com.vishruth.linq.ui

import com.vishruth.linq.core.Constants

/** All user-facing strings live here so they are easy to change. */
object Strings {
    const val APP_NAME = Constants.APP_NAME

    const val HISTORY = "History"
    const val SETTINGS = "Settings"
    const val BACK = "Back"
    const val MORE_OPTIONS = "More options"
    const val HISTORY_PLACEHOLDER = "History is coming in M11."
    const val SETTINGS_PLACEHOLDER = "Settings are coming in M12."

    const val CONNECTED = "Connected"
    const val SEARCHING = "Searching"
    const val OFFLINE = "Offline"
    const val QUEUED = "Queued"

    const val FILTER_ALL = "All"
    const val FILTER_PHONE = "Phone"
    const val FILTER_LAPTOP = "Laptop"

    const val EMPTY_FEED = "Nothing yet. Type below or share something from your phone."
    const val INPUT_HINT = "Type or paste something"
    const val SEND = "Send"

    const val PHONE = "Phone"
    const val LAPTOP = "Laptop"
    const val DELETE = "Delete"
    const val COPY = "Copy"
    const val OPEN = "Open"
    const val SAVE = "Save"
    const val COPY_IMAGE = "Copy image"
    const val SHOW_MORE = "Show more"
    const val SHOW_LESS = "Show less"
    const val IMAGE_PREVIEW = "Image preview"
    const val FILE_ICON = "File"
    const val COMING_IN_M8 = "Coming in M8"
    const val COMING_IN_M9 = "Coming in M9"

    const val JUST_NOW = "just now"

    const val COPIED = "Copied"
    const val COPY_FAILED = "Could not copy"
    const val OPEN_FAILED = "Could not open the link"
    const val TEXT_TOO_LARGE = "Text is too large, max 1 MB"
    const val DELETED = "Deleted"
    const val UNDO = "Undo"
    const val GENERIC_ERROR = "Something went wrong"

    const val ADD_SAMPLE_ITEMS = "Add sample items"
    const val CLEAR_ALL = "Clear all"

    fun minutesAgo(minutes: Long) = "$minutes min ago"

    fun hoursAgo(hours: Long) = "$hours h ago"

    fun daysAgo(days: Long) = "$days d ago"
}
