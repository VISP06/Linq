package com.vishruth.linq.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import linq.shared.generated.resources.Res
import linq.shared.generated.resources.geist_mono_medium
import linq.shared.generated.resources.geist_mono_regular
import linq.shared.generated.resources.geist_mono_semibold
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.getFontResourceBytes
import org.jetbrains.compose.resources.rememberResourceEnvironment

/**
 * The monospace text styles for content: card text, timestamps, sizes, addresses, the PIN, the version line and the
 * input field. Everything else (buttons, titles, labels, help text, dialogs) keeps the sans styles of
 * [MaterialTheme.typography]. [family] is the bundled Geist Mono (SIL OFL 1.1, see docs/THIRD_PARTY_NOTICES.md), or
 * [FontFamily.Monospace] if the font resource cannot be read.
 */
@Immutable
class LinqMonoStyles(
    val family: FontFamily,
    /** Text and link cards. */
    val body: TextStyle,
    /** File sizes, image sizes, addresses, countdowns, the version line. */
    val meta: TextStyle,
    /** Timestamps. */
    val label: TextStyle,
    /** The pairing PIN shown on the laptop. */
    val pin: TextStyle,
    /** The PIN, host and port input fields on the phone. */
    val input: TextStyle,
    /** The quick input field of the feed. */
    val field: TextStyle,
)

internal fun linqMonoStyles(family: FontFamily) = LinqMonoStyles(
    family = family,
    body = mono(family, size = 15, lineHeight = 22, weight = FontWeight.Normal),
    meta = mono(family, size = 13, lineHeight = 18, weight = FontWeight.Normal),
    label = mono(family, size = MIN_TEXT_SIZE, lineHeight = 16, weight = FontWeight.Medium),
    pin = mono(family, size = 40, lineHeight = 48, weight = FontWeight.SemiBold),
    input = mono(family, size = 24, lineHeight = 32, weight = FontWeight.Medium),
    field = mono(family, size = 15, lineHeight = 22, weight = FontWeight.Normal),
)

private fun mono(family: FontFamily, size: Int, lineHeight: Int, weight: FontWeight) =
    TextStyle(fontFamily = family, fontSize = size.sp, lineHeight = lineHeight.sp, fontWeight = weight, shadow = TextShadow)

/** Previews and tests that do not use [LinqTheme] get the system monospace font. */
val LocalLinqMono = staticCompositionLocalOf { linqMonoStyles(FontFamily.Monospace) }

/** The content styles: `MaterialTheme.mono.body` and friends. */
val MaterialTheme.mono: LinqMonoStyles
    @Composable
    @ReadOnlyComposable
    get() = LocalLinqMono.current

/**
 * Geist Mono in the three weights the app uses (400, 500, 600). If the font resource cannot be read, falls back to
 * [FontFamily.Monospace] once that is known.
 */
@Composable
internal fun rememberLinqMonoFamily(): FontFamily {
    val geist = FontFamily(
        Font(Res.font.geist_mono_regular, FontWeight.Normal),
        Font(Res.font.geist_mono_medium, FontWeight.Medium),
        Font(Res.font.geist_mono_semibold, FontWeight.SemiBold),
    )
    val environment = rememberResourceEnvironment()
    val readable by produceState(initialValue = true, environment) {
        value = runCatching { getFontResourceBytes(environment, Res.font.geist_mono_regular) }.isSuccess
    }
    return remember(geist, readable) { if (readable) geist else FontFamily.Monospace }
}
