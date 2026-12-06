package com.vishruth.linq.ui.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.rememberHazeState

/** The [HazeState] of the current [GlassBackdrop], or null (previews, tests) where nothing is blurred. */
val LocalGlassHaze = staticCompositionLocalOf<HazeState?> { null }

/** Marks this content (the scrolling feed) as something the blurred bars and pills show through. */
@Composable
fun Modifier.glassSource(): Modifier {
    val haze = LocalGlassHaze.current ?: return this
    return hazeSource(haze)
}

/**
 * The near-black [BackdropBase] with four large soft glows ([BackdropGlows]), behind every screen. The glows are
 * radial gradients that fade to transparent (no blur modifier: it is unsupported below Android 12 and expensive).
 * Everything is drawn in one cached draw pass: brushes are rebuilt only when the size changes, nothing is allocated per
 * frame. The backdrop is also the [hazeSource] the blurred glass surfaces show. On Desktop the glows drift up to 24 dp
 * toward the cursor (see [rememberBackdropParallax]).
 */
@Composable
fun GlassBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val haze = rememberHazeState()
    val parallax = rememberBackdropParallax()
    CompositionLocalProvider(LocalGlassHaze provides haze) {
        Box(modifier = modifier.then(parallax.listen)) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .hazeSource(haze)
                    .drawWithCache {
                        val unitPx = HoverGeometry.PARALLAX_UNIT_DP.dp.toPx()
                        val layers = BackdropGlows.all.map { glow ->
                            val radius = glow.diameterDp.dp.toPx() / 2
                            val center = Offset(size.width * glow.x, size.height * glow.y)
                            val brush = Brush.radialGradient(
                                0f to glow.color.copy(alpha = glow.alpha),
                                GLOW_MID_STOP to glow.color.copy(alpha = glow.alpha * GLOW_MID_FRACTION),
                                1f to Color.Transparent,
                                center = center,
                                radius = radius,
                            )
                            GlowLayer(center, radius, glow.factor, brush)
                        }
                        // The parallax shift is read here, in the draw phase only: moving the mouse never recomposes.
                        onDrawBehind {
                            drawRect(BackdropBase)
                            layers.forEach { layer ->
                                translate(parallax.shiftX(layer.factor, unitPx), parallax.shiftY(layer.factor, unitPx)) {
                                    drawCircle(layer.brush, layer.radius, layer.center)
                                }
                            }
                        }
                    },
            )
            content()
        }
    }
}

private class GlowLayer(val center: Offset, val radius: Float, val factor: Float, val brush: Brush)

private const val GLOW_MID_STOP = 0.45f
private const val GLOW_MID_FRACTION = 0.4f
