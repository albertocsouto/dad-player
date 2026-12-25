package com.dadplayer.ui.design

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import com.dadplayer.R
import kotlin.math.roundToInt

/** How much of the free height goes above a dialog with a text field. */
private const val TOP_SPACE_RATIO = 0.25f

/**
 * Places the dialog high enough for the keyboard to open without moving it. If the screen is too short for both, it moves up to
 * keep the text field and the buttons visible.
 * The dialog fills the window, so it has to detect taps outside by itself.
 */
@Composable
private fun Modifier.placedAboveKeyboard(onTapOutside: () -> Unit): Modifier {
    val keyboard = WindowInsets.ime
    val edges = WindowInsets.edges
    var place by remember { mutableStateOf(Rect.Zero) }
    return fillMaxSize()
        .pointerInput(onTapOutside) { detectTapGestures { if (it !in place) onTapOutside() } }
        .layout { dialog, constraints ->
            val free = constraints.maxHeight - edges.getTop(this) - edges.getBottom(this)
            val placeable = dialog.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = free.coerceAtLeast(0)))
            val aboveKeyboard = constraints.maxHeight - keyboard.getBottom(this) - placeable.height
            val x = (constraints.maxWidth - placeable.width) / 2
            val wanted = ((constraints.maxHeight - placeable.height) * TOP_SPACE_RATIO).roundToInt()
            val y = minOf(wanted, aboveKeyboard)
            layout(constraints.maxWidth, constraints.maxHeight) {
                place = Rect(Offset(x.toFloat(), y.toFloat()), Size(placeable.width.toFloat(), placeable.height.toFloat()))
                placeable.place(x, y)
            }
        }
        .padding(horizontal = Space.wide)
}

/** [dismiss] is the label of the button that closes it, or null for none. Set [hasTextField] if it opens the keyboard. */
@Composable
fun AppDialog(
    title: String,
    onDismiss: () -> Unit,
    icon: ImageVector? = null,
    confirm: Action? = null,
    canConfirm: Boolean = true,
    dismiss: String? = stringResource(R.string.cancel),
    hasTextField: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = icon?.let { { Icon(it, contentDescription = null) } },
        title = { Text(title) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(Space.small), content = content) },
        confirmButton = { confirm?.let { TextAction(it.label, enabled = canConfirm, onClick = it.onClick) } },
        dismissButton = dismiss?.let { { TextAction(it, onClick = onDismiss) } },
        modifier = if (hasTextField) Modifier.placedAboveKeyboard(onDismiss) else Modifier,
        properties = DialogProperties(usePlatformDefaultWidth = !hasTextField, decorFitsSystemWindows = !hasTextField),
    )
}
