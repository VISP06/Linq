package com.vishruth.linq.ui.today

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.vishruth.linq.model.FeedFilter
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.GlassPill
import com.vishruth.linq.ui.theme.LocalLinqColors
import com.vishruth.linq.ui.theme.Spacing

/** All | Phone | Laptop as frosted pills; the selected one is carbon ink with paper text. */
@Composable
fun FilterRow(selected: FeedFilter, onSelected: (FeedFilter) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalLinqColors.current
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        items(FeedFilter.entries, key = { it.name }) { filter ->
            val isSelected = filter == selected
            val container by animateColorAsState(if (isSelected) colors.selection else colors.glassBar, label = "filterFill")
            val content by animateColorAsState(if (isSelected) colors.onSelection else colors.ink, label = "filterInk")
            GlassPill(
                modifier = Modifier.semantics {
                    this.selected = isSelected
                    role = Role.Tab
                },
                container = container,
                content = content,
                onClick = { onSelected(filter) },
            ) {
                Text(filter.label(), style = MaterialTheme.typography.labelLarge, color = content)
            }
        }
    }
}

private fun FeedFilter.label(): String = when (this) {
    FeedFilter.ALL -> Strings.FILTER_ALL
    FeedFilter.PHONE -> Strings.FILTER_PHONE
    FeedFilter.LAPTOP -> Strings.FILTER_LAPTOP
}
