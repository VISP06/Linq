package com.vishruth.linq.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.HazeInput

/** Corner radii of the glass surfaces: 24 dp cards, bars and dialogs, 12 dp buttons, fully rounded pills. */
object GlassShapes {
    val card = RoundedCornerShape(24.dp)
    val bar = RoundedCornerShape(24.dp)
    val dialog = RoundedCornerShape(24.dp)
    val button = RoundedCornerShape(12.dp)
    val well = RoundedCornerShape(12.dp)
    val pill = CircleShape
}

/** How much of the backdrop a glass surface blurs: only bars, dialogs, the preview and status pills use it. */
enum class GlassBlur(val radius: Dp) {
    NONE(0.dp),
    SMALL(10.dp),
    LARGE(20.dp),
}

/** Bars and dialogs get a very faint white outer glow (a white 4% shadow); nothing else casts a shadow on the dark backdrop. */
private val GLOW_ELEVATION = 12.dp
private const val TINT_ALPHA = 0.2f
private const val PRESSED_SCALE = 0.97f
private const val HOVER_SCALE = 1.05f
private const val HOVER_MILLIS = 150
private const val DISABLED_ALPHA = 0.4f
private const val FALLBACK_TINT_ALPHA = 0.7f
private val FOCUS_RING_WIDTH = 2.dp
private val FOCUS_RING_OFFSET = 3.dp

/**
 * The scale of a control: springs to 0.97 while pressed (touch), eases to 1.05 over 150 ms while hovered (mouse),
 * 1 otherwise. Always 1 when Reduce motion is on. Apply with [pressScaled].
 */
@Composable
fun rememberPressScale(interactionSource: InteractionSource, hoverScale: Boolean = false): Float {
    val reduceMotion = LocalReduceMotion.current
    val pressed by interactionSource.collectIsPressedAsState()
    val hovered by interactionSource.collectIsHoveredAsState()
    val target = when {
        reduceMotion -> 1f
        pressed -> PRESSED_SCALE
        hovered && hoverScale -> HOVER_SCALE
        else -> 1f
    }
    val scale by animateFloatAsState(
        targetValue = target,
        animationSpec = if (pressed) {
            spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium)
        } else {
            tween(HOVER_MILLIS)
        },
        label = "pressScale",
    )
    return scale
}

/** Scales the content by [scale] (from [rememberPressScale]) without affecting layout. */
fun Modifier.pressScaled(scale: Float): Modifier = if (scale == 1f) this else graphicsLayer {
    scaleX = scale
    scaleY = scale
}

/**
 * A 2 dp white outline, 3 dp outside [shape], while [interactionSource] has keyboard focus. It is drawn outside the
 * control's bounds, so it never changes the layout.
 */
@Composable
fun Modifier.focusRing(interactionSource: InteractionSource, shape: Shape): Modifier {
    val focused by interactionSource.collectIsFocusedAsState()
    if (!focused) return this
    return drawWithContent {
        drawContent()
        val offset = FOCUS_RING_OFFSET.toPx()
        val outline = shape.createOutline(Size(size.width + 2 * offset, size.height + 2 * offset), layoutDirection, this)
        translate(-offset, -offset) { drawOutline(outline, Color.White, style = Stroke(FOCUS_RING_WIDTH.toPx())) }
    }
}

/** The edge light of a glass border: white 22% at the top edge fading to white 6% at the bottom edge. */
private val EdgeLight = Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.22f), Color.White.copy(alpha = 0.06f)))

/** The 1 dp border brush of a glass surface: the [EdgeLight] gradient, or the plain panel border with Reduce transparency. */
@Composable
private fun glassBorderBrush(): Brush =
    if (LocalReduceTransparency.current) SolidColor(LocalLinqColors.current.panelBorder) else EdgeLight

private fun blurStyle(radius: Dp, fallbackTint: Color) = HazeBlurStyle {
    blurRadius(radius)
    noiseFactor(0f)
    colorEffects(listOf(HazeColorEffect.tint(Color(0xFF07070B).copy(alpha = TINT_ALPHA))))
    fallbackColorEffect(HazeColorEffect.tint(fallbackTint))
}

