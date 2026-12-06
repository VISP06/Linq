package com.vishruth.linq.ui

import com.vishruth.linq.app.AppRole
import com.vishruth.linq.core.Constants
import com.vishruth.linq.model.ConnectionState

/** All user-facing strings live here so they are easy to change. */
object Strings {
    const val APP_NAME = Constants.APP_NAME

    const val HISTORY = "History"
    const val TODAY = "Today"
    const val YESTERDAY = "Yesterday"
    const val HISTORY_EMPTY = "Nothing older than today yet. Items are kept for 7 days."
    val MONTHS = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    const val SHIFT_CLOCK = "Shift clock +1 day"
    const val APPEARANCE = "Appearance"
    const val REDUCE_TRANSPARENCY = "Reduce transparency"
    const val REDUCE_TRANSPARENCY_HELP = "Solid panels instead of frosted glass, and no blur."
    const val REDUCE_MOTION = "Reduce motion"
    const val REDUCE_MOTION_HELP = "No scaling, springs or fades. Changes happen at once."
    const val STORAGE = "Storage"
    const val CLEAR_ALL_DATA = "Clear all items"
    const val CLEAR_ALL_TITLE = "Clear all items?"
    const val CLEAR_ALL_TEXT = "This removes every item and file from this device, including items not sent yet. Your other device keeps its copies."
    const val CLEAR = "Clear"
    const val CLEARED = "All items cleared"
    const val STORAGE_HELP = "Items and files older than 7 days are removed automatically."
    const val START_WITH_WINDOWS_TITLE = "Start with Windows"
    const val START_WITH_WINDOWS_HELP = "Starts Linq in the tray when you sign in to Windows."
    const val AUTOSTART_FAILED = "Could not change the startup shortcut"
    const val AUTOSTART_NOT_INSTALLED = "Available in the installed app (not when Linq runs from Gradle or the IDE)."
    const val AUTOSTART_NO_FOLDER = "The Windows Startup folder could not be found."
    const val SETTINGS = "Settings"
    const val ABOUT_AND_UPDATES = "About and updates"
    const val CHECK_FOR_UPDATES = "Check for updates"
    const val CHECKING_FOR_UPDATES = "Checking for updates..."
    const val GET_LATEST_RELEASE = "Get latest release"
    const val TRY_AGAIN = "Try again"
    const val UPDATE_OFFLINE = "Could not reach GitHub. Check your internet connection and try again."
    const val UPDATE_RATE_LIMITED = "GitHub is limiting requests right now. Try again in a while."
    const val UPDATE_NO_RELEASE = "No release has been published yet."
    const val UPDATE_INVALID = "GitHub sent an answer Linq could not read. Try again later."
    const val AUTO_CHECK_UPDATES = "Check for updates automatically"
    const val AUTO_CHECK_UPDATES_HELP = "At most once a day, when Linq starts."
    const val UPDATE_PRIVACY = "Checking asks GitHub for the latest release, nothing else. No account, device id or item is sent."
    const val DEBUG_APK_NOTE = "If you installed a debug build, uninstall it before installing the release APK."
    const val DISMISS_UPDATE = "Dismiss update"
    const val BACK = "Back"
    const val MORE_OPTIONS = "More options"

