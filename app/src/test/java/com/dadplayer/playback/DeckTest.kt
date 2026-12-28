package com.dadplayer.playback

import androidx.media3.common.Player
import com.dadplayer.library.Track
import com.dadplayer.testing.FakeWeb
import com.dadplayer.testing.silence
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowAudioTrack

class DeckTest : PlaybackTest() {
    @Test fun playsTheQueueToTheEnd() {
        speaker.play(songs(2, seconds = 1))
        assertTrue(speaker.wantsToPlay)
        speaker.waitToPlay(2)
        assertEquals(1, speaker.currentIndex)
        assertEquals("Song 2", speaker.track!!.title)
        speaker.waitToStop()
        waitForLog("Speaker: ⏸ pause (end of the queue)")
        assertEquals(1_000, speaker.durationMs)
    }

    @Test fun startsWhereAsked() {
        val songs = songs(3)
        speaker.play(songs, start = 9)
        speaker.waitToPlay(3)
        speaker.play(emptyList())
        speaker.jumpTo(0)
        speaker.waitToPlay(1)
        assertTrue(speaker.hasNext)
        speaker.next()
        speaker.waitToPlay(2)
        speaker.previous()
        speaker.waitToPlay(1)
    }

    @Test fun pausesAndResumes() {
        speaker.play(songs(1, seconds = 300))
        speaker.waitToPlay()
        speaker.toggle()
        speaker.waitToStop()
        assertFalse(speaker.wantsToPlay)
        speaker.toggle()
        speaker.waitToPlay()
        speaker.seekTo(2_000)
        assertTrue(speaker.positionMs >= 2_000)
        assertTrue(speaker.seekCount > 0)
    }

    @Test fun editsTheQueue() {
        val songs = songs(5)
        speaker.playNext(songs.take(2))
        speaker.append(songs.subList(2, 3))
        speaker.playNext(songs.subList(3, 4))
        speaker.enqueue(songs.subList(4, 5))
        advance(100)
        assertEquals(listOf(1L, 4L, 2L, 3L, 5L), speaker.ids)
        speaker.remove(1)
        speaker.retain { it != 3L }
        advance(100)
        assertEquals(listOf(1L, 2L, 5L), speaker.ids)
    }

    @Test fun enqueuingInAnEmptyQueuePlays() {
        speaker.enqueue(songs(1))
        speaker.waitToPlay(1)
    }

    @Test fun shufflingKeepsTheCurrentSongFirst() {
        val songs = songs(9)
        speaker.play(songs.take(6), start = 3, shuffle = true)
        advance(100)
        assertEquals(4L, speaker.ids.first())
        assertEquals((1L..6L).toSet(), speaker.ids.toSet())
        speaker.playNext(songs.subList(6, 8))
        speaker.append(songs.subList(8, 9))
        advance(100)
        assertEquals("what is added next goes together", listOf(4L, 7L, 8L), speaker.ids.take(3))
        assertEquals(9L, speaker.ids.last())
        speaker.toggleShuffle()
        advance(100)
        assertEquals(listOf(1L, 2L, 3L, 4L, 7L, 8L, 5L, 6L, 9L), speaker.ids)
        speaker.toggleShuffle()
        advance(100)
        assertEquals(4L, speaker.ids.first())
        assertTrue(speaker.shuffle)
    }

    @Test fun shufflesAWholeList() {
        speaker.toggleShuffle()
        speaker.toggleShuffle()
        speaker.shuffleAll(songs(4))
        advance(100)
        assertTrue(speaker.shuffle)
        assertEquals(4, speaker.ids.size)
        speaker.shuffleAll(emptyList())
    }

    @Test fun cyclesTheRepeatModes() {
        val modes = List(3) {
            speaker.cycleRepeat()
            advance(10)
            speaker.repeat
        }
        assertEquals(listOf(Player.REPEAT_MODE_ALL, Player.REPEAT_MODE_ONE, Player.REPEAT_MODE_OFF), modes)
    }

    @Test fun anEpisodeResumesAndKeepsTheOnesWaiting() {
        val episodes = listOf(episode(-1), episode(-2), episode(-3))
        app.podcasts.reportProgress(-3, 20_000, 60_000, finished = false)
        speaker.cycleRepeat()
        speaker.play(episodes.take(2) + songs(1))
        speaker.playEpisode(episodes[2])
        speaker.waitToPlay(-3)
        assertTrue(speaker.isEpisode)
        assertTrue(speaker.positionMs >= 20_000)
        assertEquals(listOf(-3L, -2L), speaker.ids)
        assertEquals(Player.REPEAT_MODE_OFF, speaker.repeat)
        speaker.pause()
        speaker.playEpisode(episodes[2])
        speaker.waitToPlay(-3)
    }

    @Test fun leavingAnEpisodeSavesItsProgress() {
        speaker.play(listOf(episode(-1), episode(-2)))
        speaker.waitToPlay(-1)
        speaker.seekTo(25_000)
        speaker.next()
        speaker.waitToPlay(-2)
        assertTrue(app.podcasts.startPosition(-1) >= 25_000)
        speaker.jumpTo(0)
        speaker.waitToPlay(-1)
        assertTrue("it goes on where it was", speaker.positionMs >= 25_000)
    }

    @Test fun anEpisodeThatEndsCountsAsPlayed() {
        app.podcasts.reportProgress(-1, 1_000, 600_000, finished = false)
        app.podcasts.reportProgress(-2, 1_000, 600_000, finished = false)
        speaker.play(listOf(episode(-1, seconds = 2), episode(-2, seconds = 2)))
        speaker.waitToPlay(-2)
        assertEquals(0, app.podcasts.startPosition(-1))
        speaker.waitToStop()
        assertEquals(0, app.podcasts.startPosition(-2))
    }

