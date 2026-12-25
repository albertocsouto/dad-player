package com.dadplayer.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.media3.common.Player
import com.dadplayer.R
import com.dadplayer.library.Track
import com.dadplayer.playback.Deck
import com.dadplayer.podcasts.isEpisode
import com.dadplayer.ui.design.AppMenu
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.FadeThrough
import com.dadplayer.ui.design.IconAction
import com.dadplayer.ui.design.ItemTitle
import com.dadplayer.ui.design.LocalDark
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.MenuOption
import com.dadplayer.ui.design.PlaybackWave
import com.dadplayer.ui.design.ShapedIconButton
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.TextAction
import com.dadplayer.ui.design.acrossMargins
import com.dadplayer.ui.design.colorsOf
import com.dadplayer.ui.design.described
import com.dadplayer.ui.design.edges
import com.dadplayer.ui.design.readable
import com.dadplayer.ui.design.rememberCoverColor
import com.dadplayer.ui.design.sliderColors

private class PlayerColors(val top: Color, val middle: Color, val bottom: Color, val text: Color, val muted: Color, val warning: Color)

/** A background with a tone of the cover's color, and text colors that are readable on it. */
@Composable
private fun playerColors(deck: Deck, track: Track?): PlayerColors {
    val tint by animateColorAsState(
        rememberCoverColor(track) ?: colorsOf(deck).container,
        MaterialTheme.motionScheme.slowEffectsSpec(),
        label = "cover color",
    )
    val scheme = MaterialTheme.colorScheme
    val dark = LocalDark.current
    val top = lerp(scheme.surface, tint, 0.55f)
    fun Color.on(ratio: Float) = readable(dark, top to ratio, scheme.surface to ratio)
    return PlayerColors(
        top = top,
        middle = lerp(scheme.surface, top, 0.5f),
        bottom = scheme.surface,
        text = scheme.onSurface.on(7f),
        muted = scheme.onSurfaceVariant.on(4.5f),
        warning = scheme.error.on(4.5f),
    )
}

/** The full-screen player. The cover takes the space left by the controls, so they stay on screen with large text. */
@Composable
fun PlayerScreen(deck: Deck, onClose: () -> Unit) {
    val track = deck.current?.let(LocalIndex.current::track) ?: deck.track
    val colors = playerColors(deck, track)
    var showingQueue by remember { mutableStateOf(false) }
    if (showingQueue) QueueSheet(deck) { showingQueue = false }
    val background = Brush.verticalGradient(listOf(colors.top, colors.middle, colors.bottom))

    Surface(Modifier.fillMaxSize(), color = colors.bottom, contentColor = colors.text) {
        BoxWithConstraints(
            Modifier.fillMaxSize().background(
                background,
            ).windowInsetsPadding(WindowInsets.edges).padding(horizontal = Space.wide, vertical = Space.small),
        ) {
            val isWide = maxWidth > maxHeight
            if (isWide) {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.wide), verticalAlignment = Alignment.CenterVertically) {
                    BigCover(deck, track, Modifier.weight(0.8f).fillMaxHeight())
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                        Header(deck, colors, onClose) { showingQueue = true }
                        Controls(deck, track, colors, compact = true)
                    }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Header(deck, colors, onClose) { showingQueue = true }
                    BigCover(deck, track, Modifier.fillMaxWidth().weight(1f).padding(vertical = Space.large))
                    Controls(deck, track, colors, compact = false)
                }
            }
        }
    }
}

@Composable
private fun BigCover(deck: Deck, track: Track?, modifier: Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) { DeckCover(deck, track, Modifier.aspectRatio(1f), MaterialTheme.shapes.extraLarge) }
}

@Composable
private fun Header(deck: Deck, colors: PlayerColors, onClose: () -> Unit, onQueue: () -> Unit) {
    Box(Modifier.fillMaxWidth().acrossMargins(Space.medium), contentAlignment = Alignment.Center) {
        IconAction(
            Icons.Rounded.KeyboardArrowDown,
            stringResource(R.string.close),
            Modifier.align(Alignment.CenterStart),
            onClick = onClose,
        )
        PlayerBadge(deck)
        Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
            TimerButton(deck)
            IconAction(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.queue_of, deck.title), onClick = onQueue)
        }
    }
    OutputStatus(deck, colors)
}

