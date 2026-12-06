package com.vishruth.linq.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.vishruth.linq.ui.theme.BackdropColors
import com.vishruth.linq.ui.theme.BackdropIntensity
import com.vishruth.linq.ui.theme.GlassBlue
import com.vishruth.linq.ui.theme.GlassLinqColors
import com.vishruth.linq.ui.theme.GlassPink
import com.vishruth.linq.ui.theme.GlassViolet
import com.vishruth.linq.ui.theme.tuneBackdrop
import com.vishruth.linq.ui.theme.tuneBackdropAlpha
import com.vishruth.linq.ui.theme.wcagContrast
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test

/** WCAG contrast of the text colors on the worst-case backdrop: each gradient stop and each blob center, under the glass fill. */
class ContrastTest {
    private val colors = GlassLinqColors
    private val stops = listOf(BackdropColors.blue, BackdropColors.violet, BackdropColors.pink)
    private val blobs = listOf(BackdropColors.blobTeal, BackdropColors.blobPink, BackdropColors.blobBlue)

    /** Every opaque background a card can sit on: stops, and each blob center drawn over each stop. */
    private val backdrops: List<Color> = stops + blobs.flatMap { blob ->
        stops.map { stop -> blob.copy(alpha = BackdropColors.blobAlpha).compositeOver(stop) }
    }
    private val underGlass = backdrops.map { colors.glassFill.compositeOver(it) }

    private fun worst(text: Color, backgrounds: List<Color> = underGlass) = backgrounds.minOf { wcagContrast(text, it) }

    @Test
    fun theFunctionMatchesKnownWcagValues() {
        assertEquals(21.0, wcagContrast(Color.White, Color.Black), 0.01)
        assertEquals(1.0, wcagContrast(Color.White, Color.White), 0.001)
        assertEquals(4.0 + 0.5, wcagContrast(Color(0xFF767676), Color.White), 0.1)
    }

    @Test
    fun bodyTextIsAtLeast4Point5ToOneOnEveryCardBackground() {
        assertTrue(worst(colors.text) >= 4.5, "white ${worst(colors.text)}")
        assertTrue(worst(colors.textSecondary) >= 4.5, "secondary ${worst(colors.textSecondary)}")
    }

    @Test
    fun semanticTextColorsAreAtLeast3ToOneAsLargeSemiBoldText() {
        // They are only used at 14 sp SemiBold or larger, which WCAG counts as large text (3:1).
        for ((name, color) in listOf("success" to colors.success, "warning" to colors.warning, "error" to colors.error)) {
            assertTrue(worst(color) >= 3.0, "$name ${worst(color)}")
        }
    }

    @Test
    fun textInTheBlurredBarsAndPillsIsReadableOnTheSolidPanelToo() {
        val panel = colors.panel.compositeOver(Color.Black)
        assertTrue(wcagContrast(colors.text, panel) >= 4.5)
        assertTrue(wcagContrast(colors.textSecondary, panel) >= 4.5)
    }

    @Test
    fun textOnTheSourceBadgesIsAtLeast3ToOneAsLargeSemiBoldText() {
        // The badge label is 14 sp SemiBold, which WCAG counts as large text.
        val onBadge = underGlass.map { colors.badgeFill.compositeOver(it) }
        assertTrue(worst(colors.text, onBadge) >= 3.0, "badge ${worst(colors.text, onBadge)}")
    }

    @Test
    fun intensityOneIsTheBrightLookAndTheDefaultIsTheCalmAnchors() {
        assertEquals(Color(0xFF0048AC), tuneBackdrop(Color(0xFF0048AC), Color(0xFF17448A), 1.0f))
        assertEquals(Color(0xFF17448A), tuneBackdrop(Color(0xFF0048AC), Color(0xFF17448A), 0.65f))
        assertEquals(0.5f, tuneBackdropAlpha(0.5f, 0.35f, 1.0f), 0.0001f)
        assertEquals(0.35f, tuneBackdropAlpha(0.5f, 0.35f, 0.65f), 0.0001f)
        assertEquals(0.65f, BackdropIntensity, 0.0001f)
    }

    @Test
    fun theOriginalTokensWouldHaveFailedWhichIsWhyTheBackdropIsDeepened() {
        val original = listOf(GlassBlue, GlassViolet, GlassPink).map { colors.glassFill.compositeOver(it) }
        assertTrue(worst(colors.text, original) < 4.5)
    }

    @Test
    fun raisingTheWhiteFillMakesWhiteTextWorseNotBetter() {
        val raised = backdrops.map { Color.White.copy(alpha = 0.25f).compositeOver(it) }
        assertTrue(worst(colors.text, raised) < worst(colors.text))
    }
}
