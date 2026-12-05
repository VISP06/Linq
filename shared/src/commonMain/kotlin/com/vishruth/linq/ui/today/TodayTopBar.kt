package com.vishruth.linq.ui.today

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.vishruth.linq.app.AppRole
import com.vishruth.linq.model.ConnectionState
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.theme.Spacing

@OptIn(ExperimentalMaterial3Api::class)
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
    TopAppBar(
        modifier = modifier,
        title = { Text(Strings.APP_NAME) },
        actions = {
            ConnectionChip(connection, role)
            Spacer(Modifier.width(Spacing.xs))
            IconButton(onClick = onOpenHistory) {
                Icon(LinqIcons.History, contentDescription = Strings.HISTORY)
            }
            IconButton(onClick = onOpenSettings) {
                Icon(LinqIcons.Settings, contentDescription = Strings.SETTINGS)
            }
            if (debugToolsEnabled) {
                DebugMenu(onAddSamples = onAddSamples, onClearAll = onClearAll, onShiftClock = onShiftClock)
            }
        },
    )
}

@Composable
private fun DebugMenu(onAddSamples: () -> Unit, onClearAll: () -> Unit, onShiftClock: (() -> Unit)?) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(LinqIcons.MoreVert, contentDescription = Strings.MORE_OPTIONS)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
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
