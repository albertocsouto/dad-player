package com.dadplayer.podcasts

import com.dadplayer.testing.AppTest
import com.dadplayer.testing.FakeWeb
import com.dadplayer.testing.feed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val SHOW = "https://show.example/feed"
private const val CHANNEL = "https://www.youtube.com/feeds/videos.xml?channel_id=UC1"

class PodcastsTest : AppTest() {
    private val podcasts = app.podcasts

    private fun follow(address: String = SHOW) = assertNull(await { podcasts.add(address) })
    private fun followed(condition: (List<PodcastRow>) -> Boolean) = waitFor(podcasts.podcasts, condition)
    private fun show(condition: (Podcast) -> Boolean = { true }) = followed { it.singleOrNull()?.podcast?.let(condition) == true }.single()
    private fun episodes(podcast: Long = show().podcast.id) = waitFor(podcasts.episodes(podcast))

    private fun refresh(only: Long? = null) {
        podcasts.refresh(only)
        waitUntil("the podcasts are up to date") { podcasts.refreshing.value == null }
    }

    @Test fun followsAFeed() {
        FakeWeb.publish(SHOW, feed("Show", 1, 2, image = "https://show.example/a.png"))
        follow("show.example/feed")
        assertEquals(listOf("Show", "About Show", "https://show.example/a.png"), show().podcast.run { listOf(title, about, image) })
        assertEquals(listOf("Episode 2", "Episode 1"), episodes().map { it.episode.title })
        val latest = episodes().first().id
        assertEquals("Notes 2", await { podcasts.notes(latest) })
        assertEquals("", await { podcasts.notes(0) })
        assertEquals("You already follow it", await { podcasts.add("http://show.example/feed/") })
        assertFalse(show().youtube)
    }

    @Test fun saysWhyItCannotFollow() {
        assertEquals("No connection, or the address doesn't exist", await { podcasts.add(SHOW) })
        FakeWeb.publish(SHOW, "<html></html>")
        assertEquals("This isn't a podcast, or its feed is invalid", await { podcasts.add(SHOW) })
        assertTrue(waitFor(podcasts.podcasts).isEmpty())
    }

    @Test fun findsTheFeedNamedByAPage() {
        FakeWeb.publish("https://show.example", """<html><link type="application/rss+xml" href="/feed"></html>""")
        FakeWeb.publish(SHOW, feed("Show", 1))
        follow("https://show.example")
        assertEquals(SHOW, show().podcast.url)
    }

    @Test fun looksForNewEpisodes() {
        FakeWeb.publish(SHOW, feed("Show", 1), headers = mapOf("ETag" to "e1", "Last-Modified" to "today"))
        follow()
        FakeWeb.publish(SHOW, feed("Renamed", 1, 2, notes = false, about = ""))
        refresh()
        val show = show { it.title == "Renamed" }
        assertEquals("About Show", show.podcast.about)
        assertEquals(2, episodes().size)
        assertEquals("e1", FakeWeb.requestsTo(SHOW).last().getRequestProperty("If-None-Match"))
        assertEquals(2, waitFor(podcasts.latest) { it.size == 2 }.size)
    }

    @Test fun aRefreshWithoutNewsClearsTheProblem() {
        FakeWeb.publish(SHOW, feed("Show", 1))
        follow()
        FakeWeb.publish(SHOW, code = 500)
        refresh()
        show { it.problem == "The server returned an error" }
        FakeWeb.publish(SHOW, code = 304)
        refresh(only = show().podcast.id)
        show { it.problem.isEmpty() }
    }

    @Test fun refreshesByItselfOnlyOncePerHour() {
        FakeWeb.publish(SHOW, feed("Show", 1))
        follow()
        podcasts.refreshIfStale()
        podcasts.refreshIfStale()
        waitUntil("the refresh ends") { podcasts.refreshing.value == null }
        podcasts.refreshIfStale()
        assertNull(podcasts.refreshing.value)
        assertEquals(2, FakeWeb.requestsTo(SHOW).size)
    }

    @Test fun countsNewEpisodesUntilItsPageIsOpened() {
        FakeWeb.publish(SHOW, feed("Show", 1))
        follow()
        val id = show().podcast.id
        podcasts.markOpened(id)
        followed { it.single().fresh == 0 }
    }

    @Test fun unfollowingKeepsTheProgress() {
        FakeWeb.publish(SHOW, feed("Show", 1))
        follow()
        val episode = episodes().single()
        podcasts.reportProgress(episode.id, 60_000, 600_000, finished = false)
        assertEquals(60_000, waitFor(podcasts.started) { it.isNotEmpty() }.single().positionMs)
        podcasts.unfollow(show().podcast.id)
        followed { it.isEmpty() }
        follow()
        assertEquals(60_000, podcasts.startPosition(episode.id))
        assertEquals(listOf("Episode 1"), await { podcasts.tracks(listOf(5, episode.id)) }.map { it.title })
    }

    @Test fun previewsWithoutFollowing() {
        FakeWeb.publish(SHOW, feed("Show", 1))
        assertEquals("Show", await { podcasts.preview("show.example/feed") }.getOrThrow().title)
        assertTrue(await { podcasts.preview("missing.example") }.isFailure)
        assertTrue(waitFor(podcasts.podcasts).isEmpty())
    }

    @Test fun aYouTubeChannelGetsItsDetailsFromItsPage() {
        FakeWeb.publish(CHANNEL, feed("Channel", 1, about = "", link = "https://www.youtube.com/channel/UC1"))
        FakeWeb.publish("https://www.youtube.com/feeds/videos.xml?playlist_id=UULF1", feed("Long videos", 1, 2))
        FakeWeb.publish(
            "https://www.youtube.com/channel/UC1",
            """<meta property="og:image" content="https://img.example/c.png"><meta property="og:description" content="Videos">""",
        )
        follow("https://www.youtube.com/channel/UC1")
        val channel = show()
        assertTrue(channel.youtube)
        assertEquals("https://img.example/c.png", channel.podcast.image)
        assertEquals("Videos", channel.podcast.about)
        assertEquals(2, episodes().size)
        refresh()
        assertEquals(1, FakeWeb.requestsTo("https://www.youtube.com/channel/UC1").size)
    }

    @Test fun aYouTubeChannelWorksWithoutItsPage() {
        FakeWeb.publish(CHANNEL, feed("Channel", 1, link = "https://www.youtube.com/channel/UC1"))
        follow("https://www.youtube.com/channel/UC1")
        assertEquals("", show().podcast.image)
    }

    @Test fun findsTheChannelOfAVideo() {
        val page = "https://www.youtube.com/@someone"
        FakeWeb.publish("https://www.youtube.com/oembed?format=json&url=https://www.youtube.com/watch?v=v1", """{"author_url":"$page"}""")
        FakeWeb.publish(page, """<link rel="alternate" type="application/rss+xml" href="$CHANNEL">""")
        FakeWeb.publish(CHANNEL, feed("Channel", 1))
        follow("https://youtu.be/v1")
        assertEquals(CHANNEL, show().podcast.url)
        FakeWeb.publish(page, "nothing here")
        assertEquals("YouTube channel not found", await { podcasts.add("youtube.com/@someone") })
        assertEquals("No connection, or the address doesn't exist", await { podcasts.add("https://youtu.be/v2") })
    }
}