    const val CONNECTED = "Connected"
    const val SEARCHING = "Connecting"
    const val WAITING_FOR_PHONE = "Waiting for phone"
    const val ONLINE = "Online now"
    const val WAITING_TO_SEND = "Waiting to send"
    const val NOT_SENT = "Not sent"
    const val RETRY = "Retry"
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
    const val IMAGE_COPIED = "Image copied"
    const val IMAGE_COPY_FAILED = "Could not copy the image"
    const val SAVE_FAILED = "Could not save the file"
    const val DOWNLOADING = "Receiving..."
    const val UPLOADING = "Sending..."
    const val ADDING = "Adding..."
    const val ADD_FILES = "Add files"
    const val DROP_FILES = "Drop files to send"
    const val OPEN_FILE_NO_APP = "No app can open this file"
    const val OPEN_FILE_BLOCKED = "Linq does not open this type of file"
    const val OPEN_FILE_FAILED = "Could not open the file"
    const val SAVE_NO_SPACE = "Not enough storage to save the file"
    const val RISKY_SAVE_TITLE = "Save this file?"
    const val RISKY_SAVE_TEXT = "This type of file can run code on your device. Save anyway?"
    const val SAVE_ANYWAY = "Save anyway"
    const val FOLDERS_NOT_SUPPORTED = "Folders are not supported"
    const val DOWNLOADS_LINQ = "Downloads/Linq"
    const val PICK_FILES_TITLE = "Add files to Linq"
    const val IMAGE_FAILED = "The image could not be transferred"
    const val FAILURE_TOO_LARGE = "Too large (max 25 MB)"
    const val FAILURE_NOT_AN_IMAGE = "Not a supported image"
    const val FAILURE_NO_STORAGE = "Not enough storage"
    const val FAILURE_EMPTY = "Empty files cannot be sent"
    const val FILE_FAILED = "The file could not be transferred"
    const val CLOSE = "Close"
    const val SAVE_DIALOG_TITLE = "Save a copy"
    const val FILE_TYPE_PNG = "PNG image"
    const val FILE_TYPE_JPEG = "JPEG image"
    const val FILE_TYPE_WEBP = "WebP image"
    const val FILE_TYPE_GIF = "GIF image"
    const val FILE_TYPE_BMP = "BMP image"
    const val FILE_TYPE_PDF = "PDF document"
    const val FILE_TYPE_ALL = "All files"
    const val IMAGE_FALLBACK_NAME = "Image"
    const val FILE_FALLBACK_NAME = "File"
    const val SAVE_PERMISSION_DENIED = "Storage permission is needed to save"
    const val SAVE_ACCESS_DENIED = "Windows did not allow saving in that folder. Pick another folder."
    const val PICTURES_LINQ = "Pictures/Linq"
    const val SHOW_LESS = "Show less"
    const val IMAGE_PREVIEW = "Image preview"
    const val OPEN_PREVIEW = "Open preview"
    const val USE_THIS_LAPTOP = "Use this laptop"
    const val FILE_ICON = "File"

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
    const val OK = "OK"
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
    const val PAIRING_TITLE = "Connect to your laptop"
    const val PAIRING_EXPLANATION =
        "Open Linq on your laptop, go to Settings -> Pair a phone, then enter the address and PIN shown there."
    const val LAPTOP_ADDRESS = "Laptop address"
    const val LAPTOP_ADDRESS_HINT = "e.g. 192.168.1.5 or 10.0.2.2 on the emulator"
    const val PORT = "Port"
    const val PIN_FIELD = "6-digit PIN"
    const val USE_EMULATOR_ADDRESS = "Use emulator address"
    const val TEST_CONNECTION = "Test connection"
    const val PAIR = "Pair"
    const val REVOKED_NOTICE = "This phone was unpaired from the laptop"
    const val ADDRESS_BLANK = "Enter the laptop address"
    const val ADDRESS_INVALID = "This does not look like an address. Use something like 192.168.1.5"
    const val ADDRESS_SCHEME = "Use the plain address, without https://"
    const val PORT_INVALID = "Port must be a number from 1 to 65535"
    const val ERROR_UNREACHABLE =
        "Cannot reach the laptop. Check that Linq is running there and both devices are on the same Wi-Fi."
    const val ERROR_TIMEOUT = "The laptop did not answer in time. Check the address and the Wi-Fi."
    const val ERROR_WRONG_PIN = "Wrong PIN. Check the PIN on the laptop and try again."
    const val ERROR_PIN_EXPIRED = "The PIN has expired. Tap Start pairing again on the laptop."
    const val ERROR_UNAUTHORIZED = "The laptop no longer accepts this phone. Pair again."
    const val ERROR_RATE_LIMITED = "Too many attempts. Wait a minute and try again."
    const val ERROR_NOT_LINQ = "Something answered at this address, but it is not Linq."
    const val ERROR_SERVER = "The laptop reported an error. Try again."
    const val ERROR_UNKNOWN = "Something went wrong. Try again."

    const val PAIRED_LAPTOP = "Paired laptop"
    const val UNPAIR_THIS_PHONE = "Unpair this phone"
    const val UNPAIR_PHONE_CONFIRM_TITLE = "Unpair this phone?"
    const val UNPAIR_PHONE_CONFIRM_TEXT = "Items stay on this phone, but nothing syncs until you pair again."
    const val DEVICE_NAME = "Device name"
    const val DEVICE_NAME_HELP = "Shown on the laptop. Used the next time you pair."
    const val DEVICE_NAME_BLANK = "Enter a name"
    const val DEVICE_NAME_SAVED = "Name saved"
    const val SAVE_NAME = "Save"

