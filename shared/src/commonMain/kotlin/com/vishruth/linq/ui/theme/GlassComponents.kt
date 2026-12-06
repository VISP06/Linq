package com.vishruth.linq.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Corner radii of the glass surfaces: continuous-looking rounded rectangles and full pills. */
object GlassShapes {
    val card = RoundedCornerShape(22.dp)
    val bar = RoundedCornerShape(24.dp)
    val well = RoundedCornerShape(14.dp)
    val pill = CircleShape
}

/** Elevation of the soft ambient shadow under glass (kept low; the shadow color is translucent ink). */
object GlassElevation {
    val card = 2.dp
    val bar = 6.dp
    val modal = 6.dp
}

private const val PRESSED_SCALE = 0.97f

/**
 * The scale of a pressed control: springs to 0.97 while pressed and back. Apply it with
 * `Modifier.graphicsLayer { scaleX = it; scaleY = it }` (see [pressScaled]).
 */
@Composable
fun rememberPressScale(interactionSource: InteractionSource): Float {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) PRESSED_SCALE else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "pressScale",
    )
    return scale
}

/** Scales the content by [scale] (from [rememberPressScale]) without affecting layout. */
fun Modifier.pressScaled(scale: Float): Modifier = graphicsLayer {
    scaleX = scale
    scaleY = scale
}

/** The specular hairline border of glass: bright at the top edge, a faint ink shade at the bottom. */
fun specularBorder(colors: LinqColors): Brush = Brush.verticalGradient(listOf(colors.specularTop, colors.specularBottom))

/**
 * The paper canvas with two soft light blooms (warm stone top left, sage mist bottom right) behind the glass, so the
 * translucent surfaces have some tone to show through. Two radial gradients drawn behind the content: no bitmaps,
 * no blur, cheap on low-end phones.
 */
@Composable
fun AmbientBackdrop(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val colors = LocalLinqColors.current
    Box(
        modifier = modifier
            .background(colors.canvas)
            .drawBehind {
                val radius = size.maxDimension * BLOOM_RADIUS
                drawCircle(
                    brush = Brush.radialGradient(listOf(colors.bloomStone, Color.Transparent), center = Offset(0f, 0f), radius = radius),
                    radius = radius,
                    center = Offset(0f, 0f),
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(colors.bloomSage, Color.Transparent), center = Offset(size.width, size.height), radius = radius),
                    radius = radius,
                    center = Offset(size.width, size.height),
                )
            },
        content = content,
    )
}

private const val BLOOM_RADIUS = 0.75f

/**
 * A frosted glass surface: translucent [fill], the 1 dp specular border, a soft shadow and [shape]. Content is drawn
 * in ink. Translucency instead of a live backdrop blur keeps it fast and the same on Android and desktop.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = GlassShapes.card,
    fill: Color = LocalLinqColors.current.glassCard,
    elevation: Dp = GlassElevation.card,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = LocalLinqColors.current
    Box(
        modifier = modifier
            .shadow(elevation, shape, clip = false, ambientColor = colors.shadow, spotColor = colors.shadow)
            .clip(shape)
            .background(fill)
            .border(1.dp, specularBorder(colors), shape),
    ) {
        CompositionLocalProvider(LocalContentColor provides colors.ink) { content() }
    }
}

/** A feed or settings card: [GlassSurface] with card corners and padding around a column. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(Spacing.lg),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Spacing.sm),
    content: @Composable ColumnScope.() -> Unit,
) {
    GlassSurface(modifier = modifier) {
        Column(modifier = Modifier.padding(contentPadding), verticalArrangement = verticalArrangement, content = content)
    }
}

/** A recessed "well" inside a card (stone paper, no border): file icons, PIN boxes, nested rows. */
@Composable
fun RecessedWell(modifier: Modifier = Modifier, shape: Shape = GlassShapes.well, content: @Composable BoxScope.() -> Unit) {
    Box(modifier = modifier.clip(shape).background(LocalLinqColors.current.recessed), content = content)
}

/** The 0.5 dp ink hairline between rows of a grouped card. */
@Composable
fun GlassDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(modifier = modifier, thickness = 0.5.dp, color = LocalLinqColors.current.divider)
}

/**
 * A tactile pill: [container] fill, [content] ink, a hairline border, a 48 dp touch target and the press spring.
 * Without [onClick] it is a static label (for example a status chip).
 */
@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    container: Color = LocalLinqColors.current.glassBar,
    content: Color = LocalLinqColors.current.ink,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    contentPadding: PaddingValues = PaddingValues(horizontal = Spacing.md, vertical = Spacing.xs + 2.dp),
    body: @Composable RowScope.() -> Unit,
) {
    val colors = LocalLinqColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    val clickable = if (onClick != null) {
        Modifier
            .minimumInteractiveComponentSize()
            .pressScaled(scale)
            .clip(GlassShapes.pill)
            .clickable(interaction, ripple(), onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
    } else {
        Modifier.clip(GlassShapes.pill)
    }
    Row(
        modifier = modifier
            .then(clickable)
            .background(container)
            .border(1.dp, specularBorder(colors), GlassShapes.pill)
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs + 2.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides content) { body() }
    }
}

/** How prominent a [GlassButton] is: [PROMINENT] is carbon ink with paper text, [TONAL] is frosted glass with ink. */
enum class GlassButtonStyle { PROMINENT, TONAL }

/** A pill button with an optional leading icon, 48 dp high, with the press spring. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    style: GlassButtonStyle = GlassButtonStyle.TONAL,
    iconRotation: Float = 0f,
) {
    val colors = LocalLinqColors.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    val (container, content) = when (style) {
        GlassButtonStyle.PROMINENT -> colors.selection to colors.onSelection
        GlassButtonStyle.TONAL -> colors.glassBar to colors.ink
    }
    val alpha = if (enabled) 1f else DISABLED_ALPHA
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = Spacing.minTouchTarget)
            .pressScaled(scale)
            .graphicsLayer { this.alpha = alpha }
            .clip(GlassShapes.pill)
            .clickable(interaction, ripple(), enabled = enabled, role = Role.Button, onClick = onClick)
            .background(container)
            .border(1.dp, specularBorder(colors), GlassShapes.pill)
            .padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(18.dp).graphicsLayer { rotationZ = iconRotation })
        }
        // One line: a button never wraps letter by letter; rows of buttons use FlowRow to move to the next line.
        Text(text, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1, softWrap = false)
    }
}

private const val DISABLED_ALPHA = 0.4f

/** An icon button in ink with the press spring (48 dp touch target, like Material's). */
@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = LocalLinqColors.current.ink,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    IconButton(onClick = onClick, modifier = modifier.pressScaled(scale), interactionSource = interaction) {
        Icon(icon, contentDescription = contentDescription, tint = tint)
    }
}
/** A continuously turning angle (0 to 360) while [active], for the "checking for updates" refresh icon; 0 otherwise. */
@Composable
fun rememberSpinAngle(active: Boolean): Float {
    if (!active) return 0f
    val transition = rememberInfiniteTransition(label = "spin")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(SPIN_MILLIS, easing = LinearEasing), RepeatMode.Restart),
        label = "spinAngle",
    )
    return angle
}

private const val SPIN_MILLIS = 900
