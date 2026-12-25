package com.dadplayer.ui.design

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import com.dadplayer.library.Track
import com.dadplayer.library.coverBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ENOUGH_PX = 128

/** A color taken from the cover of [track], or null if it has none. Keeps the previous one while it loads. */
@Composable
fun rememberCoverColor(track: Track?): Color? {
    val context = LocalContext.current
    val dark = LocalDark.current
    val color by produceState<Color?>(null, track, dark) {
        value = track?.let { withContext(Dispatchers.IO) { colorOfCover(context, it, dark) } }
    }
    return color
}

private fun colorOfCover(context: Context, track: Track, dark: Boolean): Color? {
    val palette = coverBitmap(context, track, ENOUGH_PX)?.let { Palette.from(it).generate() } ?: return null
    val swatch = if (dark) palette.darkVibrantSwatch ?: palette.darkMutedSwatch else palette.lightVibrantSwatch ?: palette.lightMutedSwatch
    return (swatch ?: palette.dominantSwatch)?.rgb?.let(::Color)
}
