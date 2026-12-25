package com.dadplayer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.media3.common.Player
import com.dadplayer.R
import com.dadplayer.library.Track
import com.dadplayer.playback.Deck
import com.dadplayer.ui.design.CoverImage
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.IconCrossfade
import com.dadplayer.ui.design.ItemTitle
import com.dadplayer.ui.design.LoadingSpinner
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.ProgressLine
import com.dadplayer.ui.design.Reveal
import com.dadplayer.ui.design.ShapedIconButton
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.asTint
import com.dadplayer.ui.design.colorsOf
import com.dadplayer.ui.design.described
import com.dadplayer.ui.design.edges
import com.dadplayer.ui.design.isTakingLong
import com.dadplayer.ui.design.rememberTrackWithCover
import kotlinx.coroutines.delay

private val WIDE_ENOUGH = Measure.card * 2

/**
 * Both players at the bottom of every page, side by side on wide screens. The active one is highlighted.
 * The keyboard covers them, because making room for it would move the whole page.
 */
@Composable
fun MiniPlayers(modifier: Modifier = Modifier) {
    val decks = LocalPlaying.current.decks
    BoxWithConstraints(
        modifier.background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.edges.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
            .padding(horizontal = Space.small, vertical = Space.small),
    ) {
        val isWide = maxWidth > WIDE_ENOUGH
        if (isWide) {
            Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                decks.all.forEach { MiniPlayer(it, isActive = decks.target == it, Modifier.weight(1f)) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(Space.small)) {
                decks.all.forEach { MiniPlayer(it, isActive = decks.target == it) }
            }
        }
    }
}

@Composable
private fun MiniPlayer(deck: Deck, isActive: Boolean, modifier: Modifier = Modifier) {
    val nav = LocalNav.current
    val index = LocalIndex.current
    val own = colorsOf(deck)
    val colors = MaterialTheme.colorScheme
    val track = deck.current?.let(index::track) ?: deck.track
    val description = when {
        track == null -> stringResource(R.string.mini_empty, deck.title)
        else -> stringResource(if (deck.isPlaying) R.string.mini_playing else R.string.mini_paused, deck.title, track.title)
    }
    Surface(
        onClick = { nav.go(Screen.Player(deck.id)) },
        shape = MaterialTheme.shapes.medium,
        color = if (isActive) own.container else colors.surfaceContainerHigh,
        contentColor = if (isActive) own.onContainer else colors.onSurface,
        border = if (isActive) BorderStroke(Measure.line, own.main) else null,
        modifier = modifier.fillMaxWidth().described(description),
    ) {
        Row(Modifier.padding(Space.small), verticalAlignment = Alignment.CenterVertically) {
            DeckCover(deck, track, Modifier.size(Measure.smallCover))
            Column(Modifier.weight(1f).padding(horizontal = Space.medium)) {
                ItemTitle(
                    track?.title ?: stringResource(if (deck.queue.isEmpty()) R.string.choose_what_to_hear else R.string.loading),
                    lines = 1,
                )
                PlayerStatus(deck, track, muted = if (isActive) own.subtle else colors.onSurfaceVariant)
                Box(Modifier.padding(top = Space.tiny).height(Measure.progress)) { if (track != null) MiniProgress(deck, track) }
            }
            PlayPause(deck, Measure.smallPlay)
        }
    }
}

@Composable
private fun PlayerStatus(deck: Deck, track: Track?, muted: Color) {
    val own = colorsOf(deck).main
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(deckIcon(deck), contentDescription = null, tint = own, modifier = Modifier.padding(end = Space.tiny).size(Measure.smallIcon))
        Text(deck.title, style = MaterialTheme.typography.bodyMedium, color = own, fontWeight = FontWeight.Bold)
        deck.statusText(track)?.let { status ->
            Details(" · $status", lines = 1, color = if (deck.problem != null) MaterialTheme.colorScheme.error else muted)
        }
    }
}

@Composable
private fun MiniProgress(deck: Deck, track: Track) {
    val position by rememberPosition(deck)
    val duration = deck.durationMs.takeIf { it > 0 } ?: track.durationMs
    if (duration <= 0) return
    ProgressLine({ position.toFloat() / duration }, color = colorsOf(deck).main)
}

@Composable
private fun Deck.statusText(track: Track?) = when {
    blocked -> stringResource(R.string.connect_headphones)
    problem != null -> problem.orEmpty()
    track != null -> artistOf(track)
    else -> null
}

/** The cover of the player's track, or the player's icon if it has none. */
@Composable
fun DeckCover(deck: Deck, track: Track?, modifier: Modifier, shape: Shape = MaterialTheme.shapes.small) =
    Reveal(rememberTrackWithCover(track), modifier, key = { it?.id }) { shown ->
        if (shown == null) {
            DeckIcon(deck, Modifier.fillMaxSize(), shape)
        } else {
            CoverImage(shown, shown.album, Modifier.fillMaxSize(), shape, Icons.Rounded.MusicNote)
        }
    }

@Composable
private fun DeckIcon(deck: Deck, modifier: Modifier, shape: Shape) {
    val own = colorsOf(deck).main
    Box(modifier.clip(shape).background(own.asTint()), contentAlignment = Alignment.Center) {
        Icon(deckIcon(deck), contentDescription = null, tint = own, modifier = Modifier.fillMaxSize(0.5f))
    }
}

@Composable
fun PlayPause(deck: Deck, size: Dp) {
    val own = colorsOf(deck)
    ShapedIconButton(
        isOn = deck.isPlayingOrLoading,
        size = size,
        colors = IconButtonDefaults.filledIconButtonColors(containerColor = own.main, contentColor = own.onMain),
        onClick = deck::toggle,
        enabled = deck.isPlayingOrLoading || (deck.queue.isNotEmpty() && !deck.blocked),
    ) { iconSize ->
        IconCrossfade(isTakingLong(deck.loading) to deck.isPlayingOrLoading) { (isLoading, isPlayingOrLoading) ->
            when {
                isLoading -> LoadingSpinner(Modifier.size(iconSize), color = own.onMain)
                isPlayingOrLoading -> Icon(Icons.Rounded.Pause, stringResource(R.string.pause_player, deck.title), Modifier.size(iconSize))
                else -> Icon(Icons.Rounded.PlayArrow, stringResource(R.string.play_player, deck.title), Modifier.size(iconSize))
            }
        }
    }
}

/** The playback position, updated while it's on screen. */
@Composable
fun rememberPosition(deck: Deck): State<Long> = produceState(deck.positionMs, deck, deck.current, deck.isPlaying, deck.seekCount) {
    while (true) {
        value = deck.positionMs
        delay(if (deck.isPlaying) 250 else 1000)
    }
}
