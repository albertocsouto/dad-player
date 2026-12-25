package com.dadplayer.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.library.Playlist
import com.dadplayer.library.PlaylistEdits
import com.dadplayer.library.Track
import com.dadplayer.ui.design.Action
import com.dadplayer.ui.design.AppDialog
import com.dadplayer.ui.design.AppRow
import com.dadplayer.ui.design.LocalMargin
import com.dadplayer.ui.design.RowIcon
import com.dadplayer.ui.design.Space

/** Adds [tracks] to a playlist, or creates a new one with them. */
@Composable
fun AddToPlaylistDialog(tracks: List<Track>, onDismiss: () -> Unit) {
    val app = LocalContext.current.app
    val playing = LocalPlaying.current
    val lists by app.playlists.all.collectAsStateWithLifecycle()
    val ids = tracks.map { it.id }
    var naming by remember { mutableStateOf(false) }
    if (naming) {
        return NameDialog(stringResource(R.string.new_list), "", stringResource(R.string.create), onDismiss = onDismiss) { name ->
            app.playlists.create(name, ids) { playing.sayCount(R.plurals.list_created, ids.size, name) }
        }
    }
    fun addTo(list: Playlist) {
        val updated = PlaylistEdits.add(list.trackIds, ids)
        app.playlists.set(list.id, updated)
        when (val added = updated.size - list.trackIds.size) {
            0 -> playing.say(R.string.already_in_list, list.name)
            1 -> playing.say(R.string.added_to_list, list.name)
            else -> playing.sayCount(R.plurals.songs_added_to_list, added, list.name)
        }
        onDismiss()
    }
    val title = tracks.singleOrNull()?.let { stringResource(R.string.add_one_to, it.title) }
        ?: pluralStringResource(R.plurals.add_songs_to, tracks.size, tracks.size)
    AppDialog(title, onDismiss, icon = Icons.AutoMirrored.Rounded.PlaylistAdd) {
        CompositionLocalProvider(LocalMargin provides Space.small) {
            LazyColumn {
                item {
                    AppRow(stringResource(R.string.new_list_more), onClick = { naming = true }, leading = { RowIcon(Icons.Rounded.Add) })
                }
                items(lists, key = { it.id }) { list ->
                    AppRow(
                        title = list.name,
                        onClick = { addTo(list) },
                        details = songCount(list.trackIds.size),
                        leading = { RowIcon(Icons.AutoMirrored.Rounded.QueueMusic) },
                    )
                }
            }
        }
    }
}

@Composable
fun NameDialog(title: String, initial: String, confirm: String, onDismiss: () -> Unit, onDone: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val done = Action(confirm) {
        onDone(name.trim())
        onDismiss()
    }
    AppDialog(title, onDismiss, confirm = done, canConfirm = name.isNotBlank(), hasTextField = true) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            singleLine = true,
            label = { Text(stringResource(R.string.name)) },
            modifier = Modifier.focusRequester(focus),
        )
    }
}
