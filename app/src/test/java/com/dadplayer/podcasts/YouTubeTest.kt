package com.dadplayer.podcasts

import org.junit.Assert.assertEquals
import org.junit.Test

class YouTubeTest {
    @Test fun recognisesEveryYouTubeLink() {
        fun feed(id: String) = YouTubeLink(feed = "https://www.youtube.com/feeds/videos.xml?$id")
        listOf(
            "https://www.youtube.com/watch?v=pMH6gkmgK8E",
            "https://youtu.be/pMH6gkmgK8E?si=x",
            "m.youtube.com/watch?app=desktop&v=pMH6gkmgK8E&t=3s",
            "https://www.youtube.com/shorts/pMH6gkmgK8E",
            "https://www.youtube.com/live/pMH6gkmgK8E?feature=share",
        ).forEach { assertEquals(it, YouTubeLink(video = "pMH6gkmgK8E"), YouTube.link(it)) }
        assertEquals(YouTubeLink(page = "https://www.youtube.com/@quieto"), YouTube.link("https://www.youtube.com/@quieto/videos"))
        assertEquals(feed("channel_id=UCabc"), YouTube.link("https://www.youtube.com/channel/UCabc/featured"))
        assertEquals(feed("playlist_id=PLabc"), YouTube.link("https://music.youtube.com/playlist?list=PLabc&si=x"))
        assertEquals(feed("channel_id=UCabc"), YouTube.link("https://www.youtube.com/feeds/videos.xml?channel_id=UCabc"))
        listOf(
            "https://ejemplo.es/watch?v=1",
            "https://notyoutube.com/watch?v=1",
            "https://www.youtube.com/",
            "https://www.youtube.com/watch",
        ).forEach {
            assertEquals(it, null, YouTube.link(it))
        }
        assertEquals(
            "https://www.youtube.com/feeds/videos.xml?playlist_id=UULFabc",
            YouTube.feedWithoutShorts("https://www.youtube.com/feeds/videos.xml?channel_id=UCabc"),
        )
        assertEquals(null, YouTube.feedWithoutShorts("https://www.youtube.com/feeds/videos.xml?playlist_id=PLabc"))
    }
}
