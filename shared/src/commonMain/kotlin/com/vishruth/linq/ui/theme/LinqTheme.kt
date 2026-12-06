package com.vishruth.linq.ui.theme

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit

/** True when every glass surface must be the solid [LinqColors.panel] with no blur (Settings > Appearance). */
val LocalReduceTransparency = staticCompositionLocalOf { false }

/** True when scale, hover, spring and crossfade animations must be skipped (Settings > Appearance). */
val LocalReduceMotion = staticCompositionLocalOf { false }

/**
 * Material 3 theme with Linq's glassmorphism palette: one white-on-gradient scheme that ignores the system dark
 * setting, a typography whose every style carries a subtle text shadow, and the two Appearance flags.
 */
@Composable
fun LinqTheme(
    reduceTransparency: Boolean = false,
    reduceMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val family = rememberLinqMonoFamily()
    val mono = remember(family) { linqMonoStyles(family) }
    CompositionLocalProvider(
        LocalLinqMono provides mono,
        LocalLinqColors provides GlassLinqColors,
        LocalReduceTransparency provides reduceTransparency,
        LocalReduceMotion provides reduceMotion,
        LocalTextSelectionColors provides TextSelectionColors(GlassLinqColors.text, GlassViolet.copy(alpha = SELECTION_ALPHA)),
    ) {
        MaterialTheme(colorScheme = GlassColorScheme, typography = LinqTypography, content = content)
    }
}

private const val SELECTION_ALPHA = 0.6f

/** The subtle shadow under all text that keeps it legible on the brighter parts of the gradient. */
val TextShadow = Shadow(color = Color(0x40000000), offset = Offset(0f, 1f), blurRadius = 2f)

private val base = Typography()

private fun TextStyle.glass(weight: FontWeight? = null, letterSpacing: TextUnit = this.letterSpacing) =
    copy(fontWeight = weight ?: fontWeight, letterSpacing = letterSpacing, shadow = TextShadow)

private val LinqTypography = Typography(
    displayLarge = base.displayLarge.glass(FontWeight.SemiBold),
    displayMedium = base.displayMedium.glass(FontWeight.SemiBold),
    displaySmall = base.displaySmall.glass(FontWeight.SemiBold),
    headlineLarge = base.headlineLarge.glass(FontWeight.SemiBold, (-0.01).em),
    headlineMedium = base.headlineMedium.glass(FontWeight.SemiBold, (-0.01).em),
    headlineSmall = base.headlineSmall.glass(FontWeight.SemiBold, (-0.01).em),
    titleLarge = base.titleLarge.glass(FontWeight.SemiBold, (-0.01).em),
    titleMedium = base.titleMedium.glass(FontWeight.SemiBold),
    titleSmall = base.titleSmall.glass(FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.glass(),
    bodyMedium = base.bodyMedium.glass(),
    bodySmall = base.bodySmall.glass(),
    labelLarge = base.labelLarge.glass(FontWeight.SemiBold),
    labelMedium = base.labelMedium.glass(FontWeight.Medium),
    labelSmall = base.labelSmall.copy(fontSize = MIN_TEXT_SIZE.sp).glass(FontWeight.Medium),
)

/** The smallest text size used anywhere (labelSmall is 11sp in Material). */
const val MIN_TEXT_SIZE = 12
