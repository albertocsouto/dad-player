@file:OptIn(ExperimentalMaterial3Api::class)

package com.dadplayer.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.podcasts.Category
import com.dadplayer.podcasts.DirectoryPodcast
import com.dadplayer.podcasts.Feed
import com.dadplayer.podcasts.FeedEpisode
import com.dadplayer.podcasts.Feeds
import com.dadplayer.podcasts.countryName
import com.dadplayer.ui.design.AppSheet
import com.dadplayer.ui.design.ChipRow
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.FadeThrough
import com.dadplayer.ui.design.IconAction
import com.dadplayer.ui.design.InlineLoading
import com.dadplayer.ui.design.ItemTitle
import com.dadplayer.ui.design.LoadingPage
import com.dadplayer.ui.design.LoadingSpinner
import com.dadplayer.ui.design.MainAction
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.Paragraph
import com.dadplayer.ui.design.RefreshLine
import com.dadplayer.ui.design.SecondaryAction
import com.dadplayer.ui.design.SectionTitle
import com.dadplayer.ui.design.SoftIconAction
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.TextAction
import com.dadplayer.ui.design.described
import com.dadplayer.ui.design.joinFacts
import com.dadplayer.ui.design.sideMargins

private const val EPISODES_SHOWN = 5

/** Finds podcasts to follow. Without a search text, it shows the most popular ones. */
@Composable
fun FindPodcasts(finder: PodcastFinder, follower: PodcastFollower, onAddAddress: (String) -> Unit) {
    val nav = LocalNav.current
    val podcasts by LocalContext.current.app.podcasts.podcasts.collectAsStateWithLifecycle()
    val followed = podcasts.orEmpty()
    var attempts by remember { mutableIntStateOf(0) }
    var previewed by remember { mutableStateOf<DirectoryPodcast?>(null) }
    LaunchedEffect(finder.query, attempts) { finder.search() }

    previewed?.let { podcast ->
        PodcastPreviewSheet(podcast, follower.statusOf(podcast, followed), onDismiss = { previewed = null }) { follower.follow(podcast) }
    }

    val page: @Composable (SearchState) -> Unit = { state ->
        ResultsPage(
            state,
            statusOf = { follower.statusOf(it, followed) },
            onAddAddress = { onAddAddress(finder.text.trim().takeIf(::isAddress).orEmpty()) },
            onRetry = { attempts++ },
            onFollow = follower::follow,
        ) { podcast ->
            followed.idOf(podcast)?.let { nav.go(Screen.PodcastPage(it)) } ?: run { previewed = podcast }
        }
    }
    Box(Modifier.fillMaxSize().imePadding()) {
        FadeThrough(finder.state, key = SearchState::transitionKey) { state ->
            if (state.isChart) Charts(state, finder, page) else page(state)
        }
        if (finder.isLoading && finder.state !is SearchState.Loading) RefreshLine()
    }
}

private val SearchState.isChart get() = query.text.isEmpty()

/** All the charts share a key, so the categories stay in place while the podcasts change. */
private fun SearchState.transitionKey(): Any = if (isChart) Category.ALL else this

@Composable
private fun Charts(state: SearchState, finder: PodcastFinder, page: @Composable (SearchState) -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ChipRow(Category.entries, finder.category, { finder.category = it }, Modifier.padding(vertical = Space.small)) {
            stringResource(it.title)
        }
        FadeThrough(state) { page(it) }
    }
}

@Composable
private fun ResultsPage(
    state: SearchState,
    statusOf: (DirectoryPodcast) -> FollowStatus,
    onAddAddress: () -> Unit,
    onRetry: () -> Unit,
    onFollow: (DirectoryPodcast) -> Unit,
    onOpen: (DirectoryPodcast) -> Unit,
) {
    if (state is SearchState.Loading) return LoadingPage()
    LazyColumn(Modifier.fillMaxSize()) {
        if (state.isChart) item(key = "title") { ChartTitle() }
        when (state) {
            is SearchState.Loading -> Unit
            is SearchState.Address -> item { AddressHint(onAddAddress) }
            is SearchState.Failed -> item { DirectoryFailed(state.why, onRetry) }
            is SearchState.Results -> results(state.podcasts, state.query.text, statusOf, onFollow, onOpen)
        }
        item(key = "footer") { DirectoryFooter(onAddAddress) }
    }
}

/** The title of the charts, with a button to change their country. */
@Composable
private fun ChartTitle() {
    val nav = LocalNav.current
    val name = countryName(LocalContext.current.app.podcastCountry.current, appLocale())
    val spoken = stringResource(R.string.country_now, name)
    SectionTitle(stringResource(R.string.most_heard)) {
        TextAction(name, Modifier.described(spoken), icon = Icons.Rounded.Public) { nav.go(Screen.Countries) }
    }
}

@Composable
private fun AddressHint(onAdd: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(Space.wide), verticalArrangement = Arrangement.spacedBy(Space.medium)) {
        Paragraph(stringResource(R.string.that_is_an_address))
        MainAction(stringResource(R.string.add_that_address), onClick = onAdd)
    }
}

@Composable
private fun DirectoryFailed(@StringRes why: Int, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(Space.wide), verticalArrangement = Arrangement.spacedBy(Space.medium)) {
        Paragraph(stringResource(why))
        SecondaryAction(stringResource(R.string.retry), onClick = onRetry)
    }
}

