package com.dadplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.dadplayer.R
import com.dadplayer.library.Album
import com.dadplayer.library.Artist
import com.dadplayer.library.Track
import com.dadplayer.ui.design.Action
import com.dadplayer.ui.design.CoverImage
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.ItemTitle
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.PageTitle
import com.dadplayer.ui.design.SectionTitle
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.joinFacts
import com.dadplayer.ui.design.sideMargins

/** The top of the pages of an album, artist, genre or folder. */
@Composable
fun PageHeader(title: String, details: String, about: String = "", cover: @Composable (Modifier) -> Unit, actions: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().sideMargins(vertical = Space.small),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.tiny),
    ) {
        cover(Modifier.size(Measure.pageCover))
        PageTitle(title, Modifier.padding(top = Space.medium), align = TextAlign.Center)
        if (about.isNotEmpty()) ItemTitle(about, color = MaterialTheme.colorScheme.primary)
        Details(details, Modifier.padding(bottom = Space.small), align = TextAlign.Center)
        actions()
    }
}

@Composable
private fun detailsUrl(tracks: List<Track>, year: Int = 0) =
    joinFacts(year.takeIf { it > 0 }?.toString(), songCount(tracks.size), time(tracks.sumOf { it.durationMs }))

@Composable
fun AlbumPage(album: Album) {
    val playing = LocalPlaying.current
    val nav = LocalNav.current
    val isMixed = album.hasVariousArtists || album.tracks.any { it.artist.isNotBlank() && it.artist != album.artist }
    val goToArtist = Action(stringResource(R.string.go_to_artist)) { nav.go(Screen.ArtistPage(album.artistKey)) }
    val tracksByDisc = remember(album) { album.tracks.withIndex().groupBy { it.value.disc.coerceAtLeast(1) } }
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "header") {
            PageHeader(
                title = album.title,
                details = detailsUrl(album.tracks, album.year),
                about = album.artist,
                cover = { CoverImage(album.cover, album.title, it, MaterialTheme.shapes.extraLarge) },
            ) { PlayButtons(album.tracks) }
        }
        tracksByDisc.forEach { (disc, tracks) ->
            if (tracksByDisc.size > 1) item(key = "disc $disc") { SectionTitle(stringResource(R.string.disc, disc)) }
            items(tracks, key = { it.value.id }) { (position, track) ->
                TrackRow(
                    track,
                    onClick = { playing.play(album.tracks, position) },
                    number = if (track.track > 0) "${track.track}" else "·",
                    details = if (isMixed) artistOf(track) else null,
                    extraMenu = listOf(goToArtist),
                )
            }
        }
    }
}

@Composable
fun ArtistPage(artist: Artist, view: AlbumView) = Albums(artist.albums, view.list) {
    PageHeader(
        title = artist.name,
        details = joinFacts(albumCount(artist.albums.size), detailsUrl(artist.tracks)),
        cover = { CoverImage(artist.cover, artist.name, it, CircleShape, Icons.Rounded.Person) },
    ) { PlayButtons(artist.tracks) }
}

/** The page of a genre or a folder. */
@Composable
fun TracksPage(title: String, about: String, tracks: List<Track>) {
    val playing = LocalPlaying.current
    val nav = LocalNav.current
    val index = LocalIndex.current
    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "header") {
            PageHeader(
                title = title,
                details = detailsUrl(tracks),
                about = about,
                cover = { CoverImage(tracks.firstOrNull(), title, it, MaterialTheme.shapes.extraLarge, Icons.Rounded.LibraryMusic) },
            ) { PlayButtons(tracks) }
        }
        itemsIndexed(tracks, key = { _, track -> track.id }) { position, track ->
            val goToAlbum = Action(stringResource(R.string.go_to_album)) {
                index.albumOf(track)?.let { nav.go(Screen.AlbumPage(it.key)) }
            }
            TrackRow(track, onClick = { playing.play(tracks, position) }, extraMenu = listOf(goToAlbum))
        }
    }
}
