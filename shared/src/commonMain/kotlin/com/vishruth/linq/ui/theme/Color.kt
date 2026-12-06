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
 * How strong the backdrop looks: 1.0 is the earlier bright look, 0.65 (the default) the calmer one. It scales
 * saturation and brightness of every backdrop color and the blob opacity at once (see [tuneBackdrop]); change it here
 * to tune the look. `ContrastTest` checks the text contrast for whatever value is set.
 */
const val BackdropIntensity = 0.65f

/**
 * The gradient and blob colors actually drawn: the [GlassBlue], [GlassViolet], [GlassPink] and [GlassTeal] hues, deepened
 * and desaturated until white text on the glass reaches WCAG 4.5:1 and the light status colors 3:1 everywhere (see
 * `ContrastTest`). Each color has a bright anchor (intensity 1.0) and a calm anchor (intensity 0.65).
 */
object BackdropColors {
    private val brightBlue = Color(0xFF0048AC)
    private val brightViolet = Color(0xFF6A00D0)
    private val brightPink = Color(0xFFA60D5E)
    private val brightTeal = Color(0xFF0A4F4A)
    private val brightBlobBlue = Color(0xFF0A44A0)
    private const val BRIGHT_BLOB_ALPHA = 0.5f

    private val calmBlue = Color(0xFF17448A)
    private val calmViolet = Color(0xFF4F1B92)
    private val calmPink = Color(0xFF8A1A5F)
    private val calmTeal = Color(0xFF1B7873)
    private val calmBlobPink = Color(0xFF9C2570)
    private val calmBlobBlue = Color(0xFF2A62B8)
    private const val CALM_BLOB_ALPHA = 0.35f

    val blue = tuneBackdrop(brightBlue, calmBlue, BackdropIntensity)
    val violet = tuneBackdrop(brightViolet, calmViolet, BackdropIntensity)
    val pink = tuneBackdrop(brightPink, calmPink, BackdropIntensity)
    val blobTeal = tuneBackdrop(brightTeal, calmTeal, BackdropIntensity)
    val blobPink = tuneBackdrop(brightPink, calmBlobPink, BackdropIntensity)
    val blobBlue = tuneBackdrop(brightBlobBlue, calmBlobBlue, BackdropIntensity)

    /** Opacity of the blob centers. */
    val blobAlpha = tuneBackdropAlpha(BRIGHT_BLOB_ALPHA, CALM_BLOB_ALPHA, BackdropIntensity)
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
    val badgeFill: Color,
    val badgeBorder: Color,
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
    error = Color(0xFFFDB4BD),
    glassFill = Color(0x26FFFFFF),
    glassBorder = Color(0x33FFFFFF),
    badgeFill = Color(0x38FFFFFF),
    badgeBorder = Color(0x4DFFFFFF),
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