private fun LazyListScope.results(
    podcasts: List<DirectoryPodcast>,
    text: String,
    statusOf: (DirectoryPodcast) -> FollowStatus,
    onFollow: (DirectoryPodcast) -> Unit,
    onOpen: (DirectoryPodcast) -> Unit,
) {
    if (podcasts.isEmpty()) item { Paragraph(stringResource(R.string.no_podcasts_found, text), Modifier.padding(Space.wide)) }
    items(podcasts, key = { it.feed }) { podcast ->
        ResultRow(
            podcast,
            statusOf(podcast),
            onOpen = { onOpen(podcast) },
            onFollow = { onFollow(podcast) },
        )
    }
}

@Composable
private fun DirectoryFooter(onAddAddress: () -> Unit) {
    val country = LocalContext.current.app.podcastCountry.current
    Column(Modifier.fillMaxWidth().sideMargins(vertical = Space.large), verticalArrangement = Arrangement.spacedBy(Space.small)) {
        Details(stringResource(R.string.directory_credit, countryName(country, appLocale())))
        SecondaryAction(stringResource(R.string.add_address_title), onClick = onAddAddress)
    }
}

@Composable
private fun ResultRow(podcast: DirectoryPodcast, status: FollowStatus, onOpen: () -> Unit, onFollow: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onOpen)
            .padding(start = Space.large, end = Space.medium, top = Space.medium, bottom = Space.medium),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ResultCover(podcast, Modifier.padding(end = Space.medium).size(Measure.cover))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.hair)) {
            ItemTitle(podcast.title)
            Details(podcast.author, lines = 1)
            Details(podcast.facts(), lines = 2)
        }
        when (status) {
            FollowStatus.IN_PROGRESS -> Box(Modifier.size(Measure.touch), contentAlignment = Alignment.Center) { LoadingSpinner() }

            FollowStatus.YES -> IconAction(
                Icons.Rounded.Check,
                stringResource(R.string.following_podcast, podcast.title),
                tint = MaterialTheme.colorScheme.primary,
                onClick = onOpen,
            )

            FollowStatus.NO -> SoftIconAction(Icons.Rounded.Add, stringResource(R.string.follow_podcast, podcast.title), onClick = onFollow)
        }
    }
}

@Composable
private fun ResultCover(podcast: DirectoryPodcast, modifier: Modifier) =
    PodcastCoverImage(Feeds.podcastId(podcast.feed), podcast.title, podcast.image, modifier)

/** Such as "Comedy · last one 4 days ago". */
@Composable
private fun DirectoryPodcast.facts(): String {
    val age = dayText(lastEpisodeAt)
    return joinFacts(genre, if (age.isEmpty()) null else stringResource(R.string.last_episode, age))
}

/** Shows a podcast before following it. */
@Composable
private fun PodcastPreviewSheet(podcast: DirectoryPodcast, status: FollowStatus, onDismiss: () -> Unit, onFollow: () -> Unit) {
    val store = LocalContext.current.app.podcasts
    val preview by produceState<Result<Feed>?>(null, podcast.feed) { value = store.preview(podcast.feed) }
    AppSheet(podcast.title, onDismiss, hasFixedHeight = true) {
        Column(Modifier.sideMargins(), verticalArrangement = Arrangement.spacedBy(Space.medium)) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.large), verticalAlignment = Alignment.CenterVertically) {
                ResultCover(podcast, Modifier.size(Measure.bigCover))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
                    Details(podcast.author)
                    Details(podcast.facts())
                    MainAction(
                        stringResource(if (status == FollowStatus.YES) R.string.already_following else R.string.follow),
                        enabled = status == FollowStatus.NO,
                        onClick = { close(onFollow) },
                    )
                }
            }
            FadeThrough(preview) { came -> came?.fold(onSuccess = { FeedPreview(it) }, onFailure = { PreviewFailed() }) ?: InlineLoading() }
        }
    }
}

@Composable
private fun PreviewFailed() = Details(stringResource(R.string.feed_timeout), color = MaterialTheme.colorScheme.error)

private const val ABOUT_LINES = 8

@Composable
private fun FeedPreview(feed: Feed) {
    Column(verticalArrangement = Arrangement.spacedBy(Space.medium)) {
        if (feed.about.isNotBlank()) {
            Text(
                remember(feed) { htmlText(feed.about) },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = ABOUT_LINES,
                overflow = TextOverflow.Ellipsis,
            )
        }
        ItemTitle(stringResource(R.string.latest_episodes))
        feed.episodes.sortedByDescending { it.published }.take(EPISODES_SHOWN).forEach { EpisodePreview(it) }
    }
}

@Composable
private fun EpisodePreview(episode: FeedEpisode) {
    val length = if (episode.durationMs > 0) lengthText(episode.durationMs) else null
    Column {
        Text(episode.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Details(joinFacts(dayText(episode.published), length))
    }
}

@Composable
fun ReportFollowed(follower: PodcastFollower) {
    val playing = LocalPlaying.current
    LaunchedEffect(follower.result) {
        val (title, problem) = follower.result ?: return@LaunchedEffect
        if (problem == null) playing.say(R.string.following_now, title) else playing.say(R.string.follow_failed, title, problem)
        follower.consumeResult()
    }
}
