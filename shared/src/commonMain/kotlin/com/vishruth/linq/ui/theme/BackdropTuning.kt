package com.vishruth.linq.ui.theme

import androidx.compose.ui.graphics.Color

/** The intensity at which the "calm" anchor colors apply; 1.0 is the "bright" anchors. */
const val CALM_INTENSITY = 0.65f

/**
 * Interpolates (and, below [CALM_INTENSITY], extrapolates) between the [bright] anchor (intensity 1.0) and the [calm]
 * anchor (intensity [CALM_INTENSITY]). Channels are clamped to 0..1.
 */
fun tuneBackdrop(bright: Color, calm: Color, intensity: Float): Color {
    val t = (intensity - CALM_INTENSITY) / (1f - CALM_INTENSITY)
    return Color(
        red = (calm.red + (bright.red - calm.red) * t).coerceIn(0f, 1f),
        green = (calm.green + (bright.green - calm.green) * t).coerceIn(0f, 1f),
        blue = (calm.blue + (bright.blue - calm.blue) * t).coerceIn(0f, 1f),
    )
}

/** The same interpolation for the blob opacity. */
fun tuneBackdropAlpha(bright: Float, calm: Float, intensity: Float): Float {
    val t = (intensity - CALM_INTENSITY) / (1f - CALM_INTENSITY)
    return (calm + (bright - calm) * t).coerceIn(0f, 1f)
}
