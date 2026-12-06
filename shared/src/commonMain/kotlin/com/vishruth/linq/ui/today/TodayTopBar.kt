package com.vishruth.linq.ui.today

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vishruth.linq.app.AppRole
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.GlassElevation
import com.vishruth.linq.ui.theme.GlassIconButton
import com.vishruth.linq.ui.theme.GlassPill
import com.vishruth.linq.ui.theme.GlassShapes
import com.vishruth.linq.ui.theme.GlassSurface
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing

private val BAR_HEIGHT = 56.dp

/** The floating frosted top bar of Today: title, connection pill, History, Settings and (debug builds) the debug menu. */
@Composable
fun TodayTopBar(
    connection: ConnectionState,
    role: AppRole,
    debugToolsEnabled: Boolean,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
    onAddSamples: () -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
    onShiftClock: (() -> Unit)? = null,
) {
    val colors = LocalLinqColors.current
    GlassSurface(
        modifier = modifier.fillMaxWidth().padding(horizontal = Spacing.md),
        shape = GlassShapes.bar,
        fill = colors.glassBar,
        elevation = GlassElevation.bar,
    ) {
        Row(
            modifier = Modifier.heightIn(min = BAR_HEIGHT).padding(start = Spacing.lg, end = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = Strings.APP_NAME,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            ConnectionChip(connection, role)
            Spacer(Modifier.width(Spacing.xs))
            GlassIconButton(LinqIcons.History, Strings.HISTORY, onOpenHistory)
            GlassIconButton(LinqIcons.Settings, Strings.SETTINGS, onOpenSettings)
            if (debugToolsEnabled) {
                DebugMenu(onAddSamples = onAddSamples, onClearAll = onClearAll, onShiftClock = onShiftClock)
            }
        }
    }
}

/**
 * "Update v1.2.0" in an E-Ink highlighter pill under the top bar, shown only after a check found a newer release.
 * A tap opens the release; the small cross hides it for this version.
 */
@Composable
fun UpdatePill(version: String, onOpen: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalLinqColors.current
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        GlassPill(
            modifier = Modifier.semantics { contentDescription = Strings.updatePillDescription(version) },
            container = colors.highlight,
            content = colors.onHighlight,
            onClick = onOpen,
            onClickLabel = Strings.GET_LATEST_RELEASE,
        ) {
            Text(Strings.updatePill(version), style = MaterialTheme.typography.labelLarge, color = colors.onHighlight)
        }
        GlassIconButton(LinqIcons.Close, Strings.DISMISS_UPDATE, onDismiss, tint = colors.inkSecondary)
    }
}

@Composable
private fun DebugMenu(onAddSamples: () -> Unit, onClearAll: () -> Unit, onShiftClock: (() -> Unit)?) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        GlassIconButton(LinqIcons.MoreVert, Strings.MORE_OPTIONS, { expanded = true })
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = LocalLinqColors.current.glassModal,
            shape = GlassShapes.well,
        ) {
            DropdownMenuItem(
                text = { Text(Strings.ADD_SAMPLE_ITEMS) },
                onClick = {
                    expanded = false
                    onAddSamples()
                },
            )
            DropdownMenuItem(
                text = { Text(Strings.CLEAR_ALL) },
                onClick = {
                    expanded = false
                    onClearAll()
                },
            )
            onShiftClock?.let { shift ->
                DropdownMenuItem(
                    text = { Text(Strings.SHIFT_CLOCK) },
                    onClick = {
                        expanded = false
                        shift()
                    },
                )
            }
        }
    }
}
