package com.dadplayer.ui.design

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import com.dadplayer.library.Cover
import com.dadplayer.library.Track
import kotlinx.coroutines.withTimeoutOrNull

private const val ICON_PART = 0.42f

/** Remembers which tracks have no cover, so their placeholder appears immediately instead of after a failed load. */
private val withoutCover = mutableSetOf<Cover>()

/** Enough for small covers, and as a placeholder for large ones. */
private const val PRELOAD_PX = 512
private const val MAX_WAIT_MS = 700L

/** Returns the previous track until the cover of the new one has loaded, so there is never an empty cover between them. */
@Composable
fun rememberTrackWithCover(track: Track?): Track? {
    val context = LocalContext.current
    val ready by produceState(track, track) {
        if (track != null && value != track) withTimeoutOrNull(MAX_WAIT_MS) { load(context, Cover(track)) }
        value = track
    }
    return ready
}

private suspend fun load(context: Context, cover: Cover) {
    if (cover in withoutCover) return
    val result = SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(cover).size(PRELOAD_PX).build())
    if (result is ErrorResult) withoutCover += cover
}

/** The cover of [track] or, if it has none, a placeholder with a color derived from [seed]. */
@Composable
fun CoverImage(
    track: Track?,
    seed: String,
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    icon: ImageVector = Icons.Rounded.Album,
) {
    val cover = track?.let(::Cover)
    var hasNone by remember(cover) { mutableStateOf(cover == null || cover in withoutCover) }
    val quiet = MaterialTheme.colorScheme.surfaceContainerHighest
    Box(modifier.clip(shape).background(quiet), contentAlignment = Alignment.Center) {
        AnimatedVisibility(hasNone, enter = Motion.appearing, exit = ExitTransition.None) { PlaceholderCover(seed, icon) }
        if (!hasNone) {
            AsyncImage(
                model = cover?.let { rememberRequest(it) },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = {
                    cover?.let(withoutCover::add)
                    hasNone = true
                },
                modifier = Modifier.matchParentSize(),
            )
        }
    }
}

/** Uses the same cover in another size, if it's in memory, until this one loads. */
@Composable
private fun rememberRequest(cover: Cover): ImageRequest {
    val context = LocalContext.current
    return remember(cover) { ImageRequest.Builder(context).data(cover).placeholderMemoryCacheKey(cover.key).build() }
}

@Composable
private fun PlaceholderCover(seed: String, icon: ImageVector) {
    Box(Modifier.fillMaxSize().background(colorOf(seed)), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.fillMaxSize(ICON_PART))
    }
}

private fun colorOf(seed: String): Brush {
    val hue = (seed.hashCode().toLong() and 0xFFFF) % 360f
    return Brush.linearGradient(listOf(Color.hsl(hue, 0.42f, 0.52f), Color.hsl((hue + 35f) % 360f, 0.5f, 0.32f)))
}

@Composable
fun IconCover(icon: ImageVector, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.clip(MaterialTheme.shapes.small).background(colors.secondaryContainer), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = colors.onSecondaryContainer)
    }
}

@Composable
fun PlayOnCover(description: String, colors: DeckColors, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        shapes = IconButtonDefaults.shapes(),
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = colors.main, contentColor = colors.onMain),
        modifier = modifier,
    ) { Icon(Icons.Rounded.PlayArrow, contentDescription = description) }
}
