@file:OptIn(ExperimentalMaterial3Api::class)

package com.dadplayer.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.core.net.toUri
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.attempt
import com.dadplayer.podcasts.EpisodeRow
import com.dadplayer.podcasts.INDIVIDUAL_FILES_ID
import com.dadplayer.ui.design.Action
import com.dadplayer.ui.design.ActionsMenu
import com.dadplayer.ui.design.AppSheet
import com.dadplayer.ui.design.CoverImage
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.IconAction
import com.dadplayer.ui.design.ItemTitle
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.ProgressLine
import com.dadplayer.ui.design.ProgressRing
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.colorsOf
import com.dadplayer.ui.design.joinFacts
import com.dadplayer.ui.design.marginsToButton
import com.dadplayer.ui.design.sideMargins
import kotlinx.coroutines.delay

@Composable
fun rememberDownloads(episodes: List<EpisodeRow>): Map<Long, Float> {
    val downloads = LocalContext.current.app.podcasts.downloads
    val someGoing = episodes.any { it.downloading }
    val progress by produceState(emptyMap<Long, Float>(), someGoing) {
        while (someGoing) {
            value = downloads.progress()
            delay(1000)
        }
    }
    return progress
}

fun LazyListScope.episodes(episodes: List<EpisodeRow>, downloads: Map<Long, Float>, inPodcast: Boolean) {
    items(episodes, key = { it.id }) { row -> EpisodeItem(row, row.job?.let(downloads::get) ?: 0f, inPodcast, Modifier.animateItem()) }
}

@Composable
private fun EpisodeItem(row: EpisodeRow, downloaded: Float, inPodcast: Boolean, modifier: Modifier) {
    val playing = LocalPlaying.current
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    val whatATapDoes = if (row.video) stringResource(R.string.open_elsewhere) else stringResource(R.string.play_in, playing.target.title)
    Row(
        modifier.fillMaxWidth()
            .combinedClickable(
                onClickLabel = whatATapDoes,
                onClick = { if (row.video) context.openLink(row.episode.url) else playing.play(listOf(row.track())) },
                onLongClickLabel = stringResource(R.string.more_options),
                onLongClick = { menu = true },
            )
            .marginsToButton(vertical = Space.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!inPodcast) EpisodeCover(row, Modifier.padding(end = Space.medium))
        EpisodeText(row, inPodcast)
        EpisodeButton(row, downloaded, onDownloaded = { menu = true })
        Box {
            IconAction(Icons.Rounded.MoreVert, stringResource(R.string.more_options_of, row.episode.title)) { menu = true }
            EpisodeMenu(row, inPodcast, menu, onDismiss = { menu = false })
        }
    }
}

@Composable
fun EpisodeCover(row: EpisodeRow, modifier: Modifier = Modifier) =
    CoverImage(row.track(), row.podcastTitle, modifier.size(Measure.cover), icon = Icons.Rounded.Podcasts)

@Composable
private fun RowScope.EpisodeText(row: EpisodeRow, inPodcast: Boolean) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.hair)) {
        ItemTitle(row.episode.title, color = if (row.played) colors.onSurfaceVariant else colors.onSurface)
        if (!inPodcast) Details(row.podcastTitle, lines = 1)
        Row(verticalAlignment = Alignment.CenterVertically) {
            EpisodeStateIcon(row, Modifier.padding(end = Space.tiny).size(Measure.smallIcon))
            Details(joinFacts(dayText(row.episode.published), row.state()), lines = 1)
        }
        if (row.started && row.durationMs > 0) EpisodeProgress(row, Modifier.padding(top = Space.tiny))
    }
}

@Composable
private fun EpisodeStateIcon(row: EpisodeRow, modifier: Modifier) {
    val nowIn = LocalPlaying.current.decks.all.firstOrNull { it.current == row.id }
    when {
        nowIn != null -> Icon(
            Icons.Rounded.GraphicEq,
            contentDescription = stringResource(R.string.playing_in, nowIn.title),
            tint = colorsOf(nowIn).main,
            modifier = modifier,
        )

        row.played -> Icon(
            Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = modifier,
        )
    }
}

@Composable
private fun EpisodeRow.state() = when {
    played -> stringResource(R.string.heard)
    started && durationMs > 0 -> timeLeft()
    durationMs > 0 -> lengthText(durationMs)
    video -> stringResource(R.string.youtube)
    else -> ""
}

@Composable
fun EpisodeRow.timeLeft() = stringResource(R.string.time_left, lengthText(durationMs - positionMs))

