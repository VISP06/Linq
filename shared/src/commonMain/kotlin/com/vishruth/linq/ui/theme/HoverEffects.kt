package com.vishruth.linq.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp

/** Which size of cursor effect an element gets: a large radius for cards, a small one for buttons, pills and icons. */
enum class GlassHoverKind { CARD, CONTROL }

/**
 * Cursor-reactive effects of a glass element (Desktop only; the Android implementation does nothing). Every part is a
 * [Modifier] that never consumes pointer events and never recomposes: the pointer position is read in the draw phase.
 */
@Stable
internal interface GlassHover {
    /** Follows the mouse over the element. Put it first in the chain. */
    val track: Modifier

    /** The soft shadow of a card, which on Desktop grows and lifts the card a little while hovered. */
    fun liftAndShadow(shape: Shape, elevation: Dp, shadowColor: Color): Modifier

    /** A brighter 1 dp border near the pointer. Put it just outside `Modifier.border`. */
    fun borderGlow(shape: Shape): Modifier

    /** A soft radial highlight under the pointer, behind the content. Put it just inside `Modifier.border`. */
    fun spotlight(shape: Shape): Modifier
}

/** No effects: the plain static shadow and nothing else. Used on Android, in tests and when effects are switched off. */
internal object NoGlassHover : GlassHover {
    override val track: Modifier = Modifier

    override fun liftAndShadow(shape: Shape, elevation: Dp, shadowColor: Color): Modifier =
        Modifier.shadow(elevation, shape, clip = false, ambientColor = shadowColor, spotColor = shadowColor)

    override fun borderGlow(shape: Shape): Modifier = Modifier

    override fun spotlight(shape: Shape): Modifier = Modifier
}

/**
 * The hover effects for one element, or [NoGlassHover] where there are none (Android) or while Reduce motion is on.
 * With Reduce transparency on, the lift stays but the spotlight and border glow are off.
 */
@Composable
internal expect fun rememberGlassHover(kind: GlassHoverKind): GlassHover

/**
 * The window-level parallax of the backdrop blobs. [listen] is one pointer listener for the whole window; the blobs read
 * [shiftX] and [shiftY] only while drawing.
 */
@Stable
internal interface BackdropParallax {
    val listen: Modifier

    /** The horizontal shift in pixels of a blob with this [factor], for the current pointer position. */
    fun shiftX(factor: Float, unitPx: Float): Float

    fun shiftY(factor: Float, unitPx: Float): Float
}

/** No parallax. */
internal object NoBackdropParallax : BackdropParallax {
    override val listen: Modifier = Modifier

    override fun shiftX(factor: Float, unitPx: Float): Float = 0f

    override fun shiftY(factor: Float, unitPx: Float): Float = 0f
}

@Composable
internal expect fun rememberBackdropParallax(): BackdropParallax
