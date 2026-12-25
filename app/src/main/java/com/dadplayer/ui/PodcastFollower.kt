package com.dadplayer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.dadplayer.podcasts.DirectoryPodcast
import com.dadplayer.podcasts.Feeds
import com.dadplayer.podcasts.PodcastRow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

enum class FollowStatus { NO, IN_PROGRESS, YES }

/** The result of following a podcast. [problem] is null if it succeeded. */
data class FollowResult(val title: String, val problem: String?)

/**
 * Follows the podcasts found in the directory.
 *
 * @param add follows the podcast at an address, and returns why it failed, or null.
 */
class PodcastFollower(private val add: suspend (String) -> String?, private val scope: CoroutineScope) {
    private var inProgress by mutableStateOf(emptySet<String>())

    /** The last result, until [consumeResult] is called. */
    var result by mutableStateOf<FollowResult?>(null)
        private set

    fun statusOf(podcast: DirectoryPodcast, followed: List<PodcastRow>) = when {
        podcast.feed in inProgress -> FollowStatus.IN_PROGRESS
        followed.idOf(podcast) != null -> FollowStatus.YES
        else -> FollowStatus.NO
    }

    fun follow(podcast: DirectoryPodcast) {
        inProgress = inProgress + podcast.feed
        scope.launch {
            val problem = add(podcast.feed)
            inProgress = inProgress - podcast.feed
            result = FollowResult(podcast.title, problem)
        }
    }

    fun consumeResult() {
        result = null
    }
}

/** Also compares titles, because the podcast may have been imported with another of its addresses. */
fun List<PodcastRow>.idOf(podcast: DirectoryPodcast): Long? = map { it.podcast }.firstOrNull {
    val hasSameNames = it.title == podcast.title && it.author == podcast.author
    hasSameNames || it.id == Feeds.podcastId(podcast.feed)
}?.id
