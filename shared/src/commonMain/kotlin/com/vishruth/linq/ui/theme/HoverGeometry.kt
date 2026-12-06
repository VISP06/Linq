package com.vishruth.linq.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.sqrt

/** The numbers and the pure math behind the Desktop cursor effects (see `HoverEffects`). */
object HoverGeometry {
    const val SPOTLIGHT_ALPHA = 0.12f
    const val BORDER_GLOW_ALPHA = 0.55f
    const val CARD_RADIUS_DP = 160f
    const val CONTROL_RADIUS_DP = 80f
    const val FADE_MILLIS = 150
    const val CARD_LIFT_SCALE = 1.01f

    /** How much of the nearest backdrop glow's hue the cursor highlight takes on. */
    const val GLOW_TINT_MIX = 0.15f

    /** A glow moves at most `PARALLAX_UNIT_DP * factor` dp from its rest position: 24 dp for the 1.5x glow. */
    const val PARALLAX_UNIT_DP = 16f
    const val PARALLAX_SLOW = 0.5f
    const val PARALLAX_MEDIUM = 1f
    const val PARALLAX_FAST = 1.5f

    /** Keeps a pointer coordinate inside an element of size [extent] (0 for an empty element). */
    fun clampToBounds(value: Float, extent: Float): Float = value.coerceIn(0f, maxOf(extent, 0f))

    /** The pointer position along an axis of size [extent] as -1 (start) .. 1 (end); 0 when the size is unknown. */
    fun normalizedPointer(value: Float, extent: Float): Float =
        if (extent <= 0f) 0f else (value / extent * 2f - 1f).coerceIn(-1f, 1f)

    /** The shift of a glow toward the cursor, in pixels, for a normalized pointer position and a glow [factor]. */
    fun parallaxShift(normalized: Float, factor: Float, unitPx: Float): Float = normalized.coerceIn(-1f, 1f) * factor * unitPx

    /** The index in [BackdropGlows.all] of the glow nearest to a point given as fractions (0..1) of the window. */
    fun nearestGlow(fractionX: Float, fractionY: Float): Int {
        var best = 0
        var bestDistance = Float.MAX_VALUE
        BackdropGlows.all.forEachIndexed { index, glow ->
            val dx = glow.x - fractionX
            val dy = glow.y - fractionY
            val distance = dx * dx + dy * dy
            if (distance < bestDistance) {
                bestDistance = distance
                best = index
            }
        }
        return best
    }

    /** White with [GLOW_TINT_MIX] of [hue] mixed in at the given [alpha]. */
    fun highlight(hue: Color, alpha: Float): Color = lerp(Color.White, hue, GLOW_TINT_MIX).copy(alpha = alpha)

    fun glowRadiusDp(kind: GlassHoverKind): Float = when (kind) {
        GlassHoverKind.CARD -> CARD_RADIUS_DP
        GlassHoverKind.CONTROL -> CONTROL_RADIUS_DP
    }
}

/**
 * A critically damped spring with low [stiffness], integrated by hand so the parallax needs no allocation per frame.
 * Call [step] once per frame with the current target.
 */
class ParallaxSpring(private val stiffness: Float = DEFAULT_STIFFNESS) {
    var value = 0f
        private set
    private var velocity = 0f
    private val damping = 2f * sqrt(stiffness)

    /** Advances by [dtSeconds] toward [target]. Returns true once the value has settled on it. */
    fun step(target: Float, dtSeconds: Float): Boolean {
        val dt = dtSeconds.coerceIn(0f, MAX_STEP_SECONDS)
        velocity += ((target - value) * stiffness - velocity * damping) * dt
        value += velocity * dt
        val settled = kotlin.math.abs(target - value) < SETTLE_DISTANCE && kotlin.math.abs(velocity) < SETTLE_DISTANCE
        if (settled) {
            value = target
            velocity = 0f
        }
        return settled
    }

    private companion object {
        const val DEFAULT_STIFFNESS = 14f
        const val MAX_STEP_SECONDS = 1f / 30f
        const val SETTLE_DISTANCE = 0.001f
    }
}

