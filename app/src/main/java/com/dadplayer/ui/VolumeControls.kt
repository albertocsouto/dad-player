@file:OptIn(ExperimentalMaterial3Api::class)

package com.dadplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.dadplayer.R
import com.dadplayer.playback.Deck
import com.dadplayer.ui.design.Action
import com.dadplayer.ui.design.AppDialog
import com.dadplayer.ui.design.AppSheet
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.IconAction
import com.dadplayer.ui.design.ItemTitle
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.PageTitle
import com.dadplayer.ui.design.Paragraph
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.TextAction
import com.dadplayer.ui.design.colorsOf
import com.dadplayer.ui.design.described
import com.dadplayer.ui.design.sideMargins
import com.dadplayer.ui.design.sliderColors
import java.text.NumberFormat

fun percent(level: Float): String = NumberFormat.getPercentInstance().format(level)

/**
 * A slider that ends at the player's limit, with a button at each end to move one step. With a [title], it also shows the value.
 * [muted] is the color of secondary text on its background.
 */
@Composable
fun VolumeControl(deck: Deck, title: String?, modifier: Modifier = Modifier, muted: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    val volumes = LocalPlaying.current.decks.volumes
    val c = colorsOf(deck)
    val top = if (deck.needsHeadphones) 1f else volumes.limit
    val enabled = !deck.blocked
    Column(modifier.fillMaxWidth()) {
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                Icon(deckIcon(deck), contentDescription = null, tint = c.main, modifier = Modifier.size(Measure.icon))
                ItemTitle(title, Modifier.weight(1f))
                if (enabled) Text(percent(deck.volume), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        key(top) {
            val level = if (enabled) deck.volume.coerceAtMost(top) else 0f
            val state = rememberSliderState(level, trackRange = 0f..top)
            var dragging by remember { mutableStateOf(false) }
            LaunchedEffect(level, dragging) { if (!dragging) state.value = level }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconAction(Icons.AutoMirrored.Rounded.VolumeDown, stringResource(R.string.volume_down, deck.title), enabled = enabled) {
                    volumes.step(deck, up = false)
                }
                Slider(
                    state = state,
                    onValueChange = {
                        dragging = true
                        state.value = it
                        volumes.change(deck, it)
                    },
                    onValueChangeFinished = { dragging = false },
                    enabled = enabled,
                    colors = sliderColors(c.main),
                    modifier = Modifier.weight(1f).described(stringResource(R.string.volume_of, deck.title), percent(deck.volume)),
                )
                IconAction(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.volume_up, deck.title), enabled = enabled) {
                    volumes.step(deck, up = true)
                }
            }
        }
        if (!enabled) Details(stringResource(R.string.volume_needs_headphones), color = muted)
    }
}

@Composable
fun LimitButton(modifier: Modifier = Modifier) {
    val decks = LocalPlaying.current.decks
    var changing by remember { mutableStateOf(false) }
    val limit = decks.volumes.limit
    val label = if (limit < 1f) stringResource(R.string.limit_set, percent(limit)) else stringResource(R.string.limit_add)
    TextAction(label, modifier, icon = Icons.Rounded.Lock, color = colorsOf(decks.speaker).main) { changing = true }
    if (changing) VolumeLimitDialog(limit, decks.volumes::changeLimit) { changing = false }
}

@Composable
fun VolumeSheet(onDismiss: () -> Unit) {
    val decks = LocalPlaying.current.decks
    AppSheet(stringResource(R.string.volume), onDismiss, skipPartiallyExpanded = true) {
        Column(Modifier.sideMargins(), verticalArrangement = Arrangement.spacedBy(Space.large)) {
            Column {
                VolumeControl(decks.speaker, decks.speaker.title)
                LimitButton()
            }
            HorizontalDivider()
            VolumeControl(decks.headphones, decks.headphones.title)
            Details(stringResource(if (decks.volumes.areSeparate) R.string.volume_keys_separate else R.string.volume_keys_together))
        }
    }
}

private val LIMITS = 0.05f..1f
private const val ALMOST_ALL = 0.995f

@Composable
fun VolumeLimitDialog(current: Float, onSet: (Float) -> Unit, onDismiss: () -> Unit) {
    val state = rememberSliderState(current, trackRange = LIMITS)
    val save = Action(stringResource(R.string.save)) {
        onSet(state.value)
        onDismiss()
    }
    AppDialog(stringResource(R.string.limit_title), onDismiss, icon = Icons.Rounded.Lock, confirm = save) {
        Paragraph(stringResource(R.string.limit_text))
        PageTitle(
            if (state.value > ALMOST_ALL) stringResource(R.string.limit_none) else percent(state.value),
            Modifier.padding(top = Space.small).align(Alignment.CenterHorizontally),
        )
        Slider(
            state = state,
            onValueChange = { state.value = it },
            colors = sliderColors(colorsOf(LocalPlaying.current.decks.speaker).main),
            modifier = Modifier.described(stringResource(R.string.limit), percent(state.value)),
        )
    }
}
