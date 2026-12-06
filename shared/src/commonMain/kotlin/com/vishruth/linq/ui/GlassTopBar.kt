package com.vishruth.linq.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.GlassElevation
import com.vishruth.linq.ui.theme.GlassIconButton
import com.vishruth.linq.ui.theme.GlassShapes
import com.vishruth.linq.ui.theme.GlassSurface
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing

/** A floating frosted bar with a title and, when [onBack] is set, a back button (History, Settings, Pairing). */
@Composable
fun GlassTopBar(title: String, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null) {
    GlassSurface(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.md),
        shape = GlassShapes.bar,
        fill = LocalLinqColors.current.glassBar,
        elevation = GlassElevation.bar,
    ) {
        Row(
            modifier = Modifier.heightIn(min = 56.dp).padding(start = if (onBack == null) Spacing.lg else Spacing.xs, end = Spacing.lg),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            onBack?.let { GlassIconButton(LinqIcons.ArrowBack, Strings.BACK, it) }
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
