package com.dadplayer.ui.design

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** All the distances in the app. */
object Space {
    val none = 0.dp
    val hair = 2.dp
    val tiny = 4.dp
    val small = 8.dp
    val medium = 12.dp
    val large = 16.dp
    val wide = 24.dp
    val huge = 32.dp
}

/** All the sizes in the app. */
object Measure {
    val smallIcon = 18.dp
    val icon = 24.dp
    val bigIcon = 28.dp
    val heroIcon = 48.dp
    val hero = 112.dp
    val touch = 48.dp
    val bigTouch = 60.dp
    val bigAction = 52.dp

    val line = 2.dp
    val progress = 3.dp

    val smallCover = 48.dp
    val cover = 56.dp
    val bigCover = 96.dp
    val pageCover = 220.dp
    val smallestAlbum = 150.dp
    val smallestPodcast = 104.dp
    val card = 280.dp

    val smallPlay = 48.dp
    val play = 64.dp
    val bigPlay = 80.dp
}

/** Small for rows and small covers, medium for cards, extra large for sheets, dialogs and large covers. */
val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** The color of the remaining part of a progress bar. */
fun Color.asTrackColor() = copy(alpha = 0.24f)

/** The color of a surface tinted with this one. */
fun Color.asTint() = copy(alpha = 0.18f)

/** The horizontal margin of the content: 16 dp in pages and 24 dp in sheets. */
val LocalMargin = staticCompositionLocalOf { Space.large }

@Composable
fun Modifier.sideMargins(vertical: Dp = Space.none) = padding(horizontal = LocalMargin.current, vertical = vertical)

/**
 * Margins for a row that ends in an icon button. The button's touch area is larger than its icon, so this aligns the icon with
 * the margin.
 */
@Composable
fun Modifier.marginsToButton(vertical: Dp = Space.none) =
    padding(start = LocalMargin.current, end = LocalMargin.current - Space.medium, top = vertical, bottom = vertical)
