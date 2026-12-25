package com.dadplayer.playback

import com.dadplayer.podcasts.EpisodeSource
import com.dadplayer.podcasts.isEpisode

/**
 * Reports how far a player gets in each episode.
 *
 * Both players share the progress of an episode, so a player only reports it after moving in it. Otherwise, one that is paused
 * could undo what the other has played since, or a "mark as played".
 */
internal class EpisodeTracker(private val episodes: EpisodeSource) {
    private data class Place(val id: Long?, val positionMs: Long)

    private var lastReported: Place? = null

    /** Where to start [id]: where it was left if it's an episode, or the beginning if it's a song. */
    fun startPosition(id: Long) = if (isEpisode(id)) episodes.startPosition(id) else 0L

    /** Sets the position restored at start, which isn't progress. */
    fun restoredAt(id: Long, positionMs: Long) {
        lastReported = Place(id, positionMs)
    }

    fun report(id: Long?, positionMs: Long, durationMs: Long) {
        val place = Place(id, positionMs)
        if (id == null || !isEpisode(id) || place == lastReported) return
        lastReported = place
        episodes.reportProgress(id, positionMs, durationMs, finished = false)
    }

    fun reportFinished(id: Long?, positionMs: Long, durationMs: Long) {
        if (id != null && isEpisode(id)) episodes.reportProgress(id, positionMs, durationMs, finished = true)
    }
}
