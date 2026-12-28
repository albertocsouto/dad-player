package com.dadplayer.playback

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.core.content.edit
import com.dadplayer.library.DeckState
import com.dadplayer.testing.FakeWeb
import com.dadplayer.testing.feed
import java.time.Duration
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock

private const val MINUTE_MS = 60_000L

class DecksTest : PlaybackTest() {
    private val prefs = app.getSharedPreferences("decks", Context.MODE_PRIVATE)

    private fun playBoth() {
        connectHeadphones()
        val songs = songs(4, seconds = 120)
        speaker.play(songs.take(2))
        headphones.play(songs.drop(2))
        speaker.waitToPlay(1)
        headphones.waitToPlay(3)
    }

    private fun waitForPauses(vararg paused: Deck) = waitUntil("only ${paused.map { it.title }} pause") { decks.all.all { it.isPlaying == (it !in paused) } }

    @Test fun eachPlayerSoundsOnItsOwnOutput() {
        playBoth()
        assertEquals(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, speaker.device!!.type)
        assertEquals(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, headphones.device!!.type)
        waitUntil("the route is known") { headphones.routed?.id == phone.headphones.id }
        assertEquals(1f, headphones.loudness)
    }

    @Test fun withoutHeadphonesTheirPlayerStaysPaused() {
        assertTrue(headphones.blocked)
        headphones.play(songs(1))
        advance(200)
        assertFalse(headphones.wantsToPlay)
        waitForLog("Headphones: can't play: its output isn't connected")
        connectHeadphones()
        assertFalse(headphones.blocked)
        assertFalse(headphones.wantsToPlay)
    }

    @Test fun disconnectingTheHeadphonesPausesOnlyTheirPlayer() {
        playBoth()
        phone.disconnect()
        assertEquals("not even one sample may reach the speaker", 0f, headphones.loudness)
        waitForPauses(headphones)
        waitForLog("Headphones: ⏸ pause (its output is missing)")
        phone.connect()
        advance(500)
        assertFalse("it doesn't resume by itself", headphones.wantsToPlay)
    }

    @Test fun pausesWhenAndroidWarnsThatTheHeadphonesAreGoing() {
        playBoth()
        app.sendBroadcast(Intent(AudioManager.ACTION_AUDIO_BECOMING_NOISY))
        waitForPauses(headphones)
        waitForLog("Headphones: ⏸ pause (headphones disconnected)")
    }

    @Test fun theHeadphonesPlayerIsMutedWhileAndroidSendsItToTheSpeaker() {
        playBoth()
        phone.soundGoesTo(phone.speaker)
        headphones.pause()
        headphones.resume()
        waitUntil("it's muted") { headphones.isPlaying && headphones.loudness == 0f }
        waitForLog("Headphones: plays on speaker, muted")
    }

    @Test fun aCallPausesBothAndOnlyTheHeadphonesResume() {
        playBoth()
        phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        phone.startCall()
        waitForPauses(speaker, headphones)
        assertTrue(decks.isWaitingToResume)
        speaker.resume()
        waitForLog("Speaker: can't play: there is a call")
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        advance(1_000)
        assertFalse("the focus comes back before the headphones' audio", headphones.wantsToPlay)
        phone.endCall()
        waitForPauses(speaker)
        assertFalse(decks.isWaitingToResume)
    }

