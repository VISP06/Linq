package com.vishruth.linq.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vishruth.linq.model.FeedFilter
import com.vishruth.linq.ui.Strings
import com.vishruth.linq.ui.theme.Spacing

@Composable
fun FilterRow(selected: FeedFilter, onSelected: (FeedFilter) -> Unit, modifier: Modifier = Modifier) {
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = Spacing.lg, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        items(FeedFilter.entries, key = { it.name }) { filter ->
            FilterChip(
                selected = filter == selected,
                onClick = { onSelected(filter) },
                label = { Text(filter.label()) },
            )
        }
    }
}

private fun FeedFilter.label(): String = when (this) {
    FeedFilter.ALL -> Strings.FILTER_ALL
    FeedFilter.PHONE -> Strings.FILTER_PHONE
    FeedFilter.LAPTOP -> Strings.FILTER_LAPTOP
}
