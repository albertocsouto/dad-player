package com.dadplayer.playback

import com.dadplayer.podcasts.EpisodeSource
import org.junit.Assert.assertEquals
import org.junit.Test

class EpisodeTrackerTest {
    private val reports = mutableListOf<String>()

    private val episodes = object : EpisodeSource {
        override fun startPosition(id: Long) = 5_000L

        override fun reportProgress(id: Long, positionMs: Long, durationMs: Long, finished: Boolean) {
            reports += "$id at $positionMs" + if (finished) ", finished" else ""
        }

        override fun localFile(id: Long): String? = null
    }

    private val tracker = EpisodeTracker(episodes)

    @Test fun onlyEpisodesResume() {
        assertEquals(5_000L, tracker.startPosition(EPISODE))
        assertEquals(0L, tracker.startPosition(SONG))
    }

    @Test fun reportsOnlyAfterMoving() {
        tracker.report(EPISODE, 10, DURATION)
        tracker.report(EPISODE, 10, DURATION)
        tracker.report(EPISODE, 20, DURATION)
        assertEquals(listOf("-1 at 10", "-1 at 20"), reports)
    }

    @Test fun aRestoredPositionIsNotProgress() {
        tracker.restoredAt(EPISODE, 10)
        tracker.report(EPISODE, 10, DURATION)
        assertEquals(emptyList<String>(), reports)
    }

    @Test fun songsAreNeverReported() {
        tracker.report(SONG, 10, DURATION)
        tracker.reportFinished(SONG, 10, DURATION)
        tracker.report(null, 10, DURATION)
        assertEquals(emptyList<String>(), reports)
    }

    @Test fun reportsTheEnd() {
        tracker.reportFinished(EPISODE, DURATION, DURATION)
        assertEquals(listOf("-1 at $DURATION, finished"), reports)
    }

    private companion object {
        const val EPISODE = -1L
        const val SONG = 1L
        const val DURATION = 60_000L
    }
}
