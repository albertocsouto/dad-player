package com.dadplayer.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.library.Artist
import com.dadplayer.library.Folder
import com.dadplayer.library.Genre
import com.dadplayer.library.Ordering
import com.dadplayer.library.Sort
import com.dadplayer.library.Track
import com.dadplayer.ui.design.Action
import com.dadplayer.ui.design.CoverImage
import com.dadplayer.ui.design.FadeThrough
import com.dadplayer.ui.design.IconCover
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.joinFacts
import com.dadplayer.ui.design.sideMargins

@Composable
fun ArtistList(artists: List<Artist>) {
    val nav = LocalNav.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = Space.small)) {
        items(artists, key = { it.key }) { artist ->
            GroupRow(
                title = artist.name,
                details = joinFacts(albumCount(artist.albums.size), songCount(artist.tracks.size)),
                cover = { CoverImage(artist.cover, artist.name, Modifier.size(Measure.cover), CircleShape, Icons.Rounded.Person) },
                tracks = { artist.tracks },
                onClick = { nav.go(Screen.ArtistPage(artist.key)) },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
fun GenreList(genres: List<Genre>) {
    val nav = LocalNav.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = Space.small)) {
        items(genres, key = { it.key }) { genre ->
            GroupRow(
                title = genre.name,
                details = songCount(genre.tracks.size),
                cover = { CoverImage(genre.tracks.first(), genre.name, Modifier.size(Measure.cover), icon = Icons.Rounded.LibraryMusic) },
                tracks = { genre.tracks },
                onClick = { nav.go(Screen.GenrePage(genre.key)) },
                modifier = Modifier.animateItem(),
            )
        }
    }
}

@Composable
fun FolderList(folders: List<Folder>) {
    val nav = LocalNav.current
    val library = LocalContext.current.app.library
    val playing = LocalPlaying.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = Space.small)) {
        items(folders, key = { it.path }) { folder ->
            val isForKids = Action(stringResource(R.string.is_kids_music)) {
                library.markKids(folder.path, true)
                playing.say(R.string.moved_to_kids, folder.name)
            }
            GroupRow(
                title = folder.name,
                details = joinFacts(folder.parent, songCount(folder.tracks.size)),
                cover = { IconCover(Icons.Rounded.Folder, Modifier.size(Measure.cover)) },
                tracks = { folder.tracks },
                onClick = { nav.go(Screen.FolderPage(folder.path)) },
                modifier = Modifier.animateItem(),
                extra = listOf(isForKids),
            )
        }
    }
}

@Composable
fun SongList(songs: List<Track>, order: Order) = FadeThrough(order) { SongsInOrder(songs, it) }

@Composable
private fun SongsInOrder(all: List<Track>, order: Order) {
    val playing = LocalPlaying.current
    val songs = remember(all, order) { Ordering.sortSongs(all, order.sort, order.reversed) }
    val showYear = order.sort == Sort.YEAR
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "play") { PlayButtons(songs, Modifier.sideMargins(vertical = Space.medium)) }
        itemsIndexed(songs, key = { _, track -> track.id }) { position, track ->
            val year = track.year.takeIf { showYear && it > 0 }?.toString()
            TrackRow(
                track,
                onClick = { playing.play(songs, position) },
                modifier = Modifier.animateItem(),
                details = joinFacts(artistOf(track), track.album, year),
            )
        }
    }
}
