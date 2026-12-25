package com.dadplayer.ui.design

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp

@Composable
fun IconAction(
    icon: ImageVector,
    description: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    isSmall: Boolean = false,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier, enabled = enabled) {
        val size = if (isSmall) Measure.smallIcon else Measure.icon
        Icon(icon, contentDescription = description, tint = tint ?: LocalContentColor.current, modifier = Modifier.size(size))
    }
}

@Composable
fun SoftIconAction(icon: ImageVector, description: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilledTonalIconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier) {
        Icon(icon, contentDescription = description)
    }
}

@Composable
fun MainAction(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    Button(onClick = onClick, shapes = ButtonDefaults.shapes(), modifier = modifier, enabled = enabled) { LabelWithIcon(label, icon) }
}

@Composable
fun SoftAction(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, shapes = ButtonDefaults.shapes(), modifier = modifier, enabled = enabled) {
        LabelWithIcon(label, icon)
    }
}

@Composable
fun SecondaryAction(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    isTight: Boolean = false,
    onClick: () -> Unit,
) {
    OutlinedButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier,
        enabled = enabled,
        contentPadding = if (isTight) PaddingValues(Space.tiny) else ButtonDefaults.ContentPadding,
    ) { LabelWithIcon(label, icon) }
}

@Composable
fun TextAction(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    color: Color = MaterialTheme.colorScheme.primary,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        modifier = modifier,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = color),
    ) { LabelWithIcon(label, icon) }
}

@Composable
private fun LabelWithIcon(label: String, icon: ImageVector?) {
    icon?.let { Icon(it, contentDescription = null, modifier = Modifier.padding(end = Space.small).size(Measure.smallIcon)) }
    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun BigAction(label: String, icon: ImageVector, container: Color, content: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
        modifier = modifier.heightIn(min = Measure.bigAction),
    ) { LabelWithIcon(label, icon) }
}

@Composable
fun BigIconAction(icon: ImageVector, description: String, container: Color, content: Color, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = container, contentColor = content),
        modifier = Modifier.heightIn(min = Measure.bigAction),
    ) { Icon(icon, contentDescription = description) }
}

private const val ROUND = 50
private const val SQUARISH = 30
private const val PRESSED = 20

private const val ICON_PART = 0.55f

/**
 * A button whose shape shows its state: round when off, squarish when on, and squarer while pressed. [content] receives the size
 * for its icon.
 */
@Composable
fun ShapedIconButton(
    isOn: Boolean,
    size: Dp,
    colors: IconButtonColors,
    onClick: () -> Unit,
    enabled: Boolean = true,
    content: @Composable (iconSize: Dp) -> Unit,
) {
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val corner by animateIntAsState(
        when {
            pressed -> PRESSED
            isOn -> SQUARISH
            else -> ROUND
        },
        MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "corner",
    )
    IconButton(
        onClick = onClick,
        enabled = enabled,
        colors = colors,
        shape = RoundedCornerShape(corner.coerceIn(0, ROUND)),
        interactionSource = touches,
        modifier = Modifier.size(size),
    ) { content(size * ICON_PART) }
}

@Composable
fun choiceColors(
    chosen: Color = MaterialTheme.colorScheme.primary,
    onChosen: Color = MaterialTheme.colorScheme.onPrimary,
): SegmentedButtonColors = SegmentedButtonDefaults.colors(activeContainerColor = chosen, activeContentColor = onChosen)

/** A segmented button, for a choice among a few options. */
@Composable
fun <T> ChoiceButtons(
    options: List<T>,
    chosen: T,
    onChoose: (T) -> Unit,
    modifier: Modifier = Modifier,
    colors: @Composable (T) -> SegmentedButtonColors = { choiceColors() },
    description: @Composable (T) -> String? = { null },
    icon: @Composable (T) -> Unit = {},
    label: @Composable (T) -> String,
) {
    SingleChoiceSegmentedButtonRow(modifier) {
        options.forEachIndexed { position, option ->
            val spoken = description(option)
            SegmentedButton(
                selected = option == chosen,
                onClick = { onChoose(option) },
                shape = SegmentedButtonDefaults.itemShape(position, options.size),
                colors = colors(option),
                icon = { icon(option) },
                modifier = if (spoken == null) Modifier else Modifier.described(spoken),
            ) { ShrinkingText(label(option), LocalTextStyle.current) }
        }
    }
}