@Composable
private fun PlayerBadge(deck: Deck) {
    val own = colorsOf(deck)
    Surface(shape = CircleShape, color = own.main, contentColor = own.onMain) {
        Row(
            Modifier.padding(horizontal = Space.medium, vertical = Space.small),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.small),
        ) {
            Icon(deckIcon(deck), contentDescription = null, modifier = Modifier.size(Measure.smallIcon))
            Text(deck.title, style = MaterialTheme.typography.titleSmall)
        }
    }
}

@Composable
private fun OutputStatus(deck: Deck, colors: PlayerColors) {
    val sentElsewhere = deck.routed?.takeIf { deck.isPlaying && deck.device != null && it.id != deck.device?.id }
    val problem = deck.problem
    val (text, isWarning) = when {
        deck.blocked -> stringResource(R.string.sounds_only_on_headphones) to false
        problem != null -> stringResource(R.string.problem_retry, problem) to true
        sentElsewhere != null -> stringResource(R.string.sent_elsewhere, sentElsewhere.productName) to true
        deck.needsHeadphones -> stringResource(R.string.sounds_on, deck.device?.productName.toString()) to false
        else -> stringResource(R.string.sounds_on_speaker) to false
    }
    Details(text, color = if (isWarning) colors.warning else colors.muted, align = TextAlign.Center)
}

@Composable
private fun Controls(deck: Deck, track: Track?, colors: PlayerColors, compact: Boolean) {
    TrackInfo(deck, track, colors, compact)
    Progress(deck, track?.durationMs ?: 0L)
    val playSize = if (compact) Measure.play else Measure.bigPlay
    if (deck.isEpisode) EpisodeButtons(deck, playSize) else MusicButtons(deck, playSize)
    VolumeControl(deck, if (compact) null else stringResource(R.string.volume), muted = colors.muted)
    if (!deck.needsHeadphones && !compact) LimitButton()
}

/** Has the same height for short and long titles, so nothing moves from one track to the next. */
@Composable
private fun TrackInfo(deck: Deck, track: Track?, colors: PlayerColors, compact: Boolean) {
    FadeThrough(track, key = { it?.id }) { shown ->
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            TrackTitle(shown?.title ?: stringResource(R.string.nothing_queued), lines = if (compact) 1 else 2)
            ArtistRow(shown, colors)
            if (!deck.isEpisode && !compact) Details(shown?.album.orEmpty(), lines = 1, color = colors.muted)
        }
    }
}

