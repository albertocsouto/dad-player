package com.dadplayer.ui.design

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import com.dadplayer.R

/** The row of every list, so they all align. [trailing] should end in an icon button, which already includes the margin. */
@Composable
fun AppRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    details: String? = null,
    isCurrent: Boolean = false,
    background: Color = Color.Transparent,
    onLongClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    ListItem(
        onClick = onClick,
        onLongClick = onLongClick,
        onLongClickLabel = onLongClick?.let { stringResource(R.string.more_options) },
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        colors = ListItemDefaults.colors(containerColor = background),
        contentPadding = PaddingValues(
            start = LocalMargin.current,
            end = if (trailing == null) LocalMargin.current else LocalMargin.current - Space.small,
            top = Space.small,
            bottom = Space.small,
        ),
        leadingContent = leading,
        trailingContent = trailing,
        supportingContent = details?.let { { Details(it, lines = 1) } },
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (isCurrent) FontWeight.Bold else null,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun RowIcon(icon: ImageVector, tint: Color = MaterialTheme.colorScheme.primary) = Icon(icon, contentDescription = null, tint = tint)