    const val SHARE_SENT = "Sent to Linq"
    const val SHARE_SAVED_OFFLINE = "Saved, will send when your laptop is reachable"
    const val SHARE_NOTHING = "Nothing to send"
    const val SHARE_TOO_LARGE = "Text is too large to send, max 1 MB"
    const val SHARE_READ_FAILED = "Could not read the shared file"
    const val SHARE_EMPTY = "Empty files cannot be sent"
    const val SHARE_PAIR_FIRST = "Pair with your laptop first"

    const val CHANNEL_SYNC_NAME = "Sync status"
    const val CHANNEL_SYNC_DESCRIPTION = "The ongoing notification that keeps Linq connected to your laptop."
    const val CHANNEL_INCOMING_NAME = "Incoming items"
    const val CHANNEL_INCOMING_DESCRIPTION = "Text and links your laptop sends to this phone."
    const val SYNC_LOOKING = "Looking for your laptop..."
    const val SYNC_NOT_PAIRED = "Not paired"
    const val NOTIFICATION_PUBLIC = "New item from your laptop"
    const val NOTIFICATION_COPY = "Copy"
    const val NOTIFICATION_OPEN = "Open"

    const val NOTIFICATION_PROMPT_TITLE = "Get notified"
    const val NOTIFICATION_PROMPT_TEXT =
        "Allow notifications so Linq can show what your laptop sends, with a Copy button, while the app is closed."
    const val NOTIFICATION_PROMPT_ALLOW = "Allow"
    const val NOT_NOW = "Not now"

    const val START_ON_BOOT = "Start when phone boots"
    const val START_ON_BOOT_HELP = "Reconnect to your laptop after the phone restarts."
    const val BATTERY_OPTIMIZATION = "Battery optimization"
    const val BATTERY_OPTIMIZATION_HELP =
        "If items arrive late while the phone sleeps, set Linq to \"Unrestricted\" or \"Not optimized\" here."
    const val OPEN_SETTINGS = "Open settings"
    const val NOTIFICATIONS_OFF = "Notifications are off"
    const val NOTIFICATIONS_OFF_HELP = "Sync still works, but you will not see items from your laptop until you turn them on."
    const val TURN_ON = "Turn on"

    const val CLIPBOARD = "Clipboard"
    const val CAPTURE_CLIPBOARD = "Capture my clipboard and send it to my phone"
    const val CAPTURE_CLIPBOARD_HELP = "Text, links and images you copy on this computer appear in Linq and on your phone."
    const val DISCOVERY = "Discovery"
    const val LAPTOPS_ON_NETWORK = "Laptops on this network"
    const val NO_LAPTOPS_FOUND = "No laptops found. On an emulator or a hotspot, enter the address manually."
    const val FIND_LAPTOP_AGAIN = "Find my laptop again"
    const val SAVED_ADDRESS = "Saved address"
    const val LAST_ERROR = "Last problem"
    const val ERROR_HOST_UNREACHABLE = "The laptop does not answer at the saved address and was not found on this network"
    const val ERROR_WRONG_SERVER = "A device answered as your laptop but could not prove it, so it was ignored"
    const val ERROR_NETWORK_LOST = "This phone has no network connection"
    const val ERROR_NOT_PAIRED = "Not paired"
    const val LOCAL_NETWORK_DENIED = "Linq needs the Nearby devices permission to reach your laptop on the local network."
    const val DISCOVERABLE = "Let my phone find this laptop automatically"
    const val DISCOVERABLE_HELP = "Announces this laptop on the local network (mDNS) so a paired phone finds it again after the address changes. No secrets are announced."
    const val ADVERTISER_OFF = "Not announced on the network"
    const val AUTO_COPY = "Copy items from my phone to my clipboard automatically"
    const val AUTO_COPY_HELP = "A text, link or image sent from your phone is ready to paste right away."
    const val CAPTURE_PAUSED = "Capture is paused"
    const val CAPTURE_PAUSED_HELP = "Paused from the tray icon. Things you copy now are not sent."
    const val RESUME = "Resume"

    const val TRAY_OPEN = "Open Linq"
    const val TRAY_PAUSE = "Pause capture"
    const val TRAY_RESUME = "Resume capture"
    const val TRAY_QUIT = "Quit"
    const val TRAY_PHONE_CONNECTED = "Phone connected"
    const val TRAY_SERVER_OFFLINE = "Server offline"

    fun advertisingOn(addresses: List<String>) = "Announced on " + addresses.joinToString(", ")

    fun advertiserFailed(reason: String) = "Could not announce this laptop: $reason"

    fun hostAndPort(host: String, port: Int) = "$host:$port"

