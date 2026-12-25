package com.dadplayer.podcasts

import com.dadplayer.testing.AppTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE

class ProgressTest : AppTest() {
    private val progress = app.podcasts.progress

    private fun listen(to: Long, duration: Long = HOUR, finished: Boolean = false) = progress.report(-1, to, duration, finished)
    private val start get() = progress.startPosition(-1)

    @Test fun resumesWhereItStopped() {
        assertEquals(0, start)
        listen(5 * MINUTE)
        listen(5 * MINUTE)
        assertEquals(5 * MINUTE, start)
    }

    @Test fun startsAgainOnceFinished() {
        listen(5 * MINUTE)
        listen(HOUR - 20_000)
        assertEquals("only the credits were left", 0, start)
        listen(10_000)
        assertEquals("a brief replay doesn't count", 0, start)
        listen(2 * MINUTE)
        assertEquals(2 * MINUTE, start)
        listen(0, finished = true)
        assertEquals(0, start)
    }

    @Test fun remembersTheDurationWhenItIsNotKnownYet() {
        listen(MINUTE)
        listen(HOUR - 10_000, duration = 0)
        assertEquals(0, start)
        progress.report(-2, MINUTE, durationMs = 0, finished = false)
        assertEquals(MINUTE, progress.startPosition(-2))
    }

    @Test fun theUserMarksEpisodes() {
        val episode = Episode(-1, podcast = 1, "Talk", "https://a.example/1.mp3", image = "", published = 0, durationMs = HOUR, size = 0)
        val row = EpisodeRow(episode, "Show", "", positionMs = MINUTE, heardMs = 0, played = false, job = null, path = null)
        assertTrue(row.started)
        assertEquals(HOUR, row.durationMs)
        assertFalse(row.video)
        assertTrue(row.copy(episode = episode.copy(url = "https://www.youtube.com/watch?v=1")).video)
        listen(5 * MINUTE)
        progress.mark(row, played = true)
        assertEquals(0, start)
        progress.mark(row, played = false)
        listen(MINUTE / 6)
        assertEquals("it isn't a replay any more", MINUTE / 6, start)
    }

    private fun mark(id: Long, position: Long, at: Long) = Mark(id, position, HOUR, played = false, at)

    @Test fun theMostRecentWinsWhenMerging() {
        await { progress.merge(listOf(mark(-1, MINUTE, at = 10), mark(-2, MINUTE, at = 10))) }
        await { progress.merge(listOf(mark(-1, 2 * MINUTE, at = 5), mark(-2, 2 * MINUTE, at = 20))) }
        assertEquals(MINUTE, progress.startPosition(-1))
        assertEquals(2 * MINUTE, progress.startPosition(-2))
    }
}
