package com.dadplayer.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.podcasts.EpisodeRow
import com.dadplayer.podcasts.INDIVIDUAL_FILES_ID
import com.dadplayer.podcasts.Podcast
import com.dadplayer.podcasts.PodcastRow
import com.dadplayer.ui.design.Action
import com.dadplayer.ui.design.AppDialog
import com.dadplayer.ui.design.AppMenu
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.IconAction
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.MenuOption
import com.dadplayer.ui.design.PageTitle
import com.dadplayer.ui.design.Paragraph
import com.dadplayer.ui.design.SecondaryAction
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.SwitchChip
import com.dadplayer.ui.design.marginsToButton
import com.dadplayer.ui.design.sideMargins

@Composable
fun PodcastPage(id: Long) {
    val store = LocalContext.current.app.podcasts
    val nav = LocalNav.current
    val podcasts by store.podcasts.collectAsStateWithLifecycle()
    val episodes by remember(id) { store.episodes(id) }.collectAsStateWithLifecycle(null)
    val downloads = rememberDownloads(episodes.orEmpty())
    var onlyUnheard by rememberSaveable { mutableStateOf(false) }
    val row = podcasts?.firstOrNull { it.podcast.id == id }
    val isGone = podcasts != null && row == null
    LaunchedEffect(id) { store.markOpened(id) }
    LaunchedEffect(isGone) { if (isGone) nav.back() }
    if (row == null) return

    val shown = episodes.orEmpty().filter { !onlyUnheard || !it.played }
    Refreshable(id) {
        LazyColumn(Modifier.fillMaxSize()) {
            item(key = "header") {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.medium)) {
                    PodcastTitle(row.podcast, episodes?.size)
                    PodcastAbout(row)
                    Row(Modifier.marginsToButton(), verticalAlignment = Alignment.CenterVertically) {
                        SwitchChip(stringResource(R.string.only_unheard), onlyUnheard) { onlyUnheard = it }
                        Spacer(Modifier.weight(1f))
                        PodcastMenu(row.podcast, episodes.orEmpty())
                    }
                }
            }
            if (episodes != null && shown.isEmpty()) {
                item {
                    Paragraph(stringResource(if (onlyUnheard) R.string.all_heard else R.string.no_episodes), Modifier.padding(Space.wide))
                }
            }
            episodes(shown, downloads, inPodcast = true)
        }
    }
}

@Composable
private fun PodcastTitle(podcast: Podcast, episodes: Int?) {
    Row(Modifier.sideMargins(vertical = Space.small), horizontalArrangement = Arrangement.spacedBy(Space.large)) {
        PodcastCoverImage(podcast.id, podcast.title, podcast.image, Modifier.size(Measure.hero), MaterialTheme.shapes.medium)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.tiny)) {
            PageTitle(podcast.title)
            if (podcast.author != podcast.title) Details(podcast.author)
            val counting = if (podcast.own) R.plurals.audio_count else R.plurals.episode_count
            Details(episodes?.let { pluralStringResource(counting, it, it) }.orEmpty())
        }
    }
}

private const val LINES_AT_FIRST = 3

@Composable
private fun PodcastAbout(row: PodcastRow) {
    val context = LocalContext.current
    val podcast = row.podcast
    val pickFiles = rememberAudioFilesPicker()
    Column(Modifier.sideMargins(), verticalArrangement = Arrangement.spacedBy(Space.small)) {
        if (podcast.problem.isNotEmpty()) Details(podcast.problem, color = MaterialTheme.colorScheme.error)
        if (podcast.about.isNotEmpty()) AboutText(podcast.about)
        when {
            podcast.id == INDIVIDUAL_FILES_ID -> SecondaryAction(
                stringResource(R.string.add_audio),
                icon = Icons.Rounded.Add,
                onClick = pickFiles,
            )

            podcast.own -> Details(stringResource(R.string.folder_podcast_text))

            row.youtube -> Details(stringResource(R.string.youtube_text))
        }
        if (row.youtube && podcast.link.isNotEmpty()) {
            SecondaryAction(stringResource(R.string.see_all_on_youtube), icon = Icons.AutoMirrored.Rounded.OpenInNew) {
                context.openLink(podcast.link)
            }
        }
    }
}

@Composable
private fun AboutText(html: String) {
    var isWhole by rememberSaveable { mutableStateOf(false) }
    Text(
        remember(html) { htmlText(html) },
        style = MaterialTheme.typography.bodyMedium,
        maxLines = if (isWhole) Int.MAX_VALUE else LINES_AT_FIRST,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().animateContentSize().clickable(
            onClickLabel = stringResource(if (isWhole) R.string.show_less else R.string.show_more),
            onClick = { isWhole = !isWhole },
        ),
    )
}

@Composable
private fun PodcastMenu(podcast: Podcast, episodes: List<EpisodeRow>) {
    val store = LocalContext.current.app.podcasts
    var menu by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    if (leaving) LeaveDialog(podcast) { leaving = false }
    Box {
        IconAction(Icons.Rounded.MoreVert, stringResource(R.string.more_options_of, podcast.title)) { menu = true }
        AppMenu(expanded = menu, onDismiss = { menu = false }) {
            MenuOption(stringResource(R.string.look_for_episodes)) {
                menu = false
                store.refresh(podcast.id)
            }
            MenuOption(stringResource(R.string.mark_all_heard), enabled = episodes.any { !it.played }) {
                menu = false
                store.progress.markAll(episodes.filter { !it.played }, played = true)
            }
            MenuOption(stringResource(podcast.leaveLabel())) {
                menu = false
                leaving = true
            }
        }
    }
}

private fun Podcast.leaveLabel() = if (own) R.string.remove else R.string.unfollow

@Composable
private fun LeaveDialog(podcast: Podcast, onDismiss: () -> Unit) {
    val store = LocalContext.current.app.podcasts
    val leave = Action(stringResource(podcast.leaveLabel())) {
        onDismiss()
        store.unfollow(podcast.id)
    }
    AppDialog(
        title = stringResource(if (podcast.own) R.string.remove_question else R.string.unfollow_question, podcast.title),
        onDismiss = onDismiss,
        confirm = leave,
    ) { Paragraph(stringResource(if (podcast.own) R.string.remove_text else R.string.unfollow_text)) }
}
