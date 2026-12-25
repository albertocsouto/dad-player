package com.dadplayer.ui.design

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight

@Composable
fun AppMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) = DropdownMenu(
    expanded = expanded,
    onDismissRequest = onDismiss,
    shape = MaterialTheme.shapes.medium,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    content = content,
)

@Composable
fun MenuOption(
    label: String,
    enabled: Boolean = true,
    isChosen: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) = DropdownMenuItem(
    text = { Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = if (isChosen) FontWeight.Bold else null) },
    enabled = enabled,
    leadingIcon = leading,
    trailingIcon = trailing,
    onClick = onClick,
)

@Composable
fun ActionsMenu(expanded: Boolean, onDismiss: () -> Unit, actions: List<Action>) = AppMenu(expanded, onDismiss) {
    actions.forEach { action ->
        MenuOption(action.label) {
            onDismiss()
            action.onClick()
        }
    }
}