@Composable
private fun TrackTitle(title: String, lines: Int) {
    val styles = MaterialTheme.typography
    val style = if (lines == 1) styles.titleLargeEmphasized else styles.headlineSmallEmphasized
    Box(contentAlignment = Alignment.BottomCenter) {
        Text("", style = style, minLines = lines)
        Text(title, style = style, textAlign = TextAlign.Center, maxLines = lines, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ArtistRow(track: Track?, colors: PlayerColors) {
    var showingNotes by remember { mutableStateOf(false) }
    if (showingNotes && track != null) NotesSheet(track.id, track.title) { showingNotes = false }
    Row(verticalAlignment = Alignment.CenterVertically) {
        val who = track?.let { artistOf(it) } ?: stringResource(R.string.choose_what_to_hear)
        ItemTitle(who, Modifier.weight(1f, fill = false), color = colors.muted, lines = 1)
        if (track != null && isEpisode(track.id)) {
            val spoken = Modifier.described(stringResource(R.string.episode_notes))
            TextAction(stringResource(R.string.notes), spoken, color = colors.muted) { showingNotes = true }
        }
    }
}

@Composable
private fun Progress(deck: Deck, knownDuration: Long) {
    val own = colorsOf(deck)
    val position by rememberPosition(deck)
    val duration = deck.durationMs.takeIf { it > 0 } ?: knownDuration
    var dragging by remember { mutableStateOf<Float?>(null) }
    val slider = remember { SliderState() }
    LaunchedEffect(position, duration, dragging) {
        if (dragging == null) slider.value = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
    }
    val shown = dragging?.let { (it * duration).toLong() } ?: position
    Column(Modifier.fillMaxWidth().padding(top = Space.small)) {
        Slider(
            state = slider,
            onValueChange = {
                dragging = it
                slider.value = it
            },
            onValueChangeFinished = {
                dragging?.let { deck.seekTo((it * duration).toLong()) }
                dragging = null
            },
            enabled = duration > 0,
            colors = sliderColors(own.main),
            track = {
                PlaybackWave(progress = { it.value }, color = own.main, sounds = deck.isPlayingOrLoading && dragging == null)
            },
            modifier = Modifier.described(
                stringResource(R.string.position),
                stringResource(R.string.position_of, time(shown), time(duration)),
            ),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Details(time(shown), color = LocalContentColor.current)
            Details(time(duration), color = LocalContentColor.current)
        }
    }
}

@Composable
private fun ButtonRow(content: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().padding(vertical = Space.small),
    horizontalArrangement = Arrangement.SpaceEvenly,
    verticalAlignment = Alignment.CenterVertically,
    content = content,
)

@Composable
private fun RoundButton(icon: ImageVector, description: String, enabled: Boolean = true, onClick: () -> Unit) =
    ShapedIconButton(isOn = false, Measure.bigTouch, IconButtonDefaults.iconButtonColors(), onClick, enabled) { size ->
        Icon(icon, contentDescription = description, modifier = Modifier.size(size))
    }

@Composable
private fun SwitchButton(icon: ImageVector, description: String, isOn: Boolean, deck: Deck, onClick: () -> Unit) {
    val own = colorsOf(deck)
    val colors = if (isOn) {
        IconButtonDefaults.iconButtonColors(containerColor = own.container, contentColor = own.main)
    } else {
        IconButtonDefaults.iconButtonColors(contentColor = LocalContentColor.current)
    }
    ShapedIconButton(isOn, Measure.touch, colors, onClick) { size ->
        Icon(icon, contentDescription = description, modifier = Modifier.size(size))
    }
}

@Composable
private fun MusicButtons(deck: Deck, playSize: Dp) = ButtonRow {
    SwitchButton(
        Icons.Rounded.Shuffle,
        stringResource(if (deck.shuffle) R.string.shuffle_on else R.string.shuffle_off),
        deck.shuffle,
        deck,
        deck::toggleShuffle,
    )
    RoundButton(Icons.Rounded.SkipPrevious, stringResource(R.string.previous), onClick = deck::previous)
    PlayPause(deck, playSize)
    RoundButton(Icons.Rounded.SkipNext, stringResource(R.string.next), onClick = deck::next)
    val (icon, description) = when (deck.repeat) {
        Player.REPEAT_MODE_ALL -> Icons.Rounded.Repeat to R.string.repeat_queue
        Player.REPEAT_MODE_ONE -> Icons.Rounded.RepeatOne to R.string.repeat_song
        else -> Icons.Rounded.Repeat to R.string.repeat_off
    }
    SwitchButton(icon, stringResource(description), deck.repeat != Player.REPEAT_MODE_OFF, deck, deck::cycleRepeat)
}

@Composable
private fun EpisodeButtons(deck: Deck, playSize: Dp) = ButtonRow {
    SpeedButton(deck)
    RoundButton(Icons.Rounded.Replay10, stringResource(R.string.back_10), onClick = deck::back)
    PlayPause(deck, playSize)
    RoundButton(Icons.Rounded.Forward30, stringResource(R.string.forward_30), onClick = deck::forward)
    val isLast = deck.currentIndex == deck.queue.lastOrNull()?.index
    RoundButton(Icons.Rounded.SkipNext, stringResource(R.string.next_in_queue), enabled = !isLast, onClick = deck::next)
}

private val SPEEDS = listOf(0.8f, 1f, 1.1f, 1.2f, 1.3f, 1.5f, 1.75f, 2f)

@Composable
private fun SpeedButton(deck: Deck) {
    val decks = LocalPlaying.current.decks
    val color = if (deck.speed != 1f) colorsOf(deck).main else LocalContentColor.current
    var choosing by remember { mutableStateOf(false) }
    Box {
        val spoken = Modifier.described(stringResource(R.string.speed, speedLabel(deck.speed)))
        TextAction(speedLabel(deck.speed), spoken, color = color) { choosing = true }
        AppMenu(expanded = choosing, onDismiss = { choosing = false }) {
            SPEEDS.forEach { speed ->
                MenuOption(speedLabel(speed), isChosen = speed == deck.speed) {
                    choosing = false
                    decks.changeSpeed(deck, speed)
                }
            }
        }
    }
}

private fun speedLabel(speed: Float) = "%.2f".format(speed).trimEnd('0').trimEnd(',', '.') + "×"