@Composable
fun EpisodeProgress(row: EpisodeRow, modifier: Modifier = Modifier) =
    ProgressLine({ row.positionMs.toFloat() / row.durationMs.coerceAtLeast(1) }, modifier)

private const val JUST_STARTED = 0.03f

@Composable
private fun EpisodeButton(row: EpisodeRow, downloaded: Float, onDownloaded: () -> Unit) {
    val context = LocalContext.current
    val downloads = context.app.podcasts.downloads
    val title = row.episode.title
    val done = MaterialTheme.colorScheme.primary
    when {
        row.own -> Unit

        row.video -> IconAction(Icons.Rounded.Share, stringResource(R.string.share_episode, title)) {
            context.shareVideo(row.episode.url, title)
        }

        row.downloading -> Box(contentAlignment = Alignment.Center) {
            ProgressRing { downloaded.coerceAtLeast(JUST_STARTED) }
            IconAction(Icons.Rounded.Close, stringResource(R.string.stop_download, title), isSmall = true) { downloads.remove(row.id) }
        }

        row.downloaded -> IconAction(Icons.Rounded.DownloadDone, stringResource(R.string.downloaded), tint = done, onClick = onDownloaded)

        else -> IconAction(Icons.Rounded.Download, stringResource(R.string.download_episode, title)) { downloads.start(row) }
    }
}

@Composable
private fun EpisodeMenu(row: EpisodeRow, inPodcast: Boolean, expanded: Boolean, onDismiss: () -> Unit) {
    val playing = LocalPlaying.current
    val nav = LocalNav.current
    val context = LocalContext.current
    val store = context.app.podcasts
    var notes by remember { mutableStateOf(false) }
    if (notes) NotesSheet(row.id, row.episode.title) { notes = false }

    fun takeOutOfList() {
        playing.decks.all.forEach { deck -> deck.retain { it != row.id } }
        store.removeFile(row)
    }
    val track = listOf(row.track())
    val opening = listOf(
        Action(stringResource(R.string.open)) { context.openLink(row.episode.url) },
        Action(stringResource(R.string.share_more)) { context.shareVideo(row.episode.url, row.episode.title) },
    )
    val sounding = listOf(
        Action(stringResource(R.string.play_in, playing.other.title)) { playing.play(track, deck = playing.other) },
        Action(stringResource(R.string.play_next_in, playing.target.title)) { playing.playNext(track) },
        Action(stringResource(R.string.add_to_queue_of, playing.target.title)) { playing.enqueue(track) },
    )
    val rest = listOfNotNull(
        Action(stringResource(R.string.episode_notes)) { notes = true },
        Action(stringResource(if (row.played) R.string.mark_unheard else R.string.mark_heard)) { store.progress.mark(row, !row.played) },
        Action(stringResource(R.string.delete_download)) { store.downloads.remove(row.id) }.takeIf { row.downloaded },
        Action(stringResource(R.string.remove_from_list), ::takeOutOfList).takeIf { row.episode.podcast == INDIVIDUAL_FILES_ID },
        Action(stringResource(R.string.go_to_podcast)) { nav.go(Screen.PodcastPage(row.episode.podcast)) }.takeIf { !inPodcast },
    )
    ActionsMenu(expanded, onDismiss, (if (row.video) opening else sounding) + rest)
}

fun Context.openLink(url: String) {
    attempt { startActivity(Intent(Intent.ACTION_VIEW, url.toUri())) }
}

/** Shares a video. YouTube's app doesn't accept shared links, so it's added to the chooser separately. */
fun Context.shareVideo(url: String, title: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_TEXT, url).putExtra(Intent.EXTRA_SUBJECT, title).putExtra(Intent.EXTRA_TITLE, title)
    val inYouTube = Intent(Intent.ACTION_VIEW, url.toUri()).setPackage("com.google.android.youtube")
    attempt { startActivity(Intent.createChooser(send, title).putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(inYouTube))) }
}

/** Opens once the notes are loaded, because the sheet would jump if its content grew while opening. */
@Composable
fun NotesSheet(episode: Long, title: String, onDismiss: () -> Unit) {
    val store = LocalContext.current.app.podcasts
    val noNotes = stringResource(R.string.no_notes)
    val loading by produceState<AnnotatedString?>(null, episode) { value = htmlText(store.notes(episode).ifEmpty { noNotes }) }
    val notes = loading ?: return
    AppSheet(title, onDismiss) { Text(notes, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.sideMargins()) }
}

fun htmlText(source: String): AnnotatedString {
    val isPlain = '<' !in source
    val text = AnnotatedString.fromHtml(if (isPlain) source.replace("\n", "<br>") else source)
    return text.subSequence(0, text.text.trimEnd().length)
}
