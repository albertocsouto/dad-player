package com.dadplayer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.library.Playlist
import com.dadplayer.library.Track
import com.dadplayer.ui.design.Action
import com.dadplayer.ui.design.CoverImage
import com.dadplayer.ui.design.EmptyState
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.SecondaryAction
import com.dadplayer.ui.design.SoftAction
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.sideMargins
import kotlinx.coroutines.launch

@Composable
fun PlaylistsTab() {
    val app = LocalContext.current.app
    val nav = LocalNav.current
    val lists by app.playlists.all.collectAsStateWithLifecycle()
    val import = rememberM3uImport()
    var naming by rememberSaveable { mutableStateOf(false) }
    if (naming) {
        NameDialog(stringResource(R.string.new_list), "", stringResource(R.string.create), onDismiss = { naming = false }) { name ->
            app.playlists.create(name) { nav.go(Screen.PlaylistPage(it)) }
        }
    }
    if (lists.isEmpty()) {
        return EmptyState(
            Icons.AutoMirrored.Rounded.QueueMusic,
            stringResource(R.string.lists_title),
            stringResource(R.string.lists_text),
            Action(stringResource(R.string.new_list)) { naming = true },
            Action(stringResource(R.string.import_m3u), import),
        )
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row(Modifier.fillMaxWidth().sideMargins(vertical = Space.medium), horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                SoftAction(stringResource(R.string.new_list), modifier = Modifier.weight(1f), icon = Icons.Rounded.Add) { naming = true }
                SecondaryAction(stringResource(R.string.import_m3u_short), icon = Icons.Rounded.FileDownload, onClick = import)
            }
        }
        items(lists, key = { it.id }) { PlaylistRow(it, Modifier.animateItem()) }
    }
}

@Composable
private fun PlaylistRow(list: Playlist, modifier: Modifier) {
    val nav = LocalNav.current
    val index = LocalIndex.current
    val tracks = list.trackIds.mapNotNull(index::track)
    GroupRow(
        title = list.name,
        details = playlistFacts(tracks),
        cover = {
            CoverImage(tracks.firstOrNull(), list.name, Modifier.size(Measure.cover), icon = Icons.AutoMirrored.Rounded.QueueMusic)
        },
        tracks = { tracks },
        onClick = { nav.go(Screen.PlaylistPage(list.id)) },
        modifier = modifier,
    )
}

@Composable
fun playlistFacts(tracks: List<Track>) =
    if (tracks.isEmpty()) songCount(0) else "${songCount(tracks.size)} · ${time(tracks.sumOf { it.durationMs })}"

@Composable
private fun rememberM3uImport(): () -> Unit {
    val app = LocalContext.current.app
    val index = LocalIndex.current
    val playing = LocalPlaying.current
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        if (file == null) return@rememberLauncherForActivityResult
        app.scope.launch {
            val imported = app.playlistFiles.read(file, index.allSongs) ?: return@launch playing.say(R.string.file_unreadable)
            val name = imported.name.ifBlank { app.getString(R.string.imported_list) }
            val (ids, missing) = imported.songs
            app.playlists.create(name, ids) {
                val created = app.resources.getQuantityString(R.plurals.list_imported, ids.size, ids.size, name)
                val notFound = app.resources.getQuantityString(R.plurals.songs_missing, missing, missing)
                playing.say(if (missing == 0) created else "$created. $notFound")
            }
        }
    }
    return { pick.launch(arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/x-mpegurl", "*/*")) }
}
