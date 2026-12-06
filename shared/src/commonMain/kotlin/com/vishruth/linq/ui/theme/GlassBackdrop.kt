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
 * The bright 135-degree gradient (blue, violet at 50%, pink) with three large soft color blobs, behind every screen.
 * The blobs are fixed radial gradients that fade to transparent (no blur modifier: it is unsupported below Android 12
 * and expensive). Everything is drawn in one cached draw pass: brushes are rebuilt only when the size changes.
 * The backdrop is also the [hazeSource] the blurred glass surfaces show. On Desktop the blobs drift up to 24 dp toward
 * the cursor (see [rememberBackdropParallax]).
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
                        val gradient = Brush.linearGradient(
                            0f to BackdropColors.blue,
                            0.5f to BackdropColors.violet,
                            1f to BackdropColors.pink,
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        )
                        val radius = BLOB_DIAMETER.dp.toPx() / 2
        val unitPx = HoverGeometry.PARALLAX_UNIT_DP.dp.toPx()
                        val blobs = BLOBS.map { blob ->
                            val center = Offset(size.width * blob.x, size.height * blob.y)
                            Triple(center, blob.factor, Brush.radialGradient(listOf(blob.color.copy(alpha = BackdropColors.blobAlpha), Color.Transparent), center, radius))
                        }
                        // The parallax shift is read here, in the draw phase only: moving the mouse never recomposes.
                        onDrawBehind {
                            drawRect(gradient)
                            blobs.forEach { (center, factor, brush) ->
                                translate(parallax.shiftX(factor, unitPx), parallax.shiftY(factor, unitPx)) { drawCircle(brush, radius, center) }
                            }
                        }
                    },
            )
            content()
        }
    }
}

private class Blob(val color: Color, val x: Float, val y: Float, val factor: Float)

private const val BLOB_DIAMETER = 448

private val BLOBS = listOf(
    Blob(BackdropColors.blobTeal, 0.1f, 0.12f, HoverGeometry.PARALLAX_MEDIUM),
    Blob(BackdropColors.blobPink, 0.95f, 0.5f, HoverGeometry.PARALLAX_FAST),
    Blob(BackdropColors.blobBlue, 0.15f, 0.95f, HoverGeometry.PARALLAX_SLOW),
)