    @Test fun anotherAppPausesOnlyTheHeadphones() {
        playBoth()
        phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertTrue(headphones.wantsToPlay)
        phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS)
        waitForPauses(headphones)
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        advance(500)
        assertFalse("it doesn't come back after another app's music", headphones.wantsToPlay)
    }

    private fun interruptTheHeadphones() {
        playBoth()
        speaker.pause()
        phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        headphones.waitToStop()
    }

    @Test fun theHeadphonesResumeAfterAShortInterruption() {
        interruptTheHeadphones()
        advance(4 * MINUTE_MS)
        assertTrue(decks.isWaitingToResume)
        assertTrue("or Android wouldn't tell when it ends", phone.isAppInFocusLine)
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        headphones.waitToPlay()
        waitForLog("Headphones: ▶ play (audio focus regained)")
    }

    @Test fun theSpeakerNeverResumesByItself() {
        speaker.play(songs(1, seconds = 120))
        speaker.waitToPlay()
        phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        speaker.waitToStop()
        assertFalse(decks.isWaitingToResume)
        waitForLog("Audio focus released: nothing is playing")
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        advance(1_000)
        assertFalse(speaker.wantsToPlay)
    }

    @Test fun aLongInterruptionDoesNotResume() {
        interruptTheHeadphones()
        advance(6 * MINUTE_MS)
        assertFalse(decks.isWaitingToResume)
        waitForLog("The interruption is too long")
        waitForLog("Audio focus released")
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        advance(1_000)
        assertFalse("nobody remembers it any more", headphones.wantsToPlay)
    }

    @Test fun anInterruptionThatLastsAllNightDoesNotResume() {
        interruptTheHeadphones()
        ShadowSystemClock.simulateDeepSleep(Duration.ofHours(8))
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        advance(1_000)
        assertFalse("the phone's timers stop while it sleeps", headphones.wantsToPlay)
        assertFalse(decks.isWaitingToResume)
        waitForLog("Audio focus released")
    }

    @Test fun theHeadphonesResumeAfterALongCall() {
        playBoth()
        phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        phone.startCall()
        waitForPauses(speaker, headphones)
        advance(12 * MINUTE_MS)
        ShadowSystemClock.simulateDeepSleep(Duration.ofHours(1))
        phone.endCall()
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        waitForPauses(speaker)
    }

    @Test fun theInterruptionCountsFromTheEndOfTheCall() {
        interruptTheHeadphones()
        phone.startCall()
        advance(4 * MINUTE_MS)
        phone.endCall()
        advance(4 * MINUTE_MS)
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        headphones.waitToPlay()
    }

    @Test fun theHeadphonesResumeAfterAnotherInterruptionAtTheEndOfACall() {
        interruptTheHeadphones()
        phone.startCall()
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        phone.endCall()
        advance(1_000)
        assertFalse("the other interruption goes on", headphones.wantsToPlay)
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        headphones.waitToPlay()
    }

    @Test fun anotherInterruptionAtTheEndOfACallStillPausesTheHeadphones() {
        interruptTheHeadphones()
        phone.startCall()
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        headphones.resume()
        phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        phone.endCall()
        advance(1_000)
        assertFalse("the end of the call isn't the end of the interruption", headphones.wantsToPlay)
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        headphones.waitToPlay()
    }

    @Test fun afterPlayingDuringAnInterruptionTheUserDecides() {
        interruptTheHeadphones()
        headphones.resume()
        headphones.waitToPlay()
        assertFalse(decks.isWaitingToResume)
        headphones.pause()
        headphones.waitToStop()
        waitForLog("Audio focus released: nothing is playing")
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        advance(1_000)
        assertFalse("the user had paused it", headphones.wantsToPlay)
    }

    @Test fun aPlayRefusedDuringACallDoesNotForgetWhatWasPlaying() {
        interruptTheHeadphones()
        phone.startCall()
        phone.denyFocus()
        headphones.resume()
        assertFalse("it can't play over a call", headphones.wantsToPlay)
        phone.endCall()
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        headphones.waitToPlay()
    }

    /** What can happen in the phone without the user touching the app. */
    private val outside = mapOf<String, () -> Unit>(
        "another app plays" to { phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS) },
        "another app interrupts" to { phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) },
        "a notification sounds" to { phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) },
        "the focus comes back" to { phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN) },
        "a call starts" to { phone.startCall() },
        "a call ends" to { phone.endCall() },
        "the headphones disconnect" to { phone.disconnect() },
        "the headphones connect" to { phone.connect() },
        "some minutes go by" to { advance(6 * MINUTE_MS) },
    )

    /** Plays both, with the headphones connected or not, and lets anything happen. [check] receives what has happened. */
    private fun afterAnything(prepare: () -> Unit = {}, check: (List<String>) -> Unit) {
        playBoth()
        val random = Random(1)
        repeat(60) {
            phone.endCall()
            phone.disconnect()
            if (random.nextBoolean()) phone.connect()
            decks.all.forEach(Deck::resume)
            prepare()
            val happened = mutableListOf<String>()
            repeat(5) {
                val (name, happen) = outside.entries.random(random)
                happened += name
                happen()
                check(happened)
            }
            decks.all.forEach(Deck::pause)
        }
        phone.endCall()
    }

    @Test fun nothingFromOutsidePlaysWhatTheUserPaused() {
        val interruptAndPause = {
            phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
            decks.all.forEach(Deck::resume)
            assertTrue("the user can play during an interruption", speaker.wantsToPlay)
            decks.all.forEach(Deck::pause)
        }
        afterAnything(interruptAndPause) { assertTrue("it played by itself after: $it", decks.all.none(Deck::wantsToPlay)) }
    }

    @Test fun onceTheSpeakerStopsOnlyTheUserPlaysIt() {
        var hasStopped = false
        afterAnything(prepare = { hasStopped = false }) {
            assertFalse("the speaker played by itself after: $it", hasStopped && speaker.wantsToPlay)
            hasStopped = !speaker.wantsToPlay
        }
    }

    private fun finishTheQueues() {
        for (deck in decks.all) {
            deck.retain { it == deck.current }
            deck.seekTo(deck.durationMs)
        }
        waitUntil("the queues end") { decks.all.none(Deck::wantsToPlay) }
    }

    @Test fun nothingFromOutsidePlaysWhatHasFinished() = afterAnything(::finishTheQueues) {
        assertTrue("it played by itself after: $it", decks.all.none(Deck::wantsToPlay))
    }

    @Test fun aFinishedQueueLeavesTheFocus() {
        speaker.play(songs(1, seconds = 1))
        speaker.waitToPlay()
        waitForLog("Speaker: ⏸ pause (end of the queue)")
        waitForLog("Audio focus released: nothing is playing")
        phone.connect()
        phone.disconnect()
        assertFalse("it would stop the other apps", phone.isAppInFocusLine)
    }

    @Test fun aCallDoesNotPlayAFinishedQueueAgain() {
        connectHeadphones()
        headphones.play(songs(1, seconds = 1))
        headphones.waitToPlay()
        headphones.waitToStop()
        phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        phone.startCall()
        phone.endCall()
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        advance(1_000)
        assertFalse(headphones.wantsToPlay)
    }

    @Test fun withoutTheFocusItDoesNotPlay() {
        for (answer in listOf(AudioManager.AUDIOFOCUS_REQUEST_FAILED, AudioManager.AUDIOFOCUS_REQUEST_DELAYED)) {
            phone.denyFocus(answer)
            speaker.play(songs(1))
            assertFalse(speaker.wantsToPlay)
        }
        waitForLog("Speaker: can't play: Android denies the audio focus")
    }

    @Test fun releasesTheFocusWhenNothingPlays() {
        speaker.play(songs(1, seconds = 120))
        speaker.waitToPlay()
        assertTrue("or other apps would play over it", phone.isAppInFocusLine)
        speaker.pause()
        waitForLog("Audio focus released: nothing is playing")
        assertFalse(phone.isAppInFocusLine)
    }

    @Test fun theLogTellsWhatHappensToTheFocus() {
        playBoth()
        phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS)
        waitForPauses(headphones)
        headphones.resume()
        val expected = listOf(
            "Audio focus requested: granted",
            "Another app plays over: Android lowers the volume",
            "Audio focus lost temporarily (call, assistant…)",
            "Audio focus regained",
            "Audio focus lost: another app is playing",
            "Audio focus requested: granted",
        )
        fun written() = log.filter { it.startsWith("Audio focus") || it.startsWith("Another app") }
        waitUntil("the log is complete") { written().size >= expected.size }
        assertEquals(expected, written())
    }

    @Test fun theSpeakerSharesTheFocusOnlyWithoutHeadphones() {
        speaker.play(songs(1, seconds = 120))
        speaker.waitToPlay()
        phone.connect()
        assertFalse("it would pause the other apps", phone.isAppInFocusLine)
        waitForLog("Speaker: plays beside other apps")
        phone.disconnect()
        waitForLog("Speaker: pauses when another app plays")
        assertTrue(phone.isAppInFocusLine)
        assertTrue(speaker.wantsToPlay)
    }

    @Test fun remembersTheChosenPlayerAndTheLastOneThatPlayed() {
        assertEquals(speaker, decks.target)
        assertEquals(headphones, decks.lastPlayed)
        decks.choose(headphones)
        decks.changeSpeed(headphones, 1.5f)
        speaker.play(songs(1))
        speaker.waitToPlay()
        assertEquals(speaker, decks.lastPlayed)
        assertEquals(listOf("headphones", "speaker"), listOf(TARGET_KEY, LAST_PLAYED_KEY).map { prefs.getString(it, "") })
        assertEquals(1.5f, prefs.getFloat(speedKey(HEADPHONES), 1f))
    }

    @Test fun savesTheQueuesAndRestoresThem() {
        val songs = songs(3, seconds = 120)
        FakeWeb.publish("https://show.example/feed", feed("Show", 1))
        assertNull(await { app.podcasts.add("https://show.example/feed") })
        val episode = waitFor(app.podcasts.latest) { it.isNotEmpty() }.single().track()
        speaker.play(songs)
        speaker.waitToPlay(1)
        speaker.jumpTo(1)
        speaker.append(listOf(episode))
        advance(1_100)
        waitUntil("it's saved") { await { app.db.decks().queue(SPEAKER) }.size == 4 }
        speaker.pause()
        val restarted = Decks(app, app.db, app.scope, app.podcasts)
        restarted.restoreNow()
        restarted.restoreNow()
        advance(100)
        assertEquals(listOf(1L, 2L, 3L, episode.id), restarted.speaker.ids)
        assertEquals(2L, restarted.speaker.current)
        assertFalse(restarted.speaker.wantsToPlay)
    }

    @Test fun aSongThatIsGoneIsNotRestored() {
        val songs = songs(2)
        await {
            app.db.decks().putState(DeckState(SPEAKER, index = 1, positionMs = 3_000, volume = 0.5f, shuffle = false, repeat = 0))
            app.db.decks().replaceQueue(SPEAKER, listOf(songs[0].id, 99, songs[1].id))
        }
        waitUntil("the queue is restored") { speaker.ids == listOf(1L, 2L) }
        assertEquals(0, speaker.positionMs)
        assertEquals(0, speaker.currentIndex)
    }

    @Test fun savesThePositionWhilePlaying() {
        val memory = ActivityManager.RunningAppProcessInfo()
        memory.importance = ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE
        shadowOf(app.getSystemService(ActivityManager::class.java)).setProcesses(listOf(memory))
        speaker.play(songs(1, seconds = 300))
        speaker.waitToPlay()
        speaker.keepPlaying(16_000)
        waitForLog("While playing, the app is")
        waitUntil("the position is saved") { (await { app.db.decks().state(SPEAKER) }?.positionMs ?: 0) > 0 }
        speaker.pause()
        advance(16_000)
        assertEquals(speaker, decks.byId(SPEAKER))
        assertEquals(headphones, decks.byId(HEADPHONES))
    }
}
