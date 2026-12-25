package com.dadplayer.ui.design

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

/** An option with an icon and a description. */
class Entry(val icon: ImageVector, val title: String, val about: String, val onClick: () -> Unit)

@Composable
fun EntryGroup(entries: List<Entry>, modifier: Modifier = Modifier) {
    Column(modifier.sideMargins(), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        entries.forEachIndexed { position, entry ->
            SegmentedListItem(
                onClick = entry.onClick,
                shapes = ListItemDefaults.segmentedShapes(position, entries.size),
                colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                leadingContent = { Icon(entry.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                supportingContent = { Details(entry.about) },
                verticalAlignment = Alignment.CenterVertically,
            ) { ItemTitle(entry.title) }
        }
    }
}
