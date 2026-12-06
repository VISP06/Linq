package com.vishruth.linq.ui

import androidx.compose.ui.graphics.Color
import com.vishruth.linq.ui.theme.GlassHoverKind
import com.vishruth.linq.ui.theme.HoverGeometry
import com.vishruth.linq.ui.theme.ParallaxSpring
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HoverGeometryTest {
    @Test
    fun theSpotlightPointIsClampedInsideTheElement() {
        assertEquals(0f, HoverGeometry.clampToBounds(-12f, 300f))
        assertEquals(300f, HoverGeometry.clampToBounds(480f, 300f))
        assertEquals(120f, HoverGeometry.clampToBounds(120f, 300f))
        assertEquals(0f, HoverGeometry.clampToBounds(50f, -5f))
    }

    @Test
    fun theNormalizedPointerSpansMinusOneToOneAndIsZeroInTheMiddle() {
        assertEquals(-1f, HoverGeometry.normalizedPointer(0f, 800f))
        assertEquals(0f, HoverGeometry.normalizedPointer(400f, 800f))
        assertEquals(1f, HoverGeometry.normalizedPointer(800f, 800f))
        assertEquals(1f, HoverGeometry.normalizedPointer(5_000f, 800f))
        assertEquals(0f, HoverGeometry.normalizedPointer(10f, 0f))
    }

    @Test
    fun theParallaxShiftFollowsTheCursorAndNeverExceeds24DpForTheFastestBlob() {
        val unit = 16f
        assertEquals(24f, HoverGeometry.parallaxShift(1f, HoverGeometry.PARALLAX_FAST, unit))
        assertEquals(-24f, HoverGeometry.parallaxShift(-1f, HoverGeometry.PARALLAX_FAST, unit))
        assertEquals(8f, HoverGeometry.parallaxShift(1f, HoverGeometry.PARALLAX_SLOW, unit))
        assertEquals(16f, HoverGeometry.parallaxShift(1f, HoverGeometry.PARALLAX_MEDIUM, unit))
        assertEquals(0f, HoverGeometry.parallaxShift(0f, HoverGeometry.PARALLAX_FAST, unit))
        assertEquals(24f, HoverGeometry.parallaxShift(7f, HoverGeometry.PARALLAX_FAST, unit))
    }

    @Test
    fun theGlowParametersMatchTheSpec() {
        assertEquals(160f, HoverGeometry.glowRadiusDp(GlassHoverKind.CARD))
        assertEquals(80f, HoverGeometry.glowRadiusDp(GlassHoverKind.CONTROL))
        assertEquals(0.12f, HoverGeometry.SPOTLIGHT_ALPHA)
        assertEquals(0.55f, HoverGeometry.BORDER_GLOW_ALPHA)
        assertEquals(150, HoverGeometry.FADE_MILLIS)
        assertEquals(1.01f, HoverGeometry.CARD_LIFT_SCALE)
    }

    @Test
    fun theHighlightIsNearlyWhiteWithAFifteenPercentMixOfTheNearestGlowHue() {
        assertEquals(0, HoverGeometry.nearestGlow(0.1f, 0.1f))
        assertEquals(1, HoverGeometry.nearestGlow(0.95f, 0.3f))
        assertEquals(2, HoverGeometry.nearestGlow(0.0f, 0.8f))
        assertEquals(3, HoverGeometry.nearestGlow(0.9f, 0.9f))
        val blue = HoverGeometry.highlight(Color(0xFF0000FF), 0.12f)
        assertEquals(0.12f, blue.alpha, 0.005f)
        assertTrue(blue.red in 0.8f..0.9f, "red ${blue.red}")
        assertTrue(blue.blue > 0.99f)
    }

    @Test
    fun theSpringDriftsSlowlyToItsTargetWithoutOvershootAndSettles() {
        val spring = ParallaxSpring()
        var steps = 0
        var peak = 0f
        while (!spring.step(1f, 1f / 60f)) {
            peak = maxOf(peak, spring.value)
            steps++
            assertTrue(steps < 2_000, "did not settle")
        }
        assertTrue(peak <= 1.0001f, "overshoot $peak")
        assertTrue(steps > 60, "too fast to feel like a drift: $steps frames")
        assertEquals(1f, spring.value)
        assertTrue(abs(spring.value - 1f) < 0.0001f)
    }

    @Test
    fun theSpringStaysPutWhenAlreadyAtTheTarget() {
        val spring = ParallaxSpring()
        assertTrue(spring.step(0f, 1f / 60f))
        assertEquals(0f, spring.value)
    }
}
