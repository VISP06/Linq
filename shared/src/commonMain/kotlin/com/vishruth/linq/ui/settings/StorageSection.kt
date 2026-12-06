package com.vishruth.linq.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.vishruth.linq.ui.format.formatFileSize
import com.vishruth.linq.ui.icons.LinqIcons
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.GlassButton
import com.vishruth.linq.ui.theme.LinqTheme
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing
import com.vishruth.linq.ui.theme.TabularNumbers

/** Both platforms: storage used by the database and files, and "Clear all items" (asks first). */
@Composable
fun StorageSection(state: StorageSettingsState, onEvent: (SettingsEvent) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        Text(Strings.STORAGE, style = MaterialTheme.typography.titleMedium)
        state.usedBytes?.let { Text(Strings.storageUsed(formatFileSize(it)), style = MaterialTheme.typography.bodyLarge.merge(TabularNumbers)) }
        Text(Strings.STORAGE_HELP, style = MaterialTheme.typography.bodySmall, color = LocalLinqColors.current.textSecondary)
        GlassButton(text = Strings.CLEAR_ALL_DATA, onClick = { onEvent(SettingsEvent.RequestClearAll) }, icon = LinqIcons.Delete, enabled = !state.clearing)
    }
}

@Preview
@Composable
private fun StorageSectionPreview() {
    LinqTheme {
        StorageSection(StorageSettingsState(usedBytes = 12_345_678), onEvent = {})
    }
}
