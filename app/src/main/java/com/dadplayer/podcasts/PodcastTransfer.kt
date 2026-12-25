package com.dadplayer.podcasts

import com.dadplayer.library.ROWS_PER_QUERY
import kotlinx.serialization.Serializable

/** The podcasts and what the user has heard of them. */
@Serializable
data class PodcastLibrary(val podcasts: List<Podcast>, val episodes: List<Episode> = emptyList(), val marks: List<Mark> = emptyList())

data class ImportSummary(val podcasts: Int, val known: Int, val heard: Int)

/**
 * Takes the podcasts to another phone. Downloads and the user's own audio stay, because another phone can't open those files.
 * The notes of the episodes come back with the first refresh.
 */
class PodcastTransfer(private val dao: PodcastDao, private val progress: Progress) {
    suspend fun export(): PodcastLibrary {
        val podcasts = dao.all().filterNot { it.own }.map { it.copy(etag = "", modified = "", refreshed = 0, problem = "") }
        val ids = podcasts.mapTo(HashSet()) { it.id }
        return PodcastLibrary(podcasts, dao.allEpisodes().filter { it.podcast in ids }, dao.marks())
    }

    /** Follows the podcasts that are new here. What's already here stays, except for older progress. */
    suspend fun import(library: PodcastLibrary): ImportSummary {
        val followed = dao.all().mapTo(HashSet()) { it.id }
        val (known, new) = library.podcasts.partition { it.id in followed }
        library.episodes.chunked(ROWS_PER_QUERY).forEach { dao.addEpisodes(it) }
        progress.merge(library.marks)
        dao.put(new)
        return ImportSummary(new.size, known.size, library.marks.size)
    }
}
