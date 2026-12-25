package com.dadplayer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.zIndex
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.library.Playlist
import com.dadplayer.library.PlaylistEdits
import com.dadplayer.library.Track
import com.dadplayer.ui.design.Action
import com.dadplayer.ui.design.AppDialog
import com.dadplayer.ui.design.CoverImage
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.Paragraph
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.TextAction
import kotlinx.coroutines.launch

@Composable
private fun rememberOrder(playlist: Playlist, list: LazyListState): ReorderState {
    val store = LocalContext.current.app.playlists
    val index = LocalIndex.current
    return remember(playlist.trackIds, index) {
        val onThePhone = playlist.trackIds.filter { index.track(it) != null }
        ReorderState(onThePhone, list::visibleRows) { store.set(playlist.id, it) }
    }
}

private fun LazyListState.visibleRows() =
    layoutInfo.visibleItemsInfo.mapNotNull { row -> (row.key as? Long)?.let { VisibleRow(it, row.offset, row.size) } }

/** A playlist whose songs can be sorted by dragging their handle or from their menu. */
@Composable
fun PlaylistPage(playlist: Playlist) {
    val index = LocalIndex.current
    val list = rememberLazyListState()
    val order = rememberOrder(playlist, list)
    val tracks = order.ids.mapNotNull(index::track)
    LazyColumn(Modifier.fillMaxSize(), state = list) {
        item(key = "header") { PlaylistHeader(playlist, tracks) }
        itemsIndexed(order.ids, key = { _, id -> id }) { position, id ->
            val isMoving = order.dragged == id
            DraggableRow(playlist, order, tracks, position, isMoving, if (isMoving) Modifier else Modifier.animateItem())
        }
    }
}

@Composable
private fun PlaylistHeader(playlist: Playlist, tracks: List<Track>) {
    val store = LocalContext.current.app.playlists
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val export = rememberM3uExport(playlist, tracks)
    if (deleting) DeleteDialog(playlist) { deleting = false }
    if (renaming) {
        NameDialog(
            title = stringResource(R.string.rename_list),
            initial = playlist.name,
            confirm = stringResource(R.string.save),
            onDismiss = { renaming = false },
        ) { store.rename(playlist.id, it) }
    }
    PageHeader(
        title = playlist.name,
        details = playlistFacts(tracks),
        cover = {
            CoverImage(tracks.firstOrNull(), playlist.name, it, MaterialTheme.shapes.extraLarge, Icons.AutoMirrored.Rounded.QueueMusic)
        },
    ) {
        if (tracks.isEmpty()) Paragraph(stringResource(R.string.list_empty), align = TextAlign.Center) else PlayButtons(tracks)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.tiny, Alignment.CenterHorizontally)) {
            TextAction(stringResource(R.string.rename), icon = Icons.Rounded.Edit) { renaming = true }
            TextAction(stringResource(R.string.export), icon = Icons.Rounded.FileUpload, enabled = tracks.isNotEmpty(), onClick = export)
            TextAction(stringResource(R.string.delete), icon = Icons.Rounded.Delete) { deleting = true }
        }
    }
}

@Composable
private fun rememberM3uExport(playlist: Playlist, tracks: List<Track>): () -> Unit {
    val app = LocalContext.current.app
    val playing = LocalPlaying.current
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/x-mpegurl")) { file ->
        if (file == null) return@rememberLauncherForActivityResult
        app.scope.launch {
            val isSaved = app.playlistFiles.write(file, tracks)
            if (isSaved) playing.say(R.string.list_exported, playlist.name) else playing.say(R.string.file_not_saved)
        }
    }
    return { create.launch("${playlist.name}.m3u") }
}

@Composable
private fun DeleteDialog(playlist: Playlist, onDismiss: () -> Unit) {
    val store = LocalContext.current.app.playlists
    val nav = LocalNav.current
    val playing = LocalPlaying.current
    fun delete() {
        onDismiss()
        nav.back()
        store.delete(playlist.id)
        playing.say(R.string.list_deleted)
    }
    AppDialog(
        title = stringResource(R.string.delete_list_question, playlist.name),
        onDismiss = onDismiss,
        confirm = Action(stringResource(R.string.delete), ::delete),
    ) { Paragraph(stringResource(R.string.delete_list_text)) }
}

@Composable
private fun DraggableRow(
    playlist: Playlist,
    order: ReorderState,
    tracks: List<Track>,
    position: Int,
    isMoving: Boolean,
    modifier: Modifier,
) {
    val store = LocalContext.current.app.playlists
    val playing = LocalPlaying.current
    val track = tracks[position]
    val isFirst = position == 0
    val isLast = position == tracks.lastIndex
    fun change(edited: List<Long>) = store.set(playlist.id, edited)
    Row(
        modifier
            .zIndex(if (isMoving) 1f else 0f)
            .graphicsLayer { translationY = if (isMoving) order.offset else 0f }
            .background(if (isMoving) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DragHandle(order, track.id)
        TrackRow(
            track,
            onClick = { playing.play(tracks, position) },
            modifier = Modifier.weight(1f),
            extraMenu = buildList {
                add(Action(stringResource(R.string.remove_from_list)) { change(PlaylistEdits.remove(order.ids, position)) })
                if (!isFirst) {
                    add(
                        Action(stringResource(R.string.move_up)) {
                            change(PlaylistEdits.move(order.ids, position, position - 1))
                        },
                    )
                }
                if (!isLast) {
                    add(
                        Action(stringResource(R.string.move_down)) {
                            change(PlaylistEdits.move(order.ids, position, position + 1))
                        },
                    )
                }
            },
        )
    }
}

@Composable
private fun DragHandle(order: ReorderState, id: Long) {
    Icon(
        Icons.Rounded.DragHandle,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = Space.small).size(Measure.touch).padding(Space.medium).pointerInput(id) {
            detectDragGestures(onDragStart = {
                order.start(id)
            }, onDragEnd = order::settle, onDragCancel = order::settle) { change, amount ->
                change.consume()
                order.moveBy(amount.y)
            }
        },
    )
}
