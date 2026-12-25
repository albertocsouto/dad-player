package com.dadplayer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.dadplayer.R
import com.dadplayer.library.Track
import com.dadplayer.playback.Deck
import com.dadplayer.ui.design.Action
import com.dadplayer.ui.design.ActionsMenu
import com.dadplayer.ui.design.AppRow
import com.dadplayer.ui.design.CoverImage
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.IconAction
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.colorsOf
import com.dadplayer.ui.design.joinFacts

@Composable
fun songCount(count: Int) = pluralStringResource(R.plurals.song_count, count, count)

@Composable
fun albumCount(count: Int) = pluralStringResource(R.plurals.album_count, count, count)

@Composable
fun artistOf(track: Track) = track.artist.ifBlank { stringResource(R.string.unknown_artist) }

@Composable
fun TracksMenu(expanded: Boolean, onDismiss: () -> Unit, tracks: () -> List<Track>, extra: List<Action> = emptyList()) {
    val playing = LocalPlaying.current
    var adding by remember { mutableStateOf<List<Track>?>(null) }
    adding?.let { AddToPlaylistDialog(it) { adding = null } }
    ActionsMenu(
        expanded,
        onDismiss,
        listOf(
            Action(stringResource(R.string.play_in, playing.other.title)) { playing.play(tracks(), deck = playing.other) },
            Action(stringResource(R.string.play_next_in, playing.target.title)) { playing.playNext(tracks()) },
            Action(stringResource(R.string.add_to_queue_of, playing.target.title)) { playing.enqueue(tracks()) },
            Action(stringResource(R.string.add_to_list)) { adding = tracks() },
        ) + extra,
    )
}

/** A song. A long press or the ⋮ button opens its menu. */
@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    number: String? = null,
    details: String? = joinFacts(artistOf(track), track.album),
    extraMenu: List<Action> = emptyList(),
) {
    var menu by remember { mutableStateOf(false) }
    val nowIn = LocalPlaying.current.decks.all.firstOrNull { it.current == track.id }
    AppRow(
        title = track.title,
        onClick = onClick,
        modifier = modifier,
        details = details,
        isCurrent = nowIn != null,
        onLongClick = { menu = true },
        leading = {
            when {
                nowIn != null -> NowPlaying(nowIn, Modifier.size(if (number == null) Measure.smallCover else Measure.bigIcon))
                number != null -> TrackNumber(number)
                else -> CoverImage(track, track.album, Modifier.size(Measure.smallCover), icon = Icons.Rounded.MusicNote)
            }
        },
        trailing = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Details(time(track.durationMs))
                Box {
                    IconAction(Icons.Rounded.MoreVert, stringResource(R.string.more_options_of, track.title)) { menu = true }
                    TracksMenu(menu, { menu = false }, { listOf(track) }, extraMenu)
                }
            }
        },
    )
}

@Composable
private fun NowPlaying(deck: Deck, modifier: Modifier) = Box(modifier, contentAlignment = Alignment.Center) {
    Icon(
        Icons.Rounded.GraphicEq,
        contentDescription = stringResource(R.string.playing_in, deck.title),
        tint = colorsOf(deck).main,
        modifier = Modifier.size(Measure.bigIcon),
    )
}

@Composable
private fun TrackNumber(number: String) =
    Details(number, Modifier.widthIn(min = Measure.bigIcon), color = MaterialTheme.colorScheme.onSurfaceVariant, align = TextAlign.Center)

/** An artist, genre, folder or playlist. A long press opens the menu for all its songs. */
@Composable
fun GroupRow(
    title: String,
    details: String,
    cover: @Composable () -> Unit,
    tracks: () -> List<Track>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    extra: List<Action> = emptyList(),
) {
    var menu by remember { mutableStateOf(false) }
    Box(modifier) {
        AppRow(title, onClick, details = details, onLongClick = { menu = true }, leading = cover)
        TracksMenu(menu, { menu = false }, tracks, extra)
    }
}