    @Test fun theSpeedIsOnlyForEpisodes() {
        speaker.play(listOf(episode(-1)) + songs(1))
        speaker.changeSpeed(1.5f)
        assertEquals(1.5f, speaker.currentSpeed)
        speaker.next()
        speaker.waitToPlay(1)
        assertEquals(1f, speaker.currentSpeed)
        assertEquals(1.5f, speaker.speed)
    }

    @Test fun theButtonsSkipWithinAnEpisode() {
        speaker.play(listOf(episode(-1), episode(-2)))
        speaker.waitToPlay(-1)
        speaker.onNextButton()
        assertTrue(speaker.positionMs >= FORWARD_MS)
        speaker.onPreviousButton()
        assertTrue(speaker.positionMs in 20_000 until FORWARD_MS)
        speaker.forward()
        speaker.forward()
        speaker.waitToPlay(-2)
        speaker.play(songs(2))
        speaker.waitToPlay(1)
        speaker.onNextButton()
        speaker.waitToPlay(2)
        speaker.onPreviousButton()
        speaker.waitToPlay(1)
    }

    @Test fun skipsBrokenSongs() {
        speaker.play(listOf(brokenSong(8)) + songs(1))
        speaker.waitToPlay(1)
        assertEquals(listOf(1L), speaker.ids)
        speaker.play(listOf(brokenSong(9)))
        waitUntil("the queue is empty") { speaker.isEmpty }
    }

    @Test fun anEpisodeWithoutConnectionStaysInTheQueue() {
        val lost = Track(-1, "Lost", uri = "https://audio.example/lost.mp3")
        speaker.play(listOf(lost))
        waitUntil("it gives up") { speaker.problem != null }
        assertEquals("It can't be loaded. Check your connection.", speaker.problem)
        assertEquals(listOf(-1L), speaker.ids)
        FakeWeb.publish(lost.uri, code = 500)
        speaker.resume()
        waitUntil("the server fails") { speaker.problem?.contains("server") == true }
        FakeWeb.publish(lost.uri, silence(5))
        speaker.resume()
        speaker.waitToPlay(-1)
        assertNull(speaker.problem)
    }

    private val errors get() = log.count { it.startsWith("Speaker: ERROR") }

    @Test fun afterPlayingForAWhileItTriesAgainBeforeGivingUp() {
        val unstable = Track(-2, "Unstable", uri = "https://audio.example/unstable.mp3")
        FakeWeb.fail(unstable.uri, IOException("cut"))
        speaker.play(listOf(episode(-1), unstable))
        speaker.keepPlaying(31_000)
        speaker.next()
        waitUntil("it gives up") { speaker.problem != null }
        waitUntil("it has failed twice") { errors == 2 }
        speaker.resume()
        waitUntil("it gives up at the first error") { errors == 3 && !speaker.wantsToPlay }
    }

    @Test fun aBrokenFileOfTheUserIsExplained() {
        val broken = Track(-1, "Broken", uri = storage.put("broken.mp3", ByteArray(9)).toString())
        speaker.play(listOf(broken, episode(-2)))
        speaker.waitToPlay(-2)
        speaker.play(listOf(broken))
        waitUntil("it gives up") { speaker.problem != null }
        assertEquals(listOf(-1L), speaker.ids)
    }

    @Test fun theTimerFadesTheSoundAndPauses() {
        speaker.play(listOf(episode(-1, seconds = 300)))
        speaker.waitToPlay()
        speaker.startTimer(minutes = 1)
        assertNotNull(speaker.timer!!.at)
        speaker.keepPlaying(40_000)
        assertEquals(1f, speaker.loudness)
        speaker.keepPlaying(14_000)
        assertTrue(speaker.loudness < 0.5f)
        speaker.waitToStop()
        assertNull(speaker.timer)
        assertFalse(speaker.wantsToPlay)
        assertEquals(1f, speaker.loudness)
        waitForLog("Speaker: ⏸ pause (sleep timer)")
    }

    @Test fun theTimerCanWaitForTheEndOfTheSong() {
        speaker.play(songs(2, seconds = 1))
        speaker.startTimer(minutes = null)
        assertNull(speaker.timer!!.at)
        speaker.waitToStop()
        waitForLog("sleep timer: end of the track")
        waitUntil("the timer is over") { speaker.timer == null }
        speaker.startTimer(minutes = 5)
        speaker.cancelTimer()
        assertNull(speaker.timer)
    }

    @Test fun anAudioTrackMayBeReleasedWhileItIsSilenced() {
        speaker.play(songs(1, seconds = 60))
        speaker.waitToPlay()
        speaker.setSilenced(true)
        ShadowAudioTrack.enableIllegalStateOnPlay(true)
        try {
            speaker.setSilenced(false)
            waitForLog("Speaker: its audio track was released while silencing it")
        } finally {
            ShadowAudioTrack.enableIllegalStateOnPlay(false)
        }
    }

    @Test fun restoresAQueueWithoutPlaying() {
        val songs = songs(3)
        speaker.restore(emptyList(), 0, 0, shuffle = false, Player.REPEAT_MODE_OFF)
        speaker.restore(songs, index = 1, positionMs = 2_000, shuffle = true, Player.REPEAT_MODE_ALL)
        speaker.restore(songs, index = 2, positionMs = 0, shuffle = false, Player.REPEAT_MODE_OFF)
        advance(100)
        val (state, queue) = speaker.snapshot()
        assertEquals(listOf(1, 2_000L, true, Player.REPEAT_MODE_ALL), state.run { listOf(index, positionMs, shuffle, repeat) })
        assertEquals(listOf(1L, 2L, 3L), queue)
        assertTrue(speaker.isIdle)
        assertEquals("Song 2", speaker.metadata!!.title)
    }
}
