package com.vishruth.linq.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/**
 * Linq's paper-and-ink palette: a warm paper canvas, frosted translucent glass on top, ink text and calm semantic
 * accents (no saturated gradients). Read it in composables through [LocalLinqColors]; Material components get the
 * matching [LightColors]/[DarkColors] schemes.
 */
@Immutable
data class LinqColors(
    val canvas: Color,
    val recessed: Color,
    val bloomStone: Color,
    val bloomSage: Color,
    val glassBar: Color,
    val glassCard: Color,
    val glassModal: Color,
    val specularTop: Color,
    val specularBottom: Color,
    val shadow: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val divider: Color,
    val success: Color,
    val successFill: Color,
    val warning: Color,
    val warningFill: Color,
    val error: Color,
    val errorFill: Color,
    val selection: Color,
    val onSelection: Color,
    val highlight: Color,
    val onHighlight: Color,
)

/** The light palette (the reference design). Ink on paper reaches WCAG AA or better for all text pairs. */
val LightLinqColors = LinqColors(
    canvas = Color(0xFFFDFBF7),
    recessed = Color(0xFFF4F1EA),
    bloomStone = Color(0xFFEAE4D6),
    bloomSage = Color(0xFFE3E9E5),
    glassBar = Color(0xD9FDFBF7),
    glassCard = Color(0xCCFFFFFF),
    glassModal = Color(0xECF9F7F2),
    specularTop = Color(0xCCFFFFFF),
    specularBottom = Color(0x1F1A1A1A),
    shadow = Color(0x331A1A1A),
    ink = Color(0xFF1A1A1A),
    inkSecondary = Color(0xFF4A4A4A),
    inkMuted = Color(0xFF737373),
    divider = Color(0x141A1A1A),
    success = Color(0xFF1B5E3F),
    successFill = Color(0xFFE4F1EA),
    warning = Color(0xFF7C4D00),
    warningFill = Color(0xFFFBF1D8),
    error = Color(0xFFA6261E),
    errorFill = Color(0xFFF9E8E7),
    selection = Color(0xFF1A1A1A),
    onSelection = Color(0xFFFDFBF7),
    highlight = Color(0xFFF5E97E),
    onHighlight = Color(0xFF1A1A1A),
)

/**
 * The dark counterpart (the system dark theme): the same restrained idea as light ink on charcoal paper. Not part of
 * the reference design; derived so dark mode keeps working.
 */
val DarkLinqColors = LinqColors(
    canvas = Color(0xFF151412),
    recessed = Color(0xFF1F1D1A),
    bloomStone = Color(0xFF2A261F),
    bloomSage = Color(0xFF1D2622),
    glassBar = Color(0xD91C1B18),
    glassCard = Color(0xCC24221E),
    glassModal = Color(0xEC201E1B),
    specularTop = Color(0x33FFFFFF),
    specularBottom = Color(0x29000000),
    shadow = Color(0x66000000),
    ink = Color(0xFFECE8DF),
    inkSecondary = Color(0xFFC4BFB4),
    inkMuted = Color(0xFF9C978D),
    divider = Color(0x1FECE8DF),
    success = Color(0xFF93D3B0),
    successFill = Color(0xFF16311F),
    warning = Color(0xFFE9C47A),
    warningFill = Color(0xFF3A2D11),
    error = Color(0xFFF2A59E),
    errorFill = Color(0xFF3E1815),
    selection = Color(0xFFECE8DF),
    onSelection = Color(0xFF151412),
    highlight = Color(0xFFF5E97E),
    onHighlight = Color(0xFF1A1A1A),
)

val LocalLinqColors = staticCompositionLocalOf { LightLinqColors }

private fun schemeFor(c: LinqColors, dark: Boolean) = if (dark) {
    darkColorScheme(
        primary = c.ink, onPrimary = c.canvas, primaryContainer = c.recessed, onPrimaryContainer = c.ink,
        secondary = c.inkSecondary, onSecondary = c.canvas, secondaryContainer = c.bloomSage, onSecondaryContainer = c.ink,
        tertiary = c.warning, onTertiary = c.canvas, tertiaryContainer = c.bloomStone, onTertiaryContainer = c.ink,
        background = c.canvas, onBackground = c.ink, surface = c.canvas, onSurface = c.ink, surfaceTint = c.canvas,
        surfaceVariant = c.recessed, onSurfaceVariant = c.inkSecondary, outline = c.inkMuted, outlineVariant = Color(0xFF3A3731),
        error = c.error, onError = c.canvas, errorContainer = c.errorFill, onErrorContainer = c.error,
        inverseSurface = c.ink, inverseOnSurface = c.canvas, scrim = Color.Black,
        surfaceContainerLowest = Color(0xFF100F0D), surfaceContainerLow = Color(0xFF1A1916), surfaceContainer = c.recessed,
        surfaceContainerHigh = Color(0xFF262420), surfaceContainerHighest = Color(0xFF2E2B26),
    )
} else {
    lightColorScheme(
        primary = c.ink, onPrimary = c.canvas, primaryContainer = c.recessed, onPrimaryContainer = c.ink,
        secondary = c.inkSecondary, onSecondary = c.canvas, secondaryContainer = c.bloomSage, onSecondaryContainer = c.ink,
        tertiary = c.warning, onTertiary = c.canvas, tertiaryContainer = c.bloomStone, onTertiaryContainer = c.ink,
        background = c.canvas, onBackground = c.ink, surface = c.canvas, onSurface = c.ink, surfaceTint = c.canvas,
        surfaceVariant = c.recessed, onSurfaceVariant = c.inkSecondary, outline = c.inkMuted, outlineVariant = Color(0xFFDDD7CB),
        error = c.error, onError = Color.White, errorContainer = c.errorFill, onErrorContainer = c.error,
        inverseSurface = c.ink, inverseOnSurface = c.canvas, scrim = Color.Black,
        surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFAF8F3), surfaceContainer = c.recessed,
        surfaceContainerHigh = Color(0xFFEEEAE1), surfaceContainerHighest = Color(0xFFE8E3D8),
    )
}

internal val LightColors = schemeFor(LightLinqColors, dark = false)
internal val DarkColors = schemeFor(DarkLinqColors, dark = true)
