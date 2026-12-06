package com.vishruth.linq.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * One soft glow of the backdrop: a radial gradient of [color] that fades to transparent over [diameterDp]. [x] and [y]
 * place its center as a fraction of the window; [factor] is how far it follows the cursor (see [HoverGeometry]).
 */
class BackdropGlow(
    val color: Color,
    private val baseAlpha: Float,
    val diameterDp: Float,
    val x: Float,
    val y: Float,
    val factor: Float,
) {
    /** The opacity at the center, scaled by [BackdropIntensity]. */
    val alpha: Float get() = (baseAlpha * BackdropIntensity).coerceIn(0f, 1f)
}

/** The four glows, in different corners and edges so they overlap slightly behind the content. */
object BackdropGlows {
    val all: List<BackdropGlow> = listOf(
        BackdropGlow(GlassBlue, 0.22f, 480f, 0.05f, 0.08f, HoverGeometry.PARALLAX_MEDIUM),
        BackdropGlow(GlassViolet, 0.26f, 520f, 0.98f, 0.36f, HoverGeometry.PARALLAX_FAST),
        BackdropGlow(GlassPink, 0.18f, 440f, 0.02f, 0.72f, HoverGeometry.PARALLAX_SLOW),
        BackdropGlow(GlassTeal, 0.16f, 420f, 0.88f, 0.96f, HoverGeometry.PARALLAX_MEDIUM),
    )
}