    fun dayHeader(month: String, day: Int, year: Int?) = if (year == null) "$month $day" else "$month $day, $year"

    fun storageUsed(size: String) = "$size used on this device"

    fun savedTo(location: String) = "Saved to $location"

    fun savedFileTo(fileName: String, location: String) = "Saved $fileName to $location"

    fun fileTooLarge(fileName: String) = "File too large, max 25 MB: $fileName"

    fun fileEmpty(fileName: String) = "Empty file skipped: $fileName"

    fun fileUnreadable(fileName: String) = "Could not read $fileName"

    /** A save dialog type entry, for example "PNG image (*.png)". */
    fun fileTypeFilter(label: String, spec: String) = "$label ($spec)"

    fun fileTypeGeneric(extension: String) = "$extension file"

    fun pastedImageName(time: String) = "Pasted image $time.png"

    fun imageMeta(width: Int?, height: Int?, size: String?) =
        listOfNotNull(if (width != null && height != null) "${width}x$height" else null, size).joinToString(", ")

    /** User-facing text for a transfer failure code from the protocol. */
    fun transferFailure(code: String?, isImage: Boolean = true) = when (code) {
        "file_too_large", "payload_too_large" -> FAILURE_TOO_LARGE
        "unsupported_media_type" -> FAILURE_NOT_AN_IMAGE
        "insufficient_storage" -> FAILURE_NO_STORAGE
        "empty_file" -> FAILURE_EMPTY
        else -> if (isImage) IMAGE_FAILED else FILE_FAILED
    }

    fun imageTooLarge(megabytes: Long) = "Image too large to send: $megabytes MB, limit 25 MB"

    fun imageTooManyPixels(megapixels: Long) = "Image too large to send: $megapixels megapixels, limit 100"

    fun appVersion(version: String) = "Version $version"

    fun upToDate(version: String) = "You have the latest version ($version)."

    fun updateAvailable(version: String) = "Version $version is available."

    fun cannotCompareUpdate(tag: String) = "The latest release is $tag, but Linq could not compare it with this version."

    fun updateServerError(status: Int?) = if (status == null) "GitHub answered with an error. Try again later." else "GitHub answered with an error (HTTP $status). Try again later."

    fun updatePill(version: String) = "Update v$version"

    fun updatePillDescription(version: String) = "Version $version is available. Opens the release."

    fun connectionStatus(label: String) = "Connection: $label"

    fun trayTooltip(status: String) = "$APP_NAME - $status"

    fun fromLaptop(laptopName: String) = "From $laptopName"

    fun imageFromLaptop(laptopName: String) = "Image from $laptopName"

    fun fileFromLaptop(laptopName: String) = "File from $laptopName"

    fun newItemsFromLaptop(count: Int) = "$count new items from your laptop"

    fun connectedTo(laptopName: String) = "Connected to $laptopName"

    fun connectedAt(laptopName: String, host: String, port: Int) = "Connected to $laptopName ($host:$port)"

    fun offlineWaiting(count: Int) = if (count == 0) OFFLINE else "Offline, $count ${if (count == 1) "item" else "items"} waiting"

    fun minutesAgo(minutes: Long) = "$minutes min ago"

    fun hoursAgo(hours: Long) = "$hours h ago"

    fun daysAgo(days: Long) = "$days d ago"

    fun pairedWith(deviceName: String) = "Paired with $deviceName"

    fun pinExpiresIn(seconds: Int) = "Expires in ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

    fun serverRunning(port: Int) = "Server running on port $port"

    fun serverFailed(message: String) = "Server could not start: $message"

    fun unpairConfirmText(deviceName: String) = "$deviceName will need to pair again to sync."

    fun lastSeen(relative: String) = "Last seen $relative"

    fun foundLinq(deviceName: String) = "Found Linq on $deviceName"

    fun lockedOut(seconds: Int) = "Too many wrong PINs. Try again in $seconds s."

    fun deviceNameTooLong(max: Int) = "Use at most $max characters"

    /** The chip text. On the laptop, "searching" means the server runs but no phone is connected. */
    fun connectionLabel(state: ConnectionState, role: AppRole) = when (state) {
        ConnectionState.CONNECTED -> CONNECTED
        ConnectionState.SEARCHING -> if (role == AppRole.LAPTOP) WAITING_FOR_PHONE else SEARCHING
        ConnectionState.OFFLINE -> OFFLINE
        ConnectionState.QUEUED -> QUEUED
    }

    fun pinAndAddress(pin: String, address: String) = "PIN $pin, address $address"
}