/** Blurs what is behind this surface (the backdrop and the feed), unless Reduce transparency is on or there is none. */
@Composable
private fun Modifier.glassBlur(blur: GlassBlur): Modifier {
    val haze = LocalGlassHaze.current
    if (blur == GlassBlur.NONE || haze == null || LocalReduceTransparency.current) return this
    val tint = LocalLinqColors.current.panel.copy(alpha = FALLBACK_TINT_ALPHA)
    val style = remember(blur, tint) { blurStyle(blur.radius, tint) }
    return hazeBlur(input = HazeInput.Sources(haze), style = style)
}

/**
 * A glass surface: translucent [fill] (the solid panel when Reduce transparency is on), a 1 dp border that is lighter at
 * the top edge, [shape], and, when [blur] is set, a very faint outer glow. [blur] adds a real backdrop blur for bars,
 * dialogs and status pills; cards leave it off.
 * [hoverEffects] adds the Desktop cursor spotlight, border glow and lift (cards only; nothing on Android).
 * Content is drawn in white.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = GlassShapes.card,
    fill: Color = LocalLinqColors.current.glassFill,
    blur: GlassBlur = GlassBlur.NONE,
    hoverEffects: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalLinqColors.current
    val solid = fill.takeUnless { LocalReduceTransparency.current } ?: colors.panel
    val hover = if (hoverEffects) rememberGlassHover(GlassHoverKind.CARD) else NoGlassHover
    Box(
        modifier = modifier
            .then(hover.track)
            .then(hover.lift)
            .then(if (blur == GlassBlur.NONE) Modifier else Modifier.shadow(GLOW_ELEVATION, shape, clip = false, ambientColor = colors.outerGlow, spotColor = colors.outerGlow))
            .clip(shape)
            .glassBlur(blur)
            .background(solid)
            .then(hover.borderGlow(shape))
            .border(1.dp, glassBorderBrush(), shape)
            .then(hover.spotlight(shape)),
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.text) { content() }
    }
}

/** A feed or settings card: [GlassSurface] with card corners and padding around a column. Settings cards pass the text-heavy groupFill. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    fill: Color = LocalLinqColors.current.glassFill,
    contentPadding: PaddingValues = PaddingValues(Spacing.lg),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Spacing.sm),
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassSurface(modifier = modifier, fill = fill, hoverEffects = true) {
        Column(modifier = Modifier.padding(contentPadding), verticalArrangement = verticalArrangement, content = content)
    }
}

/** A lighter "well" inside a card (white 9%, no border): file icons, PIN boxes, nested rows. */
@Composable
fun GlassWell(modifier: Modifier = Modifier, shape: Shape = GlassShapes.well, content: @Composable BoxScope.() -> Unit) {
    val colors = LocalLinqColors.current
    val fill = if (LocalReduceTransparency.current) colors.buttonFillActive.compositeOver(colors.panel) else colors.buttonFill
    Box(modifier = modifier.clip(shape).background(fill), content = content)
}

/** The 0.5 dp hairline (white 12%) between rows of a grouped card. */
@Composable
fun GlassDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, thickness = 0.5.dp, color = LocalLinqColors.current.divider)
}

/**
 * A pill: [container] fill (or the panel with Reduce transparency), a gradient hairline border, a small backdrop blur, a 48 dp
 * touch target when clickable, the hover/press scale and the keyboard focus ring. [emphasized] marks the selected
 * pill with a stronger fill and border. Without [onClick] it is a static label (for example a status chip).
 */
