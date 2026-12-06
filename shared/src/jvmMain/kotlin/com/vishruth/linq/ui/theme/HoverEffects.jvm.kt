package com.vishruth.linq.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
internal actual fun rememberGlassHover(kind: GlassHoverKind): GlassHover {
    if (LocalReduceMotion.current) return NoGlassHover
    val spotlightEnabled = !LocalReduceTransparency.current
    val scope = rememberCoroutineScope()
    return remember(kind, spotlightEnabled) { JvmGlassHover(kind, scope, spotlightEnabled) }
}

@Composable
internal actual fun rememberBackdropParallax(): BackdropParallax {
    if (LocalReduceMotion.current) return NoBackdropParallax
    val parallax = remember { JvmBackdropParallax() }
    LaunchedEffect(parallax) { parallax.run() }
    return parallax
}

/** True for the mouse; touch screens and pens do not get hover effects. */
private fun PointerEvent.isMouse(): Boolean = changes.firstOrNull()?.type == PointerType.Mouse

private fun PointerEvent.updatesPosition(): Boolean =
    type == PointerEventType.Enter || type == PointerEventType.Move || type == PointerEventType.Press ||
        type == PointerEventType.Release || type == PointerEventType.Scroll

private fun Outline.toPath(): Path? = when (this) {
    is Outline.Rectangle -> Path().apply { addRect(rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
    is Outline.Generic -> path
}

/** The outline shrunk by [inset], so that outer minus inner is the border ring. Only for rectangles and rounded shapes. */
private fun Outline.toInnerPath(inset: Float): Path? = when (this) {
    is Outline.Rectangle -> Path().apply { addRect(rect.deflate(inset)) }
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect.shrunkBy(inset)) }
    is Outline.Generic -> null
}

private fun RoundRect.shrunkBy(inset: Float): RoundRect = RoundRect(
    left = left + inset,
    top = top + inset,
    right = right - inset,
    bottom = bottom - inset,
    topLeftCornerRadius = topLeftCornerRadius.shrunkBy(inset),
    topRightCornerRadius = topRightCornerRadius.shrunkBy(inset),
    bottomRightCornerRadius = bottomRightCornerRadius.shrunkBy(inset),
    bottomLeftCornerRadius = bottomLeftCornerRadius.shrunkBy(inset),
)

private fun CornerRadius.shrunkBy(inset: Float) = CornerRadius(maxOf(x - inset, 0f), maxOf(y - inset, 0f))

private fun CacheDrawScope.outlineOf(shape: Shape): Outline = shape.createOutline(size, layoutDirection, this)

/**
 * Hover state of one element. The pointer position and the two fade values are snapshot state that is only read in
 * draw and graphics-layer lambdas, so moving the mouse redraws this element and nothing else. Nothing is allocated per
 * pointer event; the fades start (a small allocation) only on enter and exit.
 */
