package com.vishruth.linq.platform

import androidx.compose.runtime.Composable

/** Handles the Android system back gesture. On desktop this does nothing (Escape is handled by the root UI). */
@Composable
expect fun SystemBackHandler(enabled: Boolean, onBack: () -> Unit)
