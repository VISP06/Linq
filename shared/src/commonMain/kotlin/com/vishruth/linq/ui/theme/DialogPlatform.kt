package com.vishruth.linq.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.window.DialogProperties

/** Dialog properties for [GlassDialogWindow]: full width, and no platform scrim (the window draws its own light one). */
internal expect fun glassDialogProperties(): DialogProperties

/** Removes the platform's dark dim behind the dialog window, if the platform has one. */
@Composable
internal expect fun ClearDialogDim()
