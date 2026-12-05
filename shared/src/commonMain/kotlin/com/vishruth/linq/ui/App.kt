package com.vishruth.linq.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vishruth.linq.app.AppContainer
import com.vishruth.linq.platform.SystemBackHandler
import com.vishruth.linq.ui.settings.SettingsScreen
import com.vishruth.linq.ui.settings.SettingsViewModel
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.today.ThumbnailLoader
import com.vishruth.linq.ui.today.TodayScreen
import com.vishruth.linq.ui.today.TodayViewModel

/** Root composable shared by Android and desktop. */
@Composable
fun App(container: AppContainer) {
    LinqTheme {
        val appViewModel = viewModel { AppViewModel() }
        val todayViewModel = viewModel {
            TodayViewModel(
                repository = container.repository,
                clipboard = container.clipboard,
                uriOpener = container.uriOpener,
                clock = container.clock,
                localSource = container.localSource,
                sampleData = container.sampleData,
                purgeScope = container.scope,
            )
        }
        val settingsViewModel = viewModel {
            SettingsViewModel(pairing = container.pairing, clipboard = container.clipboard, clock = container.clock)
        }
        val thumbnailLoader = remember(container) { ThumbnailLoader(container.fileStore, container.dispatchers) }
        val screen by appViewModel.screen.collectAsStateWithLifecycle()
        val todayState by todayViewModel.uiState.collectAsStateWithLifecycle()

        SystemBackHandler(enabled = screen != Screen.Today) { appViewModel.back() }

        val focusRequester = remember { FocusRequester() }
        LaunchedEffect(screen) {
            if (screen != Screen.Today) focusRequester.requestFocus()
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    val isEscape = event.key == Key.Escape && event.type == KeyEventType.KeyDown
                    if (isEscape && screen != Screen.Today) {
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
                Screen.Today -> TodayScreen(
                    state = todayState,
                    onEvent = todayViewModel::onEvent,
                    thumbnailLoader = thumbnailLoader,
                    clock = container.clock,
                    sendOnEnter = container.sendOnEnter,
                    onOpenHistory = { appViewModel.openScreen(Screen.History) },
                    onOpenSettings = { appViewModel.openScreen(Screen.Settings) },
                )
                Screen.History -> PlaceholderScreen(Strings.HISTORY, Strings.HISTORY_PLACEHOLDER, appViewModel::back)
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
