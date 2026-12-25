package com.dadplayer.podcasts

import com.dadplayer.library.ROWS_PER_QUERY
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/** With less than this left, an episode counts as finished: only the credits remain. */
private const val CREDITS_MS = 30_000L

/** Replaying a finished episode for less than this doesn't mark it as unfinished. */
private const val BRIEF_REPLAY_MS = 30_000L

/** How far each episode has been played. Cached in memory because the players need it the moment playback starts. */
class Progress(private val dao: PodcastDao, private val scope: CoroutineScope) {
    private val marks = ConcurrentHashMap<Long, Mark>()
    private val loaded = scope.async(Dispatchers.IO) { dao.marks().forEach { marks.putIfAbsent(it.id, it) } }

    /** Where playback stopped, or the beginning if it was finished. */
    fun startPosition(id: Long) = marks[id]?.takeIf { !it.played }?.positionMs ?: 0

    fun report(id: Long, positionMs: Long, durationMs: Long, finished: Boolean) {
        val old = marks[id]
        val duration = durationMs.takeIf { it > 0 } ?: old?.durationMs ?: 0
        val onlyCreditsLeft = duration > 0 && positionMs > 0 && duration - positionMs < CREDITS_MS
        val played = finished || onlyCreditsLeft
        val isUnchanged = old != null && old.played == played && old.positionMs == positionMs
        val isBriefReplay = old?.played == true && !played && positionMs < BRIEF_REPLAY_MS
        if (isUnchanged || isBriefReplay) return
        set(listOf(Mark(id, if (played) 0 else positionMs, duration, played, System.currentTimeMillis())))
    }

    fun mark(row: EpisodeRow, played: Boolean) = markAll(listOf(row), played)

    /** Marks episodes as played or unplayed. In both cases they start from the beginning next time. */
    fun markAll(rows: List<EpisodeRow>, played: Boolean) =
        set(rows.map { Mark(it.id, positionMs = 0, it.heardMs, played, System.currentTimeMillis()) })

    /** Adds the progress of a backup. On conflict, the most recent wins. */
    suspend fun merge(others: List<Mark>) {
        loaded.await()
        set(others.filter { other -> marks[other.id].let { it == null || it.at < other.at } })
    }

    private fun set(new: List<Mark>) {
        new.forEach { marks[it.id] = it }
        scope.launch(Dispatchers.IO) { new.chunked(ROWS_PER_QUERY).forEach { dao.putMarks(it) } }
    }
}