private class JvmGlassHover(
    kind: GlassHoverKind,
    private val scope: CoroutineScope,
    private val spotlightEnabled: Boolean,
) : GlassHover {
    private val x = mutableFloatStateOf(0f)
    private val y = mutableFloatStateOf(0f)
    private val glow = Animatable(0f)
    private val liftAmount = Animatable(0f)
    private var inside = false
    private var originX = 0f
    private var originY = 0f
    private var rootWidth = 0f
    private var rootHeight = 0f
    private val radiusDp = HoverGeometry.glowRadiusDp(kind)

    override val track: Modifier = Modifier.onGloballyPositioned { coordinates ->
        val origin = coordinates.positionInRoot()
        originX = origin.x
        originY = origin.y
        val root = coordinates.findRootCoordinates().size
        rootWidth = root.width.toFloat()
        rootHeight = root.height.toFloat()
    }.pointerInput(this) {
        awaitPointerEventScope {
            while (true) {
                // The initial pass sees events first and consumes nothing: clicks, scrolling and text selection are untouched.
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (!event.isMouse()) continue
                if (event.updatesPosition()) {
                    val position = event.changes[0].position
                    x.floatValue = position.x
                    y.floatValue = position.y
                    setInside(true)
                } else if (event.type == PointerEventType.Exit) {
                    setInside(false)
                }
            }
        }
    }

    private fun setInside(value: Boolean) {
        if (inside == value) return
        inside = value
        val target = if (value) 1f else 0f
        scope.launch { glow.animateTo(target, tween(HoverGeometry.FADE_MILLIS)) }
        scope.launch { liftAmount.animateTo(target, spring(stiffness = Spring.StiffnessLow)) }
    }

    override val lift: Modifier = Modifier.graphicsLayer {
        val scale = 1f + (HoverGeometry.CARD_LIFT_SCALE - 1f) * liftAmount.value
        scaleX = scale
        scaleY = scale
    }

    /** The index of the backdrop glow nearest to the pointer, so the highlight takes on that glow's hue. */
    private fun nearestGlow(pointerX: Float, pointerY: Float): Int {
        if (rootWidth <= 0f || rootHeight <= 0f) return 0
        return HoverGeometry.nearestGlow((originX + pointerX) / rootWidth, (originY + pointerY) / rootHeight)
    }

    override fun borderGlow(shape: Shape): Modifier {
        if (!spotlightEnabled) return Modifier
        return Modifier.drawWithCache {
            val outline = outlineOf(shape)
            val outer = outline.toPath()
            val inner = outline.toInnerPath(BORDER_WIDTH_DP.dp.toPx())
            val radius = radiusDp.dp.toPx()
            val brushes = tintedBrushes(HoverGeometry.BORDER_GLOW_ALPHA, radius)
            onDrawWithContent {
                drawContent()
                val alpha = glow.value
                if (alpha > 0f && outer != null && inner != null) {
                    val cx = HoverGeometry.clampToBounds(x.floatValue, size.width)
                    val cy = HoverGeometry.clampToBounds(y.floatValue, size.height)
                    clipPath(outer) {
                        clipPath(inner, ClipOp.Difference) {
                            translate(cx, cy) { drawCircle(brushes[nearestGlow(cx, cy)], radius, Offset.Zero, alpha) }
                        }
                    }
                }
            }
        }
    }

    override fun spotlight(shape: Shape): Modifier {
        if (!spotlightEnabled) return Modifier
        return Modifier.drawWithCache {
            val outer = outlineOf(shape).toPath()
            val radius = radiusDp.dp.toPx()
            val brushes = tintedBrushes(HoverGeometry.SPOTLIGHT_ALPHA, radius)
            onDrawWithContent {
                val alpha = glow.value
                if (alpha > 0f && outer != null) {
                    val cx = HoverGeometry.clampToBounds(x.floatValue, size.width)
                    val cy = HoverGeometry.clampToBounds(y.floatValue, size.height)
                    clipPath(outer) { translate(cx, cy) { drawCircle(brushes[nearestGlow(cx, cy)], radius, Offset.Zero, alpha) } }
                }
                drawContent()
            }
        }
    }

    /** One brush per backdrop glow: white with a touch of that glow's hue, fading to transparent. Built once per size. */
    private fun tintedBrushes(alpha: Float, radius: Float): List<Brush> = BackdropGlows.all.map { glow ->
        Brush.radialGradient(listOf(HoverGeometry.highlight(glow.color, alpha), Color.Transparent), center = Offset.Zero, radius = radius)
    }

    private companion object {
        const val BORDER_WIDTH_DP = 1f
    }
}

/**
 * One pointer listener for the whole window. It stores the target in plain fields and wakes [run], which moves a
 * critically damped spring toward it once per frame and only until it settles (so nothing runs while the mouse rests
 * or has left the window). The glows read the result in their draw lambda, so nothing recomposes.
 */
private class JvmBackdropParallax : BackdropParallax {
    private val currentX = mutableFloatStateOf(0f)
    private val currentY = mutableFloatStateOf(0f)
    private var targetX = 0f
    private var targetY = 0f
    private val springX = ParallaxSpring()
    private val springY = ParallaxSpring()
    private val wake = Channel<Unit>(Channel.CONFLATED)

    override val listen: Modifier = Modifier.pointerInput(this) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (!event.isMouse()) continue
                if (event.updatesPosition()) {
                    val position = event.changes[0].position
                    targetX = HoverGeometry.normalizedPointer(position.x, size.width.toFloat())
                    targetY = HoverGeometry.normalizedPointer(position.y, size.height.toFloat())
                    wake.trySend(Unit)
                } else if (event.type == PointerEventType.Exit) {
                    targetX = 0f
                    targetY = 0f
                    wake.trySend(Unit)
                }
            }
        }
    }

    suspend fun run() {
        while (true) {
            wake.receive()
            var lastNanos = 0L
            var settled = false
            while (!settled) {
                withFrameNanos { now ->
                    val dt = if (lastNanos == 0L) FIRST_FRAME_SECONDS else (now - lastNanos) / NANOS_PER_SECOND
                    lastNanos = now
                    val settledX = springX.step(targetX, dt)
                    val settledY = springY.step(targetY, dt)
                    currentX.floatValue = springX.value
                    currentY.floatValue = springY.value
                    settled = settledX && settledY
                }
            }
        }
    }

    override fun shiftX(factor: Float, unitPx: Float): Float = HoverGeometry.parallaxShift(currentX.floatValue, factor, unitPx)

    override fun shiftY(factor: Float, unitPx: Float): Float = HoverGeometry.parallaxShift(currentY.floatValue, factor, unitPx)

    private companion object {
        const val FIRST_FRAME_SECONDS = 1f / 60f
        const val NANOS_PER_SECOND = 1_000_000_000f
    }
}
