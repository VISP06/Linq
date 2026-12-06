package com.vishruth.linq.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.vishruth.linq.ui.theme.BackdropBase
import com.vishruth.linq.ui.theme.BackdropGlows
import com.vishruth.linq.ui.theme.BackdropIntensity
import com.vishruth.linq.ui.theme.GlassLinqColors
import com.vishruth.linq.ui.theme.wcagContrast
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.Test

/**
 * WCAG contrast of the text colors on the worst-case backdrop: the base color, each glow at its center, and every two
 * glows in pairs where two overlap, each under every glass fill.
 */
class ContrastTest {
    private val colors = GlassLinqColors
    private val glowColors = BackdropGlows.all.map { it.color.copy(alpha = it.alpha) }

    private val backdrops: List<Color> = buildList {
        add(BackdropBase)
        glowColors.forEach { add(it.compositeOver(BackdropBase)) }
        glowColors.forEachIndexed { i, first ->
            glowColors.drop(i + 1).forEach { second -> add(second.compositeOver(first.compositeOver(BackdropBase))) }
        }
    }

    /** Where body, secondary and semantic text sits: cards, bars, groups, dialogs and pills at rest. */
    private val surfaces = listOf(colors.glassFill, colors.barFill, colors.groupFill, colors.dialogFill, colors.buttonFill)
    private val underGlass = backdrops.flatMap { backdrop -> surfaces.map { it.compositeOver(backdrop) } }

    /** Hovered, pressed and selected controls (white 16% and 20%) only carry primary text. */
    private val underActive = backdrops.flatMap { backdrop ->
        listOf(colors.buttonFillActive, colors.buttonFillProminentActive).map { it.compositeOver(backdrop) }
    }

    private fun worst(text: Color, backgrounds: List<Color> = underGlass) = backgrounds.minOf { wcagContrast(text, it) }

    @Test
    fun theFunctionMatchesKnownWcagValues() {
        assertEquals(21.0, wcagContrast(Color.White, Color.Black), 0.01)
        assertEquals(1.0, wcagContrast(Color.White, Color.White), 0.001)
        assertEquals(4.0 + 0.5, wcagContrast(Color(0xFF767676), Color.White), 0.1)
    }

    @Test
    fun everyTextColorIsAtLeast4Point5ToOneOnTheWorstBackground() {
        for ((name, color) in listOf("text" to colors.text, "secondary" to colors.textSecondary)) {
            assertTrue(worst(color) >= 4.5, "$name ${worst(color)}")
        }
    }

    @Test
    fun theMutedColorUsedForIconsAndDisabledContentIsAtLeast3ToOne() {
        assertTrue(worst(colors.textMuted) >= 3.0, "muted ${worst(colors.textMuted)}")
    }

    @Test
    fun primaryTextOnHoveredPressedAndSelectedControlsIsAtLeast4Point5ToOne() {
        assertTrue(worst(colors.text, underActive) >= 4.5, "active ${worst(colors.text, underActive)}")
    }

    @Test
    fun semanticTextColorsAreAtLeast4Point5ToOne() {
        for ((name, color) in listOf("success" to colors.success, "warning" to colors.warning, "error" to colors.error)) {
            assertTrue(worst(color) >= 4.5, "$name ${worst(color)}")
        }
    }

    @Test
    fun textOnTheSolidPanelIsReadable() {
        val panel = colors.panel.compositeOver(Color.Black)
        assertTrue(wcagContrast(colors.text, panel) >= 4.5)
        assertTrue(wcagContrast(colors.textSecondary, panel) >= 4.5)
        assertTrue(wcagContrast(colors.textMuted, panel) >= 3.0)
    }

    @Test
    fun textOnTheAccentTintedBadgesAndTheUpdatePillIsAtLeast4Point5ToOne() {
        val tints = listOf(colors.laptopBadgeFill, colors.phoneBadgeFill, colors.updateFill)
        val onTint = underGlass.flatMap { under -> tints.map { it.compositeOver(under) } }
        assertTrue(worst(colors.text, onTint) >= 4.5, "badge ${worst(colors.text, onTint)}")
    }

    @Test
    fun theBackdropIsNearBlackAndTheIntensityScalesTheGlows() {
        assertEquals(Color(0xFF07070B), BackdropBase)
        assertEquals(1.0f, BackdropIntensity, 0.0001f)
        assertEquals(listOf(0.22f, 0.26f, 0.18f, 0.16f), BackdropGlows.all.map { it.alpha })
    }

    @Test
    fun raisingTheWhiteFillMakesWhiteTextWorseNotBetter() {
        val raised = backdrops.map { Color.White.copy(alpha = 0.4f).compositeOver(it) }
        assertTrue(worst(colors.text, raised) < worst(colors.text))
    }
}