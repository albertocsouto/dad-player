@file:OptIn(ExperimentalMaterial3Api::class)

package com.dadplayer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.playback.Deck
import com.dadplayer.playback.QueueItem
import com.dadplayer.podcasts.isEpisode
import com.dadplayer.ui.design.AppRow
import com.dadplayer.ui.design.AppSheet
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.IconAction
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.Paragraph
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.TextAction
import com.dadplayer.ui.design.colorsOf
import com.dadplayer.ui.design.sideMargins

@Composable
fun QueueSheet(deck: Deck, onDismiss: () -> Unit) {
    val app = LocalContext.current.app
    val playing = LocalPlaying.current
    val keys = remember(deck.queue) { deck.queue.keys() }
    val songIds = deck.queue.map { it.trackId }.filterNot(::isEpisode)
    val list =
        rememberLazyListState(initialFirstVisibleItemIndex = deck.queue.indexOfFirst { it.index == deck.currentIndex }.coerceAtLeast(0))
    var naming by remember { mutableStateOf(false) }
    val saveAsList: @Composable () -> Unit = { TextAction(stringResource(R.string.save_as_list)) { naming = true } }
    AppSheet(
        title = stringResource(R.string.queue_of, deck.title),
        onDismiss = onDismiss,
        hasFixedHeight = true,
        scrollsItself = true,
        besideTitle = saveAsList.takeIf { songIds.isNotEmpty() },
    ) {
        if (naming) {
            NameDialog(stringResource(R.string.save_queue_title), "", stringResource(R.string.save), onDismiss = {
                naming = false
            }) { name ->
                app.playlists.create(name, songIds) { playing.sayCount(R.plurals.queue_saved, songIds.size, name) }
                close()
            }
        }
        if (deck.queue.isEmpty()) Paragraph(stringResource(R.string.queue_empty), Modifier.sideMargins(vertical = Space.wide))
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = Space.wide)) {
            itemsIndexed(deck.queue, key = { position, _ -> keys[position] }) { position, item ->
                QueueRow(deck, item, position + 1, Modifier.animateItem())
            }
        }
    }
}

/** Stable keys for the rows. A track may be in the queue several times, so the key includes which one it is. */
private fun List<QueueItem>.keys(): List<String> {
    val times = mutableMapOf<Long, Int>()
    return map { "${it.trackId}/${times.merge(it.trackId, 1, Int::plus)}" }
}

@Composable
private fun QueueRow(deck: Deck, item: QueueItem, position: Int, modifier: Modifier) {
    val own = colorsOf(deck)
    val track = LocalIndex.current.track(item.trackId) ?: item.track
    val isCurrent = item.index == deck.currentIndex
    AppRow(
        title = track.title,
        onClick = { deck.jumpTo(item.index) },
        modifier = modifier,
        details = artistOf(track),
        isCurrent = isCurrent,
        background = if (isCurrent) own.container else Color.Transparent,
        leading = {
            Box(Modifier.widthIn(min = Measure.bigIcon), contentAlignment = Alignment.Center) {
                if (isCurrent) {
                    Icon(Icons.Rounded.GraphicEq, contentDescription = stringResource(R.string.playing_now), tint = own.main)
                } else {
                    Details("$position")
                }
            }
        },
        trailing = {
            IconAction(Icons.Rounded.Close, stringResource(R.string.remove_from_queue, track.title)) { deck.remove(item.index) }
        },
    )
}
