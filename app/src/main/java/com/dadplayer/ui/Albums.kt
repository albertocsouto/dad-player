package com.dadplayer.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import com.dadplayer.R
import com.dadplayer.library.Album
import com.dadplayer.ui.design.CoverImage
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.IconAction
import com.dadplayer.ui.design.ItemTitle
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.PlayOnCover
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.acrossMargins
import com.dadplayer.ui.design.colorsOf
import com.dadplayer.ui.design.described
import com.dadplayer.ui.design.marginsToButton

/** A list or grid of albums, below an optional [header]. */
@Composable
fun Albums(albums: List<Album>, asList: Boolean, header: (@Composable () -> Unit)? = null) {
    if (asList) {
        LazyColumn(Modifier.fillMaxSize()) {
            header?.let { item(key = "header") { it() } }
            items(albums, key = { it.key }) { AlbumRow(it, Modifier.animateItem()) }
        }
    } else {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(Measure.smallestAlbum),
            contentPadding = PaddingValues(horizontal = Space.large, vertical = Space.medium),
            horizontalArrangement = Arrangement.spacedBy(Space.medium),
            verticalArrangement = Arrangement.spacedBy(Space.large),
            modifier = Modifier.fillMaxSize(),
        ) {
            header?.let {
                item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.acrossMargins(Space.large)) { it() }
                }
            }
            items(albums, key = { it.key }) { AlbumCard(it, Modifier.animateItem()) }
        }
    }
}

@Composable
private fun Modifier.opensAlbum(album: Album, onMenu: () -> Unit): Modifier {
    val nav = LocalNav.current
    return combinedClickable(
        onClick = { nav.go(Screen.AlbumPage(album.key)) },
        onLongClick = onMenu,
        onLongClickLabel = stringResource(R.string.more_options),
    ).described(stringResource(R.string.album_by, album.title, album.artist))
}

@Composable
private fun PlayAlbum(album: Album, modifier: Modifier) {
    val playing = LocalPlaying.current
    PlayOnCover(stringResource(R.string.play_album_in, album.title, playing.target.title), colorsOf(playing.target), modifier) {
        playing.play(album.tracks)
    }
}

@Composable
private fun AlbumRow(album: Album, modifier: Modifier) {
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().opensAlbum(album, onMenu = { menu = true })
            .marginsToButton(vertical = Space.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Measure.bigCover)) {
            CoverImage(album.cover, album.title, Modifier.fillMaxSize(), MaterialTheme.shapes.medium)
            PlayAlbum(album, Modifier.align(Alignment.BottomEnd).padding(Space.tiny).size(Measure.smallPlay))
        }
        Column(Modifier.weight(1f).padding(horizontal = Space.medium)) {
            ItemTitle(album.title)
            ArtistAndYear(album)
            Details(songCount(album.tracks.size))
        }
        Box {
            IconAction(Icons.Rounded.MoreVert, stringResource(R.string.more_options_of, album.title)) { menu = true }
            TracksMenu(menu, { menu = false }, { album.tracks })
        }
    }
}

@Composable
private fun AlbumCard(album: Album, modifier: Modifier) {
    var menu by remember { mutableStateOf(false) }
    Column(modifier.clip(MaterialTheme.shapes.medium).opensAlbum(album, onMenu = { menu = true })) {
        Box {
            CoverImage(album.cover, album.title, Modifier.fillMaxWidth().aspectRatio(1f), MaterialTheme.shapes.medium)
            PlayAlbum(album, Modifier.align(Alignment.BottomEnd).padding(Space.small).size(Measure.smallPlay))
            TracksMenu(menu, { menu = false }, { album.tracks })
        }
        Column(Modifier.padding(start = Space.tiny, end = Space.tiny, top = Space.small, bottom = Space.tiny)) {
            ItemTitle(album.title)
            ArtistAndYear(album)
        }
    }
}

/** Truncates a long artist, but never the year. */
@Composable
private fun ArtistAndYear(album: Album) = Row {
    Details(album.artist, Modifier.weight(1f, fill = false), lines = 1)
    if (album.year > 0) Details(" · ${album.year}", lines = 1)
}
