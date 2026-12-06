package com.vishruth.linq.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import com.vishruth.linq.app.AppRole
import com.vishruth.linq.core.Clock
import com.vishruth.linq.core.DefaultAppDispatchers
import com.vishruth.linq.data.FakeFileStore
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.model.DeviceSource
import com.vishruth.linq.model.FileStatus
import com.vishruth.linq.model.Item
import com.vishruth.linq.model.ItemType
import com.vishruth.linq.model.SyncStatus
import com.vishruth.linq.net.client.TransferDirection
import com.vishruth.linq.net.client.TransferProgress
import com.vishruth.linq.net.ConnectionError
import com.vishruth.linq.net.ServerState
import com.vishruth.linq.ui.history.groupByDay
import com.vishruth.linq.ui.history.HistoryScreen
import com.vishruth.linq.ui.pairing.PairingScreen
import com.vishruth.linq.ui.pairing.PairingUiState
import com.vishruth.linq.ui.settings.AboutSettingsState
import com.vishruth.linq.ui.settings.PairingUiState as LaptopPairingUiState
import com.vishruth.linq.ui.settings.PhoneSettingsState
import com.vishruth.linq.ui.settings.SettingsScreen
import com.vishruth.linq.ui.settings.SettingsUiState
import com.vishruth.linq.ui.settings.StorageSettingsState
import com.vishruth.linq.ui.theme.GlassBackdrop
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.today.LinqAlertDialog
import com.vishruth.linq.ui.today.ThumbnailLoader
import com.vishruth.linq.ui.today.TodayScreen
import com.vishruth.linq.ui.today.TodayUiState
import com.vishruth.linq.update.LatestRelease
import com.vishruth.linq.update.SemanticVersion
import com.vishruth.linq.update.UpdateCheckResult
import com.vishruth.linq.update.UpdateStatus
import java.io.File
import kotlin.test.assertTrue
import kotlin.test.Test

/**
 * Composes, lays out and draws the real screens off-screen (no window, no app instance) on the glass backdrop with and
 * without Reduce transparency, over several frames so the animations run. Catches composition-time crashes the ViewModel tests cannot see, and writes
 * PNGs to `shared/build/screen-renders/` for a visual check.
 */
class ScreenRenderTest {
    private val now = 1_765_000_000_000L
    private val clock = Clock { now }
    private val outDir = File("build/screen-renders").apply { mkdirs() }
    private val thumbnails = ThumbnailLoader(FakeFileStore(), DefaultAppDispatchers)

    private val items = listOf(
        Item("t1", now - 60_000, DeviceSource.PHONE, ItemType.TEXT, text = "Select text -> Share -> Select Linq to send it to your desktop"),
        Item("l1", now - 120_000, DeviceSource.LAPTOP, ItemType.LINK, text = "https://github.com/VISP06/Linq"),
        Item("f1", now - 180_000, DeviceSource.LAPTOP, ItemType.FILE, fileName = "CN assignment solutions.pdf", mimeType = "application/pdf", sizeBytes = 6_700_000, fileStatus = FileStatus.MISSING),
        Item("i1", now - 240_000, DeviceSource.PHONE, ItemType.IMAGE, fileName = "Screenshot 2026-12-06 13-20-39.png", mimeType = "image/png", sizeBytes = 2_900_000, fileStatus = FileStatus.READY, localPath = "i1/x.png", syncStatus = SyncStatus.FAILED),
    )
    private val update = LatestRelease("v1.2.0", SemanticVersion(1, 2, 0), "https://github.com/VISP06/Linq/releases/tag/v1.2.0", "https://github.com/VISP06/Linq/releases/tag/v1.2.0", null, null)

