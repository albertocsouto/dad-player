package com.dadplayer.ui

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.saveable.SaverScope
import androidx.lifecycle.SavedStateHandle
import com.dadplayer.library.Sort
import com.dadplayer.playback.PlaybackTest
import com.dadplayer.podcasts.Category
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private object EverythingCanBeSaved : SaverScope {
    override fun canBeSaved(value: Any) = true
}

class InterfaceStateTest : PlaybackTest() {
    private val prefs = app.getSharedPreferences("ui", Context.MODE_PRIVATE)

    @Test fun theHomePageIsRemembered() {
        val home = HomeState(prefs)
        assertEquals(HomeTab.MUSIC to MusicView.ALBUMS, home.tab to home.music)
        home.choose(HomeTab.PODCASTS)
        home.choose(MusicView.SONGS)
        val next = HomeState(prefs)
        assertEquals(HomeTab.PODCASTS to MusicView.SONGS, next.tab to next.music)
    }

    @Test fun pickingTheSameOrderAgainReversesIt() {
        val sort = SortState(prefs, "albums")
        assertEquals(Order(Sort.TITLE, reversed = false), sort.order)
        sort.pick(Sort.TITLE)
        assertEquals(Order(Sort.TITLE, reversed = true), sort.order)
        assertEquals(sort.order, SortState(prefs, "albums").order)
        sort.pick(Sort.YEAR)
        assertEquals(Order(Sort.YEAR, reversed = false), sort.order)
    }

    @Test fun albumsAreShownAsAGridOrAList() {
        AlbumView(prefs).toggle()
        assertTrue(AlbumView(prefs).list)
    }

    @Test fun thePodcastSearchIsRestored() {
        val saver = PodcastFinder.saver(app.podcastCountry)
        val saved = with(saver) { EverythingCanBeSaved.save(PodcastFinder(app.podcastCountry, "history", Category.ARTS)) }!!
        val restored = saver.restore(saved)!!
        assertEquals("history" to Category.ARTS, restored.text to restored.category)
    }

    @Test fun theOpenPagesAreRestored() {
        val nav = Nav(listOf(Screen.Home, Screen.AlbumPage("a")))
        val saved = with(Nav.Saver) { EverythingCanBeSaved.save(nav) }!!
        assertEquals(nav.stack.toList(), Nav.Saver.restore(saved)!!.stack.toList())
    }

    @Test fun theViewModelHoldsTheStateOfTheInterface() {
        val ui = AppViewModel(app, SavedStateHandle())
        ui.musicQuery = "light"
        ui.lastPlayer = "speaker"
        assertEquals(listOf("light", "speaker"), listOf(ui.musicQuery, ui.lastPlayer))
        assertEquals(Screen.Home, ui.nav.top)
        assertEquals("", ui.podcastFinder.text)
        assertFalse(ui.addressForm.isOpen)
        assertNull(ui.follower.result)
        assertEquals(HomeTab.MUSIC, ui.home.tab)
    }

    private val snackbar = SnackbarHostState()
    private val messages = CoroutineScope(Dispatchers.Main + Job())
    private val playing by lazy { Playing(decks, app.resources, snackbar, messages) }
    private fun waitForMessage(text: String) = waitUntil("it says \"$text\"") { snackbar.currentSnackbarData?.visuals?.message == text }

    @Test fun saysWhatIsNotObviousOnScreen() {
        val songs = songs(3, seconds = 60)
        playing.play(songs.take(1))
        assertEquals(speaker, playing.target)
        assertNull(snackbar.currentSnackbarData)
        playing.playNext(songs.drop(1))
        waitForMessage("2 songs playing next on Speaker")
        playing.enqueue(songs.take(1))
        waitForMessage("Added to queue: Speaker")
        playing.play(songs, deck = playing.other)
        waitForMessage("Connect your Bluetooth headphones and press play")
        decks.choose(headphones)
        assertEquals(speaker, playing.other)
        playing.play(songs, deck = speaker)
        waitForMessage("Playing on Speaker")
        playing.shuffle(songs)
        waitUntil("they are shuffled") { headphones.shuffle }
        assertEquals(3, headphones.snapshot().second.size)
    }

    @Test fun anEpisodeKeepsTheOnesWaiting() {
        speaker.play(listOf(episode(-1), episode(-2)))
        playing.play(listOf(episode(-3)))
        assertEquals(listOf(-3L, -2L), speaker.snapshot().second)
    }
}