@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    container: Color = LocalLinqColors.current.buttonFill,
    content: Color = LocalLinqColors.current.text,
    emphasized: Boolean = false,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = Spacing.md, vertical = Spacing.xs + 2.dp),
    body: @Composable RowScope.() -> Unit,
) {
    val colors = LocalLinqColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    val hover = rememberGlassHover(GlassHoverKind.CONTROL)
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val reduce = LocalReduceTransparency.current
    val fill = when {
        reduce && emphasized -> colors.buttonFillProminentActive.compositeOver(colors.panel)
        reduce -> colors.panel
        emphasized -> colors.buttonFillProminentActive
        else -> container
    }
    val highlight = if (onClick != null && !emphasized && (hovered || pressed)) colors.buttonFillActive else Color.Transparent
    val borderBrush = if (emphasized) SolidColor(Color.White.copy(alpha = EMPHASIZED_BORDER_ALPHA)) else glassBorderBrush()
    val clickable = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .pressScaled(scale)
            .focusRing(interaction, GlassShapes.pill)
            .clip(GlassShapes.pill)
            .clickable(interaction, ripple(), onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
    } else {
        Modifier.clip(GlassShapes.pill)
    }
    Row(
        modifier = modifier
            .then(clickable)
            .then(hover.track)
            .glassBlur(GlassBlur.SMALL)
            .background(fill)
            .background(highlight)
            .then(hover.borderGlow(GlassShapes.pill))
            .border(1.dp, borderBrush, GlassShapes.pill)
            .then(hover.spotlight(GlassShapes.pill))
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs + 2.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides content) { body() }
    }
}

private const val EMPHASIZED_BORDER_ALPHA = 0.5f

/** How prominent a [GlassButton] is: [PROMINENT] has a stronger fill (white 16%), [TONAL] the usual white 9%. */
enum class GlassButtonStyle { PROMINENT, TONAL }

/**
 * A 12 dp-cornered button with an optional leading icon, 48 dp high. 9% white fill that brightens to 16% on hover and press,
 * desktop hover scales to 1.05, touch press springs to 0.97 (both off with Reduce motion), keyboard focus ring.
 * [busy] shows a small spinner in place of the icon.
 */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    style: GlassButtonStyle = GlassButtonStyle.TONAL,
    iconRotation: Float = 0f,
    busy: Boolean = false,
) {
    val colors = LocalLinqColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, hoverScale = true)
    val hover = rememberGlassHover(GlassHoverKind.CONTROL)
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val active = enabled && (hovered || pressed)
    val prominent = style == GlassButtonStyle.PROMINENT
    val fill = when {
        prominent && active -> colors.buttonFillProminentActive
        prominent -> colors.buttonFillProminent
        active -> colors.buttonFillActive
        else -> colors.buttonFill
    }
    val base = if (LocalReduceTransparency.current) colors.panel else Color.Transparent
    val alpha = if (enabled) 1f else DISABLED_ALPHA
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = Spacing.minTouchTarget)
            .pressScaled(scale)
            .graphicsLayer { this.alpha = alpha }
            .focusRing(interaction, GlassShapes.button)
            .clip(GlassShapes.button)
            .clickable(interaction, ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
            .then(hover.track)
            .background(base)
            .background(fill)
            .then(hover.borderGlow(GlassShapes.button))
            .border(1.dp, glassBorderBrush(), GlassShapes.button)
            .then(hover.spotlight(GlassShapes.button))
            .padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
    ) {
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = Spacing.progressStroke, color = colors.text)
        } else if (icon != null) {
            Icon(icon, contentDescription = null, tint = colors.text, modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = iconRotation })
        }
        // One line: a button never wraps letter by letter; rows of buttons use FlowRow to move to the next line.
        Text(text, style = MaterialTheme.typography.labelLarge, color = colors.text, maxLines = 1, softWrap = false)
    }
}

/** A white icon button (48 dp touch target) with a hover highlight, the press spring and the keyboard focus ring. */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalLinqColors.current.text,
) {
    val colors = LocalLinqColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, hoverScale = true)
    val hover = rememberGlassHover(GlassHoverKind.CONTROL)
    val hovered by interaction.collectIsHoveredAsState()
    IconButton(
        onClick = onClick,
        modifier = modifier
            .pressScaled(scale)
            .focusRing(interaction, CircleShape)
            .then(hover.track)
            .background(if (hovered) colors.buttonFillActive else Color.Transparent, CircleShape)
            .then(hover.borderGlow(CircleShape))
            .then(hover.spotlight(CircleShape)),
        interactionSource = interaction,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint)
    }
}
