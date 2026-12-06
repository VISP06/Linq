package com.vishruth.linq.ui.today.cards

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.vishruth.linq.ui.theme.GlassButton
import com.vishruth.linq.ui.theme.GlassButtonStyle

/** A frosted pill button with a leading icon (card actions such as Copy, Open, Save). */
@Composable
fun IconTextButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    prominent: Boolean = false,
) {
    GlassButton(
        text = label,
        onClick = onClick,
        modifier = modifier,
        icon = icon,
        enabled = enabled,
        style = if (prominent) GlassButtonStyle.PROMINENT else GlassButtonStyle.TONAL,
    )
}
