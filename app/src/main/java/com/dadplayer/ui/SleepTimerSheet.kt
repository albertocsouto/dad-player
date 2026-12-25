@file:OptIn(ExperimentalMaterial3Api::class)

package com.dadplayer.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.dadplayer.R
import com.dadplayer.playback.Deck
import com.dadplayer.ui.design.AppSheet
import com.dadplayer.ui.design.Details
import com.dadplayer.ui.design.IconAction
import com.dadplayer.ui.design.SecondaryAction
import com.dadplayer.ui.design.SoftAction
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.TextAction
import com.dadplayer.ui.design.colorsOf
import com.dadplayer.ui.design.described
import com.dadplayer.ui.design.sideMargins
import kotlinx.coroutines.delay

@Composable
fun TimerButton(deck: Deck) {
    var choosing by remember { mutableStateOf(false) }
    val timer = deck.timer
    val timeLeft by produceState("", timer) {
        while (timer?.at != null) {
            val left = (timer.at - SystemClock.elapsedRealtime()).coerceAtLeast(0)
            value = time(left + 999)
            delay(500)
        }
    }
    if (choosing) TimerSheet(deck) { choosing = false }
    if (timer == null) {
        IconAction(Icons.Rounded.Bedtime, stringResource(R.string.timer_of, deck.title)) { choosing = true }
        return
    }
    val label = if (timer.at == null) stringResource(R.string.timer_at_end) else timeLeft
    val own = colorsOf(deck)
    Surface(
        onClick = { choosing = true },
        shape = CircleShape,
        color = own.container,
        contentColor = own.main,
        modifier = Modifier.described(stringResource(R.string.timer_state, deck.title, label)),
    ) { Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, modifier = Modifier.padding(Space.small)) }
}

private val MINUTES = listOf(5, 10, 15, 20, 30, 45, 60, 90)

private const val MINUTES_IN_A_ROW = 4

@Composable
private fun TimerSheet(deck: Deck, onDismiss: () -> Unit) {
    AppSheet(stringResource(R.string.timer_of, deck.title), onDismiss, skipPartiallyExpanded = true) {
        fun sleepIn(minutes: Int?) {
            deck.startTimer(minutes)
            close()
        }
        Column(Modifier.sideMargins(), verticalArrangement = Arrangement.spacedBy(Space.medium)) {
            Details(stringResource(R.string.timer_text))
            val whenItEnds = if (deck.isEpisode) R.string.timer_end_of_episode else R.string.timer_end_of_song
            SoftAction(stringResource(whenItEnds), Modifier.fillMaxWidth()) { sleepIn(null) }
            MINUTES.chunked(MINUTES_IN_A_ROW).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(Space.small)) {
                    row.forEach { minutes ->
                        SecondaryAction(stringResource(R.string.minutes, minutes), Modifier.weight(1f), isTight = true) { sleepIn(minutes) }
                    }
                }
            }
            if (deck.timer != null) {
                TextAction(stringResource(R.string.timer_remove), color = MaterialTheme.colorScheme.error) {
                    deck.cancelTimer()
                    close()
                }
            }
        }
    }
}