    /** 540 x 1200 px at 1.5x is a 360 x 800 dp phone, the common Android size. */
    private fun render(name: String, width: Int = 540, height: Int = 1200, fontScale: Float = 1f, content: @Composable () -> Unit) {
        for (reduced in listOf(false, true)) {
            val scene = ImageComposeScene(width, height, Density(1.5f, fontScale)) {
                LinqTheme(reduceTransparency = reduced) { GlassBackdrop(Modifier.fillMaxSize()) { content() } }
            }
            try {
                var image = scene.render(0)
                for (frame in 1..30) image = scene.render(frame * 33_000_000L)
                val png = requireNotNull(image.encodeToData()) { "could not encode $name" }.bytes
                val file = File(outDir, "$name-${if (reduced) "solid" else "glass"}.png")
                file.writeBytes(png)
                assertTrue(file.length() > 1_000, "$name rendered an image")
            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun todayRendersWithCardsBannerAndUpdatePill() = render("today") {
        TodayScreen(
            state = TodayUiState(
                items = items,
                isLoaded = true,
                connection = ConnectionState.OFFLINE,
                showSyncStatus = true,
                transfers = mapOf("f1" to TransferProgress(TransferDirection.DOWNLOAD, 2_500_000, 6_700_000)),
                connectionError = ConnectionError.HOST_UNREACHABLE,
                canFindLaptop = true,
                updateRelease = update,
                inputText = "",
            ),
            onEvent = {},
            thumbnailLoader = thumbnails,
            clock = clock,
            sendOnEnter = true,
            role = AppRole.PHONE,
            onOpenHistory = {},
            onOpenSettings = {},
            notice = null,
            onNoticeShown = {},
        )
    }

    @Test
    fun todayRendersEmptyAndConnectedOnTheDesktop() = render("today-empty", width = 900, height = 640) {
        TodayScreen(
            state = TodayUiState(isLoaded = true, connection = ConnectionState.CONNECTED, canAddFiles = true, debugToolsEnabled = true),
            onEvent = {},
            thumbnailLoader = thumbnails,
            clock = clock,
            sendOnEnter = true,
            role = AppRole.LAPTOP,
            onOpenHistory = {},
            onOpenSettings = {},
            notice = null,
            onNoticeShown = {},
        )
    }

    @Test
    fun historyRendersGroupedDays() = render("history") {
        val older = items.mapIndexed { index, item -> item.copy(createdAt = now - (index + 1) * 26L * 60 * 60 * 1000) }
        HistoryScreen(
            state = TodayUiState(items = older, groups = groupByDay(older, now, "UTC"), isLoaded = true),
            onEvent = {},
            thumbnailLoader = thumbnails,
            nowMillis = now,
            onBack = {},
        )
    }

    @Test
    fun settingsRendersTheLaptopCardsAndTheUpdateCard() = render("settings", height = 2100) {
        SettingsScreen(
            state = SettingsUiState(
                pairingAvailable = true,
                server = ServerState.Running(48721),
                pairing = LaptopPairingUiState(pin = "123456", secondsLeft = 95, addresses = listOf("192.168.1.20"), port = 48721),
                storage = StorageSettingsState(usedBytes = 12_345_678),
                about = AboutSettingsState(version = "1.0.1", status = UpdateStatus.Done(UpdateCheckResult.Available(update)), showDebugApkNote = true),
            ),
            onEvent = {},
            clock = clock,
            onBack = {},
        )
    }

    @Test
    fun settingsRendersWhileCheckingForUpdates() = render("settings-checking", height = 1400) {
        SettingsScreen(
            state = SettingsUiState(about = AboutSettingsState(version = "1.0.1", status = UpdateStatus.Checking), storage = StorageSettingsState(usedBytes = 1_000)),
            onEvent = {},
            clock = clock,
            onBack = {},
        )
    }

    @Test
    fun phoneSettingsRendersWithItsButtonsAndSwitches() = render("settings-phone", height = 2100) {
        SettingsScreen(
            state = SettingsUiState(
                phone = PhoneSettingsState(
                    laptopName = "LAPTOP-0K77NHP5",
                    laptopAddress = "10.0.2.2:48721",
                    connection = ConnectionState.SEARCHING,
                    deviceName = "Pixel 8",
                    savedDeviceName = "Pixel 8",
                    notificationsEnabled = false,
                    lastError = ConnectionError.HOST_UNREACHABLE,
                ),
                storage = StorageSettingsState(usedBytes = 3_400_000),
                about = AboutSettingsState(version = "1.0.1", status = UpdateStatus.Done(UpdateCheckResult.UpToDate(update)), showDebugApkNote = true),
            ),
            onEvent = {},
            clock = clock,
            onBack = {},
        )
    }
    @Test
    fun pairingRenders() = render("pairing") {
        PairingScreen(state = PairingUiState(host = "10.0.2.2", port = "48721", pin = "123456", showEmulatorShortcut = true), onEvent = {})
    }

    /** Hovers the second card and returns how much brighter it got under the cursor (0..255 scale). */
    private fun hoverBrightening(reduceMotion: Boolean, reduceTransparency: Boolean, saveAs: String? = null): Double {
        val scene = ImageComposeScene(540, 1200, Density(1.5f)) {
            LinqTheme(reduceTransparency = reduceTransparency, reduceMotion = reduceMotion) {
                GlassBackdrop(Modifier.fillMaxSize()) { todayContent() }
            }
        }
        try {
            var image = scene.render(0)
            for (frame in 1..5) image = scene.render(frame * 33_000_000L)
            val before = brightness(image, 40, 640, 140, 700)
            scene.sendPointerEvent(PointerEventType.Enter, Offset(300f, 650f))
            scene.sendPointerEvent(PointerEventType.Move, Offset(90f, 670f))
            image = scene.render(1_000_000_000L)
            for (frame in 1..30) image = scene.render(1_000_000_000L + frame * 33_000_000L)
            saveAs?.let { name -> File(outDir, name).writeBytes(requireNotNull(image.encodeToData()) { "could not encode $name" }.bytes) }
            val delta = brightness(image, 40, 640, 140, 700) - before
            scene.sendPointerEvent(PointerEventType.Exit, Offset(2_000f, 2_000f))
            scene.render(2_000_000_000L)
            return delta
        } finally {
            scene.close()
        }
    }

    @Test
    fun hoveringACardLightensItUnderTheCursor() {
        assertTrue(hoverBrightening(false, false, "today-hover.png") > 1.0)
    }

    @Test
    fun reduceMotionSwitchesTheCursorEffectsOff() {
        assertTrue(hoverBrightening(reduceMotion = true, reduceTransparency = false) < 0.5)
    }

    @Test
    fun reduceTransparencySwitchesTheSpotlightOff() {
        assertTrue(hoverBrightening(reduceMotion = false, reduceTransparency = true) < 0.5)
    }
    /** The mean of the red, green and blue values (0..255) over a pixel rectangle. */
    private fun brightness(image: org.jetbrains.skia.Image, left: Int, top: Int, right: Int, bottom: Int): Double {
        val bitmap = org.jetbrains.skia.Bitmap.makeFromImage(image)
        var sum = 0.0
        var count = 0
        for (x in left until right) for (y in top until bottom) {
            val c = bitmap.getColor(x, y)
            sum += ((c shr 16) and 0xFF) + ((c shr 8) and 0xFF) + (c and 0xFF)
            count++
        }
        return sum / (3 * count)
    }

    @Composable
    private fun todayContent() = TodayScreen(
        state = TodayUiState(items = items, isLoaded = true, connection = ConnectionState.CONNECTED),
        onEvent = {},
        thumbnailLoader = thumbnails,
        clock = clock,
        sendOnEnter = true,
        role = AppRole.PHONE,
        onOpenHistory = {},
        onOpenSettings = {},
        notice = null,
        onNoticeShown = {},
    )

    private val longItems = listOf(
        Item("c1", now - 60_000, DeviceSource.LAPTOP, ItemType.TEXT, text = "fun main() {\n    val greeting = \"Hello, Linq\"\n    println(greeting.uppercase())\n}"),
        Item("c2", now - 120_000, DeviceSource.PHONE, ItemType.LINK, text = "https://example.com/a/very/long/path/without/any/spaces/that/keeps/going/and/going?query=abcdefghijklmnopqrstuvwxyz0123456789&token=ABCDEF0123456789"),
        Item("c3", now - 180_000, DeviceSource.PHONE, ItemType.TEXT, text = "9f86d081884c7d659a2feaa0c55ad015a3bf4f1b2b0b822cd15d6c15b0f00a089f86d081884c7d659a2feaa0c55ad015"),
        Item("c4", now - 240_000, DeviceSource.LAPTOP, ItemType.FILE, fileName = "Quarterly report with a very long file name 2026-12-06 final FINAL v3.pdf", mimeType = "application/pdf", sizeBytes = 123_456_789, fileStatus = FileStatus.READY, localPath = "c4/x.pdf"),
        Item("c5", now - 300_000, DeviceSource.PHONE, ItemType.TEXT, text = "A normal sentence of text that is long enough to wrap over several lines in a narrow card so that the wider monospace letters can be checked for clipping and overlap."),
    )

    private fun todayWith(list: List<Item>, role: AppRole = AppRole.PHONE, connection: ConnectionState = ConnectionState.CONNECTED): @Composable () -> Unit = {
        TodayScreen(
            state = TodayUiState(items = list, isLoaded = true, connection = connection, showSyncStatus = role == AppRole.PHONE),
            onEvent = {},
            thumbnailLoader = thumbnails,
            clock = clock,
            sendOnEnter = true,
            role = role,
            onOpenHistory = {},
            onOpenSettings = {},
            notice = null,
            onNoticeShown = {},
        )
    }

    /** 360 dp wide at font scale 1.3: a small phone with large text. */
    @Test
    fun longContentOnASmallPhoneWithLargeText() = render("mono-phone-large", height = 1800, fontScale = 1.3f, content = todayWith(longItems))

    /** The desktop window at its minimum size (420 x 600 dp). */
    @Test
    fun longContentAtTheDesktopMinimumSize() =
        render("mono-desktop-min", width = 630, height = 900, content = todayWith(longItems, AppRole.LAPTOP))

    @Test
    fun pairingAndSettingsWithLargeText() {
        render("mono-pairing-large", fontScale = 1.3f) {
            PairingScreen(state = PairingUiState(host = "192.168.100.200", port = "48721", pin = "123456", showEmulatorShortcut = true), onEvent = {})
        }
        render("mono-settings-min", width = 630, height = 2400, fontScale = 1.3f) {
            SettingsScreen(
                state = SettingsUiState(
                    pairingAvailable = true,
                    server = ServerState.Running(48721),
                    pairing = LaptopPairingUiState(pin = "123456", secondsLeft = 95, addresses = listOf("192.168.100.200", "10.0.0.5"), port = 48721),
                    storage = StorageSettingsState(usedBytes = 123_456_789),
                    about = AboutSettingsState(version = "1.0.1", status = UpdateStatus.Idle),
                ),
                onEvent = {},
                clock = clock,
                onBack = {},
            )
        }
    }

    @Test
    fun confirmationDialogRendersOverTheFeed() = render("dialog") {
        Box {
            TodayScreen(
                state = TodayUiState(items = items, isLoaded = true, connection = ConnectionState.CONNECTED),
                onEvent = {},
                thumbnailLoader = thumbnails,
                clock = clock,
                sendOnEnter = true,
                role = AppRole.PHONE,
                onOpenHistory = {},
                onOpenSettings = {},
                notice = null,
                onNoticeShown = {},
            )
            LinqAlertDialog(onDismiss = {}, title = Strings.CLEAR_ALL_TITLE, text = Strings.CLEAR_ALL_TEXT, confirmLabel = Strings.CLEAR, onConfirm = {})
        }
    }
}
