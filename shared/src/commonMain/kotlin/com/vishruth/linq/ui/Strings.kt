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
    const val SETTINGS_MORE_LATER = "More settings are coming in M12."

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

    const val PAIR_A_PHONE = "Pair a phone"
    const val PAIR_INTRO = "Start pairing, then enter the PIN and one of the addresses below in Linq on your phone."
    const val START_PAIRING = "Start pairing"
    const val CANCEL = "Cancel"
    const val PIN_LABEL = "PIN"
    const val CONNECTION_ADDRESS = "Address"
    const val NO_ADDRESSES = "No Wi-Fi address found. Check that this computer is connected to a network."
    const val EMULATOR_HINT = "Android emulator on this computer: use 10.0.2.2"
    const val COPY_PIN_AND_ADDRESS = "Copy PIN and address"
    const val PIN_EXPIRED_MESSAGE = "The PIN expired. Start pairing again."
    const val PAIRED_DEVICES = "Paired phones"
    const val NO_PAIRED_DEVICES = "No phones paired yet."
    const val UNPAIR = "Unpair"
    const val UNPAIR_CONFIRM_TITLE = "Unpair this phone?"
    const val SERVER_STARTING = "Server is starting"
    const val SERVER_STOPPED = "Server is stopped"
    const val PAIRING_UNAVAILABLE = "Pairing is done from Linq on your computer."

    fun minutesAgo(minutes: Long) = "$minutes min ago"

    fun hoursAgo(hours: Long) = "$hours h ago"

    fun daysAgo(days: Long) = "$days d ago"

    fun pairedWith(deviceName: String) = "Paired with $deviceName"

    fun pinExpiresIn(seconds: Int) = "Expires in ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

    fun serverRunning(port: Int) = "Server running on port $port"

    fun serverFailed(message: String) = "Server could not start: $message"

    fun unpairConfirmText(deviceName: String) = "$deviceName will need to pair again to sync."

    fun lastSeen(relative: String) = "Last seen $relative"

    fun pinAndAddress(pin: String, address: String) = "PIN $pin, address $address"
}
