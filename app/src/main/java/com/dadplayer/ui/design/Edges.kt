package com.dadplayer.ui.design

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp

/**
 * The system bars and the display cutout, without the keyboard. Unlike `safeDrawing`, it doesn't push the content when the
 * keyboard opens.
 */
val WindowInsets.Companion.edges: WindowInsets
    @Composable get() = systemBars.union(displayCutout)

internal val FADE_WIDTH = Space.wide

/** Fades the sides of scrollable content that continues beyond them. */
fun Modifier.fadingSides(scroll: ScrollableState) = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val width = FADE_WIDTH.toPx()
        val side = Size(width, size.height)
        if (scroll.canScrollBackward) {
            val hidesLeft = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), startX = 0f, endX = width)
            drawRect(hidesLeft, size = side, blendMode = BlendMode.DstIn)
        }
        if (scroll.canScrollForward) {
            val start = size.width - width
            val hidesRight = Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), startX = start, endX = size.width)
            drawRect(hidesRight, topLeft = Offset(start, 0f), size = side, blendMode = BlendMode.DstIn)
        }
    }

/** Extends an item to the edges of the screen inside a list with a horizontal [margin]. */
fun Modifier.acrossMargins(margin: Dp) = layout { measurable, constraints ->
    val extra = margin.roundToPx() * 2
    val width = constraints.maxWidth + extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}
