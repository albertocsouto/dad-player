package com.dadplayer.playback

import androidx.media3.exoplayer.ExoPlayer
import com.dadplayer.library.Track
import com.dadplayer.testing.AppTest
import com.dadplayer.testing.FakeStorage
import com.dadplayer.testing.FakeWeb
import com.dadplayer.testing.silence
import org.junit.After
import org.junit.Before
import org.robolectric.util.ReflectionHelpers

private const val SMALL_STEP_MS = 100L

/** What the tests of the players share. */
abstract class PlaybackTest : AppTest() {
    val storage = FakeStorage.plug()
    private val restoredDecks = lazy {
        app.decks.also { waitUntil("the players are restored") { ReflectionHelpers.getField(it, "isRestored") } }.also { advance(0) }
    }
    val decks by restoredDecks
    val speaker get() = decks.speaker
    val headphones get() = decks.headphones

    /** The log outlives the app of each test. */
    @Before fun startWithAnEmptyLog() {
        PlaybackLog.clear()
    }

    /** A player that goes on would report to the main thread of the next test. */
    @After fun releaseThePlayers() {
        if (restoredDecks.isInitialized()) decks.all.forEach(Deck::release)
    }

    val log get() = PlaybackLog.lines.value.map { it.substringAfter("  ") }

    fun waitForLog(text: String) = waitUntil("the log says \"$text\"") { log.any { text in it } }

    /** Songs that are in the library, with ids from [first]. */
    fun songs(count: Int, seconds: Int = 5, first: Long = 1): List<Track> = (first until first + count).map { id ->
        Track(id, "Song $id", "Band", album = "Album", durationMs = seconds * 1000L, uri = storage.put("$id.wav", silence(seconds)).toString())
    }.also(::addToLibrary)

    fun brokenSong(id: Long): Track = Track(id, "Broken $id", uri = storage.put("$id.wav", ByteArray(9)).toString()).also { addToLibrary(listOf(it)) }

    /** The players drop the songs that aren't in the library. */
    private fun addToLibrary(songs: List<Track>) {
        await { app.db.tracks().upsert(songs) }
        waitFor(app.library.index) { index -> songs.all { index.track(it.id) != null } }
    }

    /** An episode played from the internet. */
    fun episode(id: Long, seconds: Int = 60): Track {
        val address = "https://audio.example/${-id}.wav"
        FakeWeb.publish(address, silence(seconds))
        return Track(id, "Episode ${-id}", "Show", durationMs = seconds * 1000L, uri = address)
    }

    fun Deck.waitToPlay(id: Long? = null) = waitUntil("$title plays ${id ?: ""}") { isPlaying && (id == null || current == id) }
    fun Deck.waitToStop() = waitUntil("$title stops") { !isPlayingOrLoading }

    /** Lets [ms] go by in small steps, because ExoPlayer gives up when the clock jumps and the sound doesn't. */
    fun letItPlay(ms: Long, afterEachStep: () -> Unit = {}) = repeat((ms / SMALL_STEP_MS).toInt()) {
        advance(SMALL_STEP_MS)
        afterEachStep()
        Thread.sleep(1)
    }

    fun Deck.keepPlaying(ms: Long) = letItPlay(ms) { waitToPlay() }

    val Deck.ids get() = queue.map { it.trackId }

    /** How loud the player really sounds, from 0 to 1. */
    val Deck.loudness get() = ReflectionHelpers.getField<ExoPlayer>(this, "exo").volume

    fun connectHeadphones() {
        decks
        phone.connect()
        phone.soundGoesTo(phone.headphones)
    }
}
