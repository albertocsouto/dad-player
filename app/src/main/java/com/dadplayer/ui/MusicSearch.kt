package com.dadplayer.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.dadplayer.R
import com.dadplayer.library.Index
import com.dadplayer.library.Results
import com.dadplayer.ui.design.AppRow
import com.dadplayer.ui.design.CoverImage
import com.dadplayer.ui.design.EmptyState
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.SectionTitle
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.sideMargins

private const val ARTISTS_SHOWN = 10
private const val ALBUMS_SHOWN = 20
private const val SONGS_SHOWN = 200

@Composable
fun SearchResults(index: Index, query: String) {
    val found = remember(index, query) { index.search(query) }
    Column(Modifier.fillMaxSize().imePadding()) {
        TargetSwitch(Modifier.sideMargins(vertical = Space.small))
        when {
            query.isBlank() -> EmptyState(
                Icons.Rounded.LibraryMusic,
                stringResource(R.string.search_music_title),
                stringResource(R.string.search_music_text),
                isTopAligned = true,
            )

            found.isEmpty -> EmptyState(
                Icons.Rounded.SearchOff,
                stringResource(R.string.no_results_title),
                stringResource(R.string.no_results_text, query),
                isTopAligned = true,
            )

            else -> Found(found)
        }
    }
}

@Composable
private fun Found(found: Results) {
    val nav = LocalNav.current
    val playing = LocalPlaying.current
    LazyColumn(Modifier.fillMaxSize()) {
        section(R.string.artists, found.artists.take(ARTISTS_SHOWN), key = { "artist ${it.key}" }) { _, artist ->
            AppRow(
                title = artist.name,
                onClick = { nav.go(Screen.ArtistPage(artist.key)) },
                details = albumCount(artist.albums.size),
                leading = { CoverImage(artist.cover, artist.name, Modifier.size(Measure.smallCover), CircleShape, Icons.Rounded.Person) },
            )
        }
        section(R.string.albums, found.albums.take(ALBUMS_SHOWN), key = { "album ${it.key}" }) { _, album ->
            AppRow(
                title = album.title,
                onClick = { nav.go(Screen.AlbumPage(album.key)) },
                details = album.artist,
                leading = { CoverImage(album.cover, album.title, Modifier.size(Measure.smallCover)) },
            )
        }
        section(R.string.songs, found.songs.take(SONGS_SHOWN), key = { "song ${it.id}" }) { position, track ->
            TrackRow(track, onClick = { playing.play(found.songs, position) })
        }
    }
}

private fun <T> LazyListScope.section(@StringRes title: Int, found: List<T>, key: (T) -> Any, row: @Composable (Int, T) -> Unit) {
    if (found.isEmpty()) return
    item(key = "title $title") { SectionTitle(stringResource(title)) }
    itemsIndexed(found, key = { _, one -> key(one) }) { position, one -> row(position, one) }
}
