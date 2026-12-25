package com.dadplayer.ui

import com.dadplayer.podcasts.DirectoryPodcast
import com.dadplayer.podcasts.Feeds
import com.dadplayer.podcasts.Podcast
import com.dadplayer.podcasts.PodcastRow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PodcastFollowerTest {
    private val response = CompletableDeferred<String?>()
    private val follower = PodcastFollower(add = { response.await() }, scope = CoroutineScope(Dispatchers.Unconfined))
    private val found = DirectoryPodcast("Small Histories", "Ines Calder", "https://a.es/feed", "", "History", 10, 0)

    private fun followed(url: String, title: String, author: String = "") = listOf(PodcastRow(Podcast(Feeds.podcastId(url), url, title, author), fresh = 0, latest = 0))

    @Test fun recognisesFollowedPodcasts() {
        val renamed = followed("http://a.es/feed/", "My name for it")
        val fromAnotherAddress = followed("https://b.es/other", "Small Histories", "Ines Calder")
        val different = followed("https://b.es/other", "Small Histories", "Someone Else")
        assertEquals(FollowStatus.YES, follower.statusOf(found, renamed))
        assertEquals(FollowStatus.YES, follower.statusOf(found, fromAnotherAddress))
        assertEquals(FollowStatus.NO, follower.statusOf(found, different))
        assertEquals(renamed.single().podcast.id, renamed.idOf(found))
    }

    @Test fun reportsTheResultOnce() {
        follower.follow(found)
        assertEquals(FollowStatus.IN_PROGRESS, follower.statusOf(found, emptyList()))
        response.complete("no connection")
        assertEquals(FollowStatus.NO, follower.statusOf(found, emptyList()))
        assertEquals(FollowResult("Small Histories", "no connection"), follower.result)
        follower.consumeResult()
        assertNull(follower.result)
    }
}
