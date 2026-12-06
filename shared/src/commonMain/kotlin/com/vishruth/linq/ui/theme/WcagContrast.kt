package com.vishruth.linq.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import kotlin.math.pow

/**
 * The WCAG 2 contrast ratio (1 to 21) of [foreground] on [background]. A translucent [foreground] is first composited
 * over [background]; [background] must be opaque.
 */
fun wcagContrast(foreground: Color, background: Color): Double {
    val fg = relativeLuminance(foreground.compositeOver(background))
    val bg = relativeLuminance(background)
    return (maxOf(fg, bg) + LUMINANCE_OFFSET) / (minOf(fg, bg) + LUMINANCE_OFFSET)
}

private fun relativeLuminance(color: Color): Double =
    RED_WEIGHT * linear(color.red) + GREEN_WEIGHT * linear(color.green) + BLUE_WEIGHT * linear(color.blue)

private fun linear(channel: Float): Double {
    val c = channel.toDouble()
    return if (c <= SRGB_KNEE) c / SRGB_LOW_DIVISOR else ((c + SRGB_OFFSET) / SRGB_SCALE).pow(SRGB_GAMMA)
}

private const val LUMINANCE_OFFSET = 0.05
private const val RED_WEIGHT = 0.2126
private const val GREEN_WEIGHT = 0.7152
private const val BLUE_WEIGHT = 0.0722
private const val SRGB_KNEE = 0.04045
private const val SRGB_LOW_DIVISOR = 12.92
private const val SRGB_OFFSET = 0.055
private const val SRGB_SCALE = 1.055
private const val SRGB_GAMMA = 2.4
