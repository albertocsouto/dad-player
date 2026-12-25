@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.dadplayer.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.library.Track
import com.dadplayer.podcasts.EpisodeRow
import com.dadplayer.podcasts.PodcastRow
import com.dadplayer.podcasts.Podcasts
import com.dadplayer.ui.design.ChipBar
import com.dadplayer.ui.design.CoverImage
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.EmptyState
import com.dadplayer.ui.design.Entry
import com.dadplayer.ui.design.EntryGroup
import com.dadplayer.ui.design.FadeThrough
import com.dadplayer.ui.design.Hero
import com.dadplayer.ui.design.IconAction
import com.dadplayer.ui.design.ItemTitle
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.PageTitle
import com.dadplayer.ui.design.ProgressLine
import com.dadplayer.ui.design.PullToRefresh
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.acrossMargins
import com.dadplayer.ui.design.described

private enum class PodcastView(@StringRes val title: Int, @StringRes val whenEmpty: Int) {
    ALL(R.string.podcasts_all, R.string.podcasts_latest_empty),
    LATEST(R.string.podcasts_latest, R.string.podcasts_latest_empty),
    STARTED(R.string.podcasts_started, R.string.podcasts_started_empty),
    DOWNLOADED(R.string.podcasts_downloaded, R.string.podcasts_downloaded_empty),
    ;

    fun episodesIn(store: Podcasts) = when (this) {
        ALL, STARTED -> store.started
        LATEST -> store.latest
        DOWNLOADED -> store.downloaded
    }
}

@Composable
fun PodcastsTab(onAddAddress: () -> Unit) {
    val store = LocalContext.current.app.podcasts
    val podcasts by store.podcasts.collectAsStateWithLifecycle()
    val followed = podcasts ?: return
    val ways = rememberAddOptions(onAddAddress)
    LaunchedEffect(followed.isEmpty()) { if (followed.isNotEmpty()) store.refreshIfStale() }
    if (followed.isEmpty()) NoPodcasts(ways) else FollowedPodcasts(followed, ways)
}

@Composable
private fun NoPodcasts(ways: List<Entry>) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = Space.wide),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Hero(Icons.Rounded.Podcasts)
        PageTitle(stringResource(R.string.podcasts_yours), Modifier.padding(vertical = Space.large))
        EntryGroup(ways)
    }
}

@Composable
private fun FollowedPodcasts(podcasts: List<PodcastRow>, ways: List<Entry>) {
    var view by rememberSaveable { mutableStateOf(PodcastView.ALL) }
    var adding by remember { mutableStateOf(false) }
    if (adding) AddPodcastSheet(ways) { adding = false }
    Column(Modifier.fillMaxSize()) {
        ChipBar(PodcastView.entries, view, { view = it }, { stringResource(it.title) }) {
            IconAction(Icons.Rounded.Add, stringResource(R.string.add_podcasts)) { adding = true }
        }
        Refreshable {
            FadeThrough(view) { now ->
                val store = LocalContext.current.app.podcasts
                val episodes by now.episodesIn(store).collectAsStateWithLifecycle()
                val loaded = episodes ?: return@FadeThrough Box(Modifier.fillMaxSize())
                if (now == PodcastView.ALL) PodcastGrid(podcasts, started = loaded) else EpisodeList(now, loaded)
            }
        }
    }
}

/** Adds pull to refresh. Automatic refreshes only show a thin progress line. */
@Composable
fun Refreshable(podcast: Long? = null, content: @Composable () -> Unit) {
    val store = LocalContext.current.app.podcasts
    val refreshing by store.refreshing.collectAsStateWithLifecycle()
    var wasAsked by remember { mutableStateOf(false) }
    LaunchedEffect(refreshing == null) { if (refreshing == null) wasAsked = false }
    fun refresh() {
        wasAsked = true
        store.refresh(podcast)
    }
    PullToRefresh(isRefreshing = wasAsked, onRefresh = ::refresh) {
        content()
        refreshing?.takeIf { !wasAsked }?.let { (done, total) ->
            ProgressLine({ if (total > 0) done.toFloat() / total else 0f }, height = Measure.line)
        }
    }
}

