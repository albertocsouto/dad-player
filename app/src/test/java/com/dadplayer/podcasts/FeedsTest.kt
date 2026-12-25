package com.dadplayer.podcasts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedsTest {
    @Test fun completesAddresses() {
        assertEquals("https://a.es/f", Feeds.address(" feed://a.es/f "))
        assertEquals("https://a.es/f", Feeds.address("a.es/f"))
        assertEquals("https://a.es/f", Feeds.address("feed:https://a.es/f"))
        assertEquals("http://a.es/F", Feeds.address("HTTP://a.es/F"))
        assertEquals(Feeds.podcastId("http://A.es/f/"), Feeds.podcastId("https://a.es/f"))
        assertNotEquals(Feeds.podcastId("https://a.es/f"), Feeds.podcastId("https://a.es/g"))
        assertTrue(isEpisode(Feeds.episodeId(1, "x")))
    }

    @Test fun knowsWhichAddressesAreOnTheWeb() {
        val addresses = listOf("https://a.es/f", "HTTP://a.es", "a.es/f", "feed://a.es/f", "feed:https://a.es", "local:content://x", "file:///x")
        assertEquals(addresses.take(5), addresses.filter(Feeds::isOnTheWeb))
    }
}
