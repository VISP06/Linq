package com.vishruth.linq.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vishruth.linq.app.AppContainer
import com.vishruth.linq.platform.SystemBackHandler
import com.vishruth.linq.ui.history.HistoryScreen
import com.vishruth.linq.ui.pairing.PairingScreen
import com.vishruth.linq.ui.pairing.PairingUiEvent
import com.vishruth.linq.ui.pairing.PairingViewModel
import com.vishruth.linq.ui.settings.ClipboardSettingsDependencies
import com.vishruth.linq.ui.settings.DiscoverySettingsDependencies
import com.vishruth.linq.ui.settings.StorageDependencies
import com.vishruth.linq.ui.settings.PhoneSettingsDependencies
import com.vishruth.linq.ui.settings.SettingsScreen
import com.vishruth.linq.ui.settings.SettingsViewModel
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.today.Feed
import com.vishruth.linq.ui.today.ThumbnailLoader
import com.vishruth.linq.ui.today.TodayScreen
import com.vishruth.linq.ui.today.TodayViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.merge

/**
 * Root composable shared by Android and desktop. Each emission of [todayRequests] returns to the Today screen
 * (the phone uses it when a notification is tapped).
 */
@Composable
fun App(container: AppContainer, todayRequests: Flow<Unit> = emptyFlow()) {
    LinqTheme {
        val appViewModel = viewModel { AppViewModel(container.role, container.phonePairing?.pairingState) }
        val todayViewModel = viewModel(key = Feed.TODAY.name) { feedViewModel(container, Feed.TODAY) }
        val historyViewModel = viewModel(key = Feed.HISTORY.name) { feedViewModel(container, Feed.HISTORY) }
        val settingsViewModel = viewModel {
            SettingsViewModel(
                pairing = container.pairing,
                clipboard = container.clipboard,
                clock = container.clock,
                phone = container.phonePairing?.let { pairing ->
                    container.phoneSystem?.let { system ->
                        PhoneSettingsDependencies(
                            pairing = pairing,
                            connection = container.connection.state,
                            deviceName = container.settings.deviceName,
                            saveDeviceName = container.settings::setDeviceName,
                            startOnBoot = container.settings.startOnBoot,
                            saveStartOnBoot = container.settings::setStartOnBoot,
                            system = system,
                            reconnect = container.reconnect,
                        )
                    }
                },
                clipboardDeps = container.clipboardCapture?.let { control ->
                    ClipboardSettingsDependencies(
                        captureEnabled = container.settings.captureClipboard,
                        saveCaptureEnabled = container.settings::setCaptureClipboard,
                        autoCopyEnabled = container.settings.autoCopyIncoming,
                        saveAutoCopyEnabled = container.settings::setAutoCopyIncoming,
                        control = control,
                    )
                },
                discoveryDeps = container.advertiser?.let { advertiser ->
                    DiscoverySettingsDependencies(
                        enabled = container.settings.discoverable,
                        saveEnabled = container.settings::setDiscoverable,
                        advertiser = advertiser,
                    )
                },
                storage = StorageDependencies(usedBytes = container::storageUsedBytes, clearAll = container::clearAllLocalData),
                autostart = container.autostart,
            )
        }
        val thumbnailLoader = remember(container) { ThumbnailLoader(container.fileStore, container.dispatchers) }
        val screen by appViewModel.screen.collectAsStateWithLifecycle()
        val notice by appViewModel.notice.collectAsStateWithLifecycle()

        LifecycleResumeEffect(container) {
            container.connection.setForeground(true)
            onPauseOrDispose { container.connection.setForeground(false) }
        }
        val todayState by todayViewModel.uiState.collectAsStateWithLifecycle()

        LaunchedEffect(todayRequests) { todayRequests.collect { appViewModel.back() } }

        val canGoBack = screen == Screen.History || screen == Screen.Settings
        SystemBackHandler(enabled = canGoBack) { appViewModel.back() }

        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(screen) {
            if (canGoBack) focusRequester.requestFocus()
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    val isEscape = event.key == Key.Escape && event.type == KeyEventType.KeyDown
                    if (isEscape && canGoBack) {
                        appViewModel.back()
                        true
                    } else {
                        false
                    }
                }
                .focusRequester(focusRequester)
                .focusable(),
        ) {
            when (screen) {
                Screen.Starting -> Surface(modifier = Modifier.fillMaxSize()) {}
                Screen.Pairing -> PairingRoute(container, appViewModel)
                Screen.Today -> TodayScreen(
                    state = todayState,
                    onEvent = todayViewModel::onEvent,
                    thumbnailLoader = thumbnailLoader,
                    clock = container.clock,
                    sendOnEnter = container.sendOnEnter,
                    role = container.role,
                    onOpenHistory = { appViewModel.openScreen(Screen.History) },
                    onOpenSettings = { appViewModel.openScreen(Screen.Settings) },
                    notice = notice,
                    onNoticeShown = appViewModel::noticeShown,
                )
                Screen.History -> {
                    val historyState by historyViewModel.uiState.collectAsStateWithLifecycle()
                    HistoryScreen(
                        state = historyState,
                        onEvent = historyViewModel::onEvent,
                        thumbnailLoader = thumbnailLoader,
                        nowMillis = container.clock.nowMillis(),
                        onBack = appViewModel::back,
                    )
                }
                Screen.Settings -> {
                    val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
                    SettingsScreen(
                        state = settingsState,
                        onEvent = settingsViewModel::onEvent,
                        clock = container.clock,
                        onBack = appViewModel::back,
                    )
                }
            }
        }
    }
}

@Composable
private fun PairingRoute(container: AppContainer, appViewModel: AppViewModel) {
    val repository = container.phonePairing ?: return
    val pairingViewModel = viewModel {
        PairingViewModel(
            repository = repository,
            clock = container.clock,
            showEmulatorShortcut = container.showEmulatorShortcut,
            onPaired = { info -> appViewModel.onPaired(Strings.pairedWith(info.peerName)) },
            discovery = container.discovery,
        )
    }
    // Discovery costs battery: it runs only while this screen is visible.
    LifecycleResumeEffect(pairingViewModel) {
        pairingViewModel.onEvent(PairingUiEvent.ScreenVisible(true))
        onPauseOrDispose { pairingViewModel.onEvent(PairingUiEvent.ScreenVisible(false)) }
    }
    val state by pairingViewModel.uiState.collectAsStateWithLifecycle()
    PairingScreen(state = state, onEvent = pairingViewModel::onEvent)
}

/** The Today feed, or with [Feed.HISTORY] the History screen's state holder (same actions, older days). */
private fun feedViewModel(container: AppContainer, feed: Feed) = TodayViewModel(
    repository = container.repository,
    clipboard = container.clipboard,
    uriOpener = container.uriOpener,
    clock = container.clock,
    localSource = container.localSource,
    sampleData = container.sampleData.takeIf { feed == Feed.TODAY },
    purgeScope = container.scope,
    connection = container.connection.state,
    requestSync = container.connection::kick,
    transfers = container.transfers,
    imageClipboard = container.imageClipboard,
    fileSaver = container.fileSaver,
    notices = if (feed == Feed.TODAY) {
        merge(container.clipboardCapture?.notices ?: emptyFlow(), container.fileImporter?.notices ?: emptyFlow())
    } else {
        emptyFlow()
    },
    fileOpener = container.fileOpener,
    fileImporter = container.fileImporter,
    feed = feed,
    shiftClock = container.debugClock?.let { container::shiftDebugClock },
)