@Composable
private fun PodcastGrid(podcasts: List<PodcastRow>, started: List<EpisodeRow>) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(Measure.smallestPodcast),
        contentPadding = PaddingValues(horizontal = Space.large, vertical = Space.medium),
        horizontalArrangement = Arrangement.spacedBy(Space.medium),
        verticalArrangement = Arrangement.spacedBy(Space.large),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (started.isNotEmpty()) item(key = "started", span = { GridItemSpan(maxLineSpan) }) { ContinueListening(started) }
        items(podcasts, key = { it.podcast.id }) { PodcastCard(it, Modifier.animateItem()) }
    }
}

private const val STARTED_SHOWN = 10

@Composable
private fun ContinueListening(started: List<EpisodeRow>) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
        ItemTitle(stringResource(R.string.keep_listening))
        LazyRow(
            contentPadding = PaddingValues(horizontal = Space.large),
            horizontalArrangement = Arrangement.spacedBy(Space.small),
            modifier = Modifier.acrossMargins(Space.large),
        ) {
            items(started.take(STARTED_SHOWN), key = { it.id }) { StartedEpisode(it, Modifier.animateItem()) }
        }
    }
}

@Composable
private fun StartedEpisode(row: EpisodeRow, modifier: Modifier) {
    val playing = LocalPlaying.current
    Surface(
        onClick = { playing.play(listOf(row.track())) },
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier.width(Measure.card),
    ) {
        Row(Modifier.padding(Space.medium), verticalAlignment = Alignment.CenterVertically) {
            EpisodeCover(row, Modifier.padding(end = Space.medium))
            Column(verticalArrangement = Arrangement.spacedBy(Space.hair)) {
                ItemTitle(row.episode.title, takesAllLines = true)
                Details(row.timeLeft(), lines = 1)
                EpisodeProgress(row, Modifier.padding(top = Space.tiny))
            }
        }
    }
}

@Composable
private fun EpisodeList(view: PodcastView, episodes: List<EpisodeRow>) {
    val downloads = rememberDownloads(episodes)
    if (episodes.isEmpty()) return EmptyState(Icons.Rounded.Podcasts, stringResource(view.title), stringResource(view.whenEmpty))
    LazyColumn(Modifier.fillMaxSize()) { episodes(episodes, downloads, inPodcast = false) }
}

@Composable
fun ReportFailedDownloads() {
    val downloads = LocalContext.current.app.podcasts.downloads
    val playing = LocalPlaying.current
    val failed by downloads.failed.collectAsStateWithLifecycle()
    LaunchedEffect(failed) {
        failed?.let { playing.say(R.string.download_failed, it) }
        downloads.consumeFailure()
    }
}

@Composable
private fun PodcastCard(row: PodcastRow, modifier: Modifier) {
    val nav = LocalNav.current
    val podcast = row.podcast
    val whatIsNew = pluralStringResource(R.plurals.new_episodes, row.fresh, podcast.title, row.fresh)
    Column(
        modifier.clip(MaterialTheme.shapes.medium)
            .clickable { nav.go(Screen.PodcastPage(podcast.id)) }
            .described(if (row.fresh > 0) whatIsNew else podcast.title),
    ) {
        Box {
            PodcastCoverImage(
                podcast.id,
                podcast.title,
                podcast.image,
                Modifier.fillMaxWidth().aspectRatio(1f),
                MaterialTheme.shapes.medium,
            )
            if (row.fresh > 0) NewEpisodes(row.fresh, Modifier.align(Alignment.TopEnd).padding(Space.small))
        }
        Column(Modifier.padding(horizontal = Space.tiny, vertical = Space.small)) {
            Text(podcast.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Details(dayText(row.latest), lines = 1)
        }
    }
}

private const val MAX_COUNT_SHOWN = 99

@Composable
private fun NewEpisodes(count: Int, modifier: Modifier) {
    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = modifier) {
        Text(
            if (count > MAX_COUNT_SHOWN) "$MAX_COUNT_SHOWN+" else "$count",
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = Space.small, vertical = Space.hair),
        )
    }
}

/** The cover of a podcast. Works for podcasts that aren't followed too, whose [id] comes from their address. */
@Composable
fun PodcastCoverImage(id: Long, title: String, address: String, modifier: Modifier, shape: Shape = MaterialTheme.shapes.small) {
    val cover = if (address.isEmpty()) null else Track(id = -id, title = title, cover = address)
    CoverImage(cover, title, modifier, shape, Icons.Rounded.Podcasts)
}
