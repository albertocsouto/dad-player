package com.dadplayer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HeadsetOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.dadplayer.R
import com.dadplayer.library.Track
import com.dadplayer.playback.Deck
import com.dadplayer.ui.design.BigAction
import com.dadplayer.ui.design.BigIconAction
import com.dadplayer.ui.design.ChoiceButtons
import com.dadplayer.ui.design.Measure
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.choiceColors
import com.dadplayer.ui.design.colorsOf

/** Chooses the active player, the one that plays what the user taps. */
@Composable
fun TargetSwitch(modifier: Modifier = Modifier) {
    val decks = LocalPlaying.current.decks
    ChoiceButtons(
        options = decks.all,
        chosen = decks.target,
        onChoose = decks::choose,
        modifier = modifier,
        colors = { deck -> colorsOf(deck).let { choiceColors(it.main, it.onMain) } },
        description = { deck ->
            val isChosen = deck == decks.target
            stringResource(if (isChosen) R.string.tap_plays_in_chosen else R.string.tap_plays_in, deck.title)
        },
        icon = { deck -> Icon(deckIcon(deck), contentDescription = null, modifier = Modifier.size(Measure.smallIcon)) },
        label = { deck -> deck.title },
    )
}

fun deckIcon(deck: Deck) = when {
    !deck.needsHeadphones -> Icons.Rounded.Speaker
    deck.blocked -> Icons.Rounded.HeadsetOff
    else -> Icons.Rounded.Headphones
}

/** Plays or shuffles [tracks] in the active player. */
@Composable
fun PlayButtons(tracks: List<Track>, modifier: Modifier = Modifier) {
    val playing = LocalPlaying.current
    val own = colorsOf(playing.target)
    val name = playing.target.title
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.small)) {
        BigAction(stringResource(R.string.play_in, name), Icons.Rounded.PlayArrow, own.main, own.onMain, Modifier.weight(1f)) {
            playing.play(tracks)
        }
        BigIconAction(Icons.Rounded.Shuffle, stringResource(R.string.shuffle_in, name), own.container, own.onContainer) {
            playing.shuffle(tracks)
        }
    }
}
