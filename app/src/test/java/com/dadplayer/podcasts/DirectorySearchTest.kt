package com.dadplayer.podcasts

import com.dadplayer.R
import com.dadplayer.testing.AppTest
import com.dadplayer.testing.FakeWeb
import com.dadplayer.ui.PodcastFinder
import com.dadplayer.ui.SearchState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val APPLE = "https://itunes.apple.com"

class DirectorySearchTest : AppTest() {
    private fun answer(vararg podcasts: Pair<Int, String>) = podcasts.joinToString(",", """{"results":[""", "]}") { (id, title) ->
        """{"collectionId":$id,"collectionName":"$title","feedUrl":"https://feeds.example/$id","trackCount":9}"""
    }

    private fun publishSearch(words: String, vararg podcasts: Pair<Int, String>, country: String = "US") = FakeWeb.publish("$APPLE/search?media=podcast&country=$country&limit=50&term=$words", answer(*podcasts))

    private fun publishChart(genre: String, vararg podcasts: Pair<Int, String>, country: String = "US") {
        val entries = podcasts.joinToString(",") { (id, _) -> """{"id":{"attributes":{"im:id":"$id"}}}""" }
        FakeWeb.publish("$APPLE/$country/rss/toppodcasts/limit=100/${genre}json", """{"feed":{"entry":[$entries]}}""")
        FakeWeb.publish("$APPLE/lookup?country=$country&id=${podcasts.joinToString(",") { "${it.first}" }}", answer(*podcasts))
    }

    private fun PodcastFinder.run() = await { search() }
    private val PodcastFinder.titles get() = (state as SearchState.Results).podcasts.map { it.title }

    @Test fun showsTheChartUntilTheUserTypes() {
        publishChart("", 1 to "First", 2 to "Second")
        publishSearch("history+of", 3 to "History")
        val finder = PodcastFinder(app.podcastCountry)
        finder.run()
        assertEquals(listOf("First", "Second"), finder.titles)
        finder.text = " history of "
        finder.run()
        assertEquals(listOf("History"), finder.titles)
        FakeWeb.disconnect()
        finder.run()
        assertEquals("the same search isn't repeated", listOf("History"), finder.titles)
        finder.text = ""
        finder.run()
        assertEquals("the directory remembers its answers", listOf("First", "Second"), finder.titles)
        assertFalse(finder.isLoading)
    }

    @Test fun changingTheCountryLooksAgain() {
        publishChart("", 11 to "Canadian", country = "CA")
        publishChart("", 12 to "Mexican", country = "MX")
        publishSearch("news", 13 to "Canadian news", country = "CA")
        publishSearch("news", 14 to "Mexican news", country = "MX")
        app.podcastCountry.choose("CA")
        val finder = PodcastFinder(app.podcastCountry)
        finder.run()
        assertEquals(listOf("Canadian"), finder.titles)
        app.podcastCountry.choose("MX")
        finder.run()
        assertEquals(listOf("Mexican"), finder.titles)
        finder.text = "news"
        finder.run()
        assertEquals(listOf("Mexican news"), finder.titles)
        app.podcastCountry.choose("CA")
        finder.run()
        assertEquals(listOf("Canadian news"), finder.titles)
    }

    @Test fun aCategoryMayHaveNoChart() {
        publishChart("genre=1301/")
        val finder = PodcastFinder(app.podcastCountry, category = Category.ARTS)
        finder.run()
        assertEquals(emptyList<String>(), finder.titles)
    }

    @Test fun saysWhyItFails() {
        val finder = PodcastFinder(app.podcastCountry, text = "offline")
        finder.run()
        assertEquals(R.string.no_internet, (finder.state as SearchState.Failed).why)
        FakeWeb.publish("$APPLE/search?media=podcast&country=US&limit=50&term=offline", code = 500)
        finder.run()
        assertEquals(R.string.directory_fails, (finder.state as SearchState.Failed).why)
    }

    @Test fun anAddressIsNotSearched() {
        for (address in listOf("https://show.example", "www.show.example", "youtube.com/@someone")) {
            val finder = PodcastFinder(app.podcastCountry, text = address)
            finder.run()
            assertTrue(address, finder.state is SearchState.Address)
        }
    }
}
