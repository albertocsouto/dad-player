package com.dadplayer.ui

import android.content.res.Resources
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.staticCompositionLocalOf
import com.dadplayer.R
import com.dadplayer.library.Track
import com.dadplayer.playback.Deck
import com.dadplayer.playback.Decks
import com.dadplayer.podcasts.isEpisode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

val LocalPlaying = staticCompositionLocalOf<Playing> { error("no Playing") }

/** The actions on tracks that rows and menus offer. Shows a message when the result isn't obvious on screen. */
class Playing(
    val decks: Decks,
    private val resources: Resources,
    private val snackbar: SnackbarHostState,
    private val scope: CoroutineScope,
) {
    val target get() = decks.target
    val other get() = if (decks.target == decks.speaker) decks.headphones else decks.speaker

    fun play(tracks: List<Track>, start: Int = 0, deck: Deck = target) {
        val one = tracks.singleOrNull()
        if (one != null && isEpisode(one.id)) deck.playEpisode(one) else deck.play(tracks, start)
        when {
            deck.blocked -> say(R.string.needs_headphones)
            deck != target -> say(R.string.playing_in, deck.title)
        }
    }

    fun shuffle(tracks: List<Track>, deck: Deck = target) {
        deck.shuffleAll(tracks)
        if (deck.blocked) say(R.string.needs_headphones)
    }

    fun playNext(tracks: List<Track>, deck: Deck = target) {
        deck.playNext(tracks)
        sayCount(R.plurals.will_play_next, tracks.size, deck.title)
    }

    fun enqueue(tracks: List<Track>, deck: Deck = target) {
        deck.enqueue(tracks)
        sayCount(R.plurals.added_to_queue, tracks.size, deck.title)
    }

    fun say(@StringRes message: Int, vararg details: Any) = say(resources.getString(message, *details))

    fun sayCount(@PluralsRes message: Int, count: Int, vararg details: Any) =
        say(resources.getQuantityString(message, count, count, *details))

    fun say(message: String) {
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }
}
