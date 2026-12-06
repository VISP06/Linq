package com.vishruth.linq.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.window.DialogProperties

internal actual fun glassDialogProperties(): DialogProperties =
    DialogProperties(usePlatformDefaultWidth = false, scrimColor = Color.Transparent)

@Composable
internal actual fun ClearDialogDim() = Unit
