package com.vishruth.linq.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The glass accent colors: the hues of the backdrop glows, the switch track and the badge tints. */
val GlassBlue = Color(0xFF0080FF)
val GlassViolet = Color(0xFF8B00FF)
val GlassPink = Color(0xFFFF1493)
val GlassTeal = Color(0xFF20B2AA)

/**
 * The color under everything: near-black with a hint of blue, so the glass has something to sit on. Try
 * `Color(0xFF000000)` here for an OLED screen. The Desktop window and the Android window use it before the first frame.
 */
val BackdropBase = Color(0xFF07070B)

/**
 * Scales the opacity of all four backdrop glows at once: 1.0 is the designed look, 0.5 halves them, 0 turns them off.
 * Tune the brightness here; `ContrastTest` checks the text contrast for whatever value is set.
 */
const val BackdropIntensity = 1.0f

/**
 * Linq's glass palette. Read it in composables through [LocalLinqColors]; Material components get [GlassColorScheme].
 * Text is white at three strengths on the near-black backdrop. [textMuted] is for icons and disabled content.
 */
@Immutable
data class LinqColors(
    val text: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    /** Feed cards (white 7%). */
    val glassFill: Color,
    /** Top bar, input bar and banners (white 10%). */
    val barFill: Color,
    /** Settings group cards, which are text heavy (white 9%). */
    val groupFill: Color,
    /** Dialogs, the image preview and snackbars (white 12%). */
    val dialogFill: Color,
    /** Small pills and buttons at rest (white 9%). */
    val buttonFill: Color,
    /** Pills and buttons hovered or pressed (white 16%). */
    val buttonFillActive: Color,
    /** Prominent buttons at rest (white 16%). */
    val buttonFillProminent: Color,
    /** Selected pills and items, prominent buttons hovered or pressed (white 20%). */
    val buttonFillProminentActive: Color,
    val laptopBadgeFill: Color,
    val laptopBadgeBorder: Color,
    val phoneBadgeFill: Color,
    val phoneBadgeBorder: Color,
    val updateFill: Color,
    /** The solid surface and its border when Reduce transparency is on. */
    val panel: Color,
    val panelBorder: Color,
    /** The very faint outer glow of bars and dialogs. */
    val outerGlow: Color,
    val scrim: Color,
    val divider: Color,
)

val GlassLinqColors = LinqColors(
    text = Color(0xF0FFFFFF),
    textSecondary = Color(0xB3FFFFFF),
    textMuted = Color(0x8CFFFFFF),
    success = Color(0xFF86EFAC),
    warning = Color(0xFFFDE68A),
    error = Color(0xFFFDA4AF),
    glassFill = Color(0x12FFFFFF),
    barFill = Color(0x1AFFFFFF),
    groupFill = Color(0x17FFFFFF),
    dialogFill = Color(0x1FFFFFFF),
    buttonFill = Color(0x17FFFFFF),
    buttonFillActive = Color(0x29FFFFFF),
    buttonFillProminent = Color(0x29FFFFFF),
    buttonFillProminentActive = Color(0x33FFFFFF),
    laptopBadgeFill = GlassBlue.copy(alpha = 0.18f),
    laptopBadgeBorder = GlassBlue.copy(alpha = 0.45f),
    phoneBadgeFill = GlassTeal.copy(alpha = 0.18f),
    phoneBadgeBorder = GlassTeal.copy(alpha = 0.45f),
    updateFill = GlassViolet.copy(alpha = 0.18f),
    panel = Color(0xFF14141C),
    panelBorder = Color(0x1FFFFFFF),
    outerGlow = Color(0x0AFFFFFF),
    scrim = Color(0x73000000),
    divider = Color(0x1FFFFFFF),
)

val LocalLinqColors = staticCompositionLocalOf { GlassLinqColors }

/**
 * The one Material scheme (the system dark setting is ignored): white ink, transparent surfaces and glass-fill
 * containers, so default components (text fields, switches, dialogs, menus) render correctly on the dark backdrop.
 */
internal val GlassColorScheme: ColorScheme = GlassLinqColors.let { c ->
    darkColorScheme(
        primary = c.text, onPrimary = c.panel, primaryContainer = c.glassFill, onPrimaryContainer = c.text,
        secondary = c.textSecondary, onSecondary = c.panel, secondaryContainer = c.glassFill, onSecondaryContainer = c.text,
        tertiary = GlassPink, onTertiary = c.text, tertiaryContainer = c.glassFill, onTertiaryContainer = c.text,
        background = Color.Transparent, onBackground = c.text, surface = Color.Transparent, onSurface = c.text,
        surfaceTint = Color.Transparent, surfaceVariant = c.glassFill, onSurfaceVariant = c.textSecondary,
        outline = c.textMuted, outlineVariant = c.panelBorder,
        error = c.error, onError = c.panel, errorContainer = c.glassFill, onErrorContainer = c.error,
        inverseSurface = c.panel, inverseOnSurface = c.text, scrim = c.scrim,
        surfaceContainerLowest = c.glassFill, surfaceContainerLow = c.glassFill, surfaceContainer = c.glassFill,
        surfaceContainerHigh = c.glassFill, surfaceContainerHighest = c.glassFill,
    )
}
