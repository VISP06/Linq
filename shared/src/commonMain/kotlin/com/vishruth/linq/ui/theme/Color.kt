package com.vishruth.linq.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** The glassmorphism accent colors. The backdrop uses deepened versions of them (see [BackdropColors]). */
val GlassBlue = Color(0xFF0080FF)
val GlassViolet = Color(0xFF8B00FF)
val GlassPink = Color(0xFFFF1493)
val GlassTeal = Color(0xFF20B2AA)

/**
 * The gradient and blob colors actually drawn. They are the [GlassBlue], [GlassViolet], [GlassPink] and [GlassTeal]
 * hues, deepened until white text on the glass reaches WCAG 4.5:1 and the light status colors 3:1 everywhere (see
 * `ContrastTest`); the original tokens measured 2.6:1 to 5.1:1 for white text.
 */
object BackdropColors {
    val blue = Color(0xFF0048AC)
    val violet = Color(0xFF6A00D0)
    val pink = Color(0xFFA60D5E)
    val blobTeal = Color(0xFF0A4F4A)
    val blobPink = pink
    val blobBlue = Color(0xFF0A44A0)

    /** Opacity of the blob centers. */
    const val BLOB_ALPHA = 0.5f
}

/**
 * Linq's glass palette. Read it in composables through [LocalLinqColors]; Material components get [GlassColorScheme].
 * Text is always white on the colorful backdrop: [textSecondary] is white at 95% (still 4.5:1), [textMuted] is white
 * at 80% and is only for icons.
 */
@Immutable
data class LinqColors(
    val text: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val glassFill: Color,
    val glassBorder: Color,
    val buttonFill: Color,
    val buttonFillActive: Color,
    val buttonFillProminent: Color,
    val buttonFillProminentActive: Color,
    val panel: Color,
    val shadow: Color,
    val scrim: Color,
    val divider: Color,
)

val GlassLinqColors = LinqColors(
    text = Color.White,
    textSecondary = Color(0xF2FFFFFF),
    textMuted = Color(0xCCFFFFFF),
    success = Color(0xFF86EFAC),
    warning = Color(0xFFFDE68A),
    error = Color(0xFFFDA4AF),
    glassFill = Color(0x26FFFFFF),
    glassBorder = Color(0x33FFFFFF),
    buttonFill = Color(0x1AFFFFFF),
    buttonFillActive = Color(0x33FFFFFF),
    buttonFillProminent = Color(0x33FFFFFF),
    buttonFillProminentActive = Color(0x4DFFFFFF),
    panel = Color(0xD91E143C),
    shadow = Color(0x1F000000),
    scrim = Color(0x14FFFFFF),
    divider = Color(0x26FFFFFF),
)

val LocalLinqColors = staticCompositionLocalOf { GlassLinqColors }

/**
 * The one Material scheme (the system dark setting is ignored): white ink, transparent surfaces and glass-fill
 * containers, so default components (text fields, switches, dialogs, menus) render correctly on the gradient.
 */
internal val GlassColorScheme: ColorScheme = GlassLinqColors.let { c ->
    darkColorScheme(
        primary = c.text, onPrimary = c.panel, primaryContainer = c.glassFill, onPrimaryContainer = c.text,
        secondary = c.textSecondary, onSecondary = c.panel, secondaryContainer = c.glassFill, onSecondaryContainer = c.text,
        tertiary = GlassPink, onTertiary = c.text, tertiaryContainer = c.glassFill, onTertiaryContainer = c.text,
        background = Color.Transparent, onBackground = c.text, surface = Color.Transparent, onSurface = c.text,
        surfaceTint = Color.Transparent, surfaceVariant = c.glassFill, onSurfaceVariant = c.textSecondary,
        outline = c.textMuted, outlineVariant = c.glassBorder,
        error = c.error, onError = c.panel, errorContainer = c.glassFill, onErrorContainer = c.error,
        inverseSurface = c.panel, inverseOnSurface = c.text, scrim = c.scrim,
        surfaceContainerLowest = c.glassFill, surfaceContainerLow = c.glassFill, surfaceContainer = c.glassFill,
        surfaceContainerHigh = c.glassFill, surfaceContainerHighest = c.glassFill,
    )
}
