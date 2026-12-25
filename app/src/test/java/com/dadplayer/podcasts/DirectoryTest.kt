package com.dadplayer.podcasts

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DirectoryTest {
    private val now = Instant.parse("2026-12-23T12:00:00Z").toEpochMilli()

    private fun entry(id: Long, title: String, feed: String?, episodes: Int = 50, last: String = "2026-12-19T11:45:00Z") = """{"collectionId":$id,"collectionName":"$title","artistName":"Ana",${feed?.let { "\"feedUrl\":\"$it\"," }.orEmpty()}
            "artworkUrl600":"https://a.es/600x600bb.jpg","primaryGenreName":"Comedia","trackCount":$episodes,"releaseDate":"$last"}"""

    private fun answer(vararg entries: String) = """{"resultCount":${entries.size},"results":[${entries.joinToString(",")}]}"""

    @Test fun readsSearchResults() {
        val found = Directory.podcastsIn(
            answer(entry(1, "Uno", "https://a.es/1"), entry(2, "Solo en Apple", null), entry(3, "Uno repetido", "http://a.es/1/")),
        )
        assertEquals(
            listOf(
                DirectoryPodcast(
                    "Uno",
                    "Ana",
                    "https://a.es/1",
                    "https://a.es/300x300bb.jpg",
                    "Comedia",
                    50,
                    Instant.parse("2026-12-19T11:45:00Z").toEpochMilli(),
                ),
            ),
            found,
        )
    }

    @Test fun chartsKeepTheirOrder() {
        val chart = """{"feed":{"entry":[{"id":{"label":"x","attributes":{"im:id":"30"}}},{"id":{"attributes":{"im:id":"10"}}}]}}"""
        assertEquals(listOf(30L, 10L), Directory.idsIn(chart))
        assertEquals(listOf(5L), Directory.idsIn("""{"feed":{"entry":{"id":{"attributes":{"im:id":"5"}}}}}"""))
        assertEquals(emptyList<Long>(), Directory.idsIn("""{"feed":{}}"""))
        assertEquals(
            listOf("Treinta", "Diez"),
            Directory.podcastsIn(
                answer(entry(10, "Diez", "https://a.es/10"), entry(30, "Treinta", "https://a.es/30")),
                listOf(30, 10),
            ).map {
                it.title
            },
        )
    }

    @Test fun abandonedAndNonLatinPodcastsGoLast() {
        val list = Directory.podcastsIn(
            answer(
                entry(1, "Abandonado", "https://a.es/1", episodes = 2, last = "2021-04-13T10:00:00Z"),
                entry(2, "Сперва роди", "https://a.es/2"),
                entry(3, "Vivo", "https://a.es/3"),
                entry(4, "Acabado pero largo", "https://a.es/4", episodes = 26, last = "2019-07-05T10:00:00Z"),
                entry(5, "Nuevo", "https://a.es/5", episodes = 1),
            ),
        )
        assertEquals(
            listOf("Vivo", "Acabado pero largo", "Nuevo", "Abandonado", "Сперва роди"),
            Directory.ranked(list, "ES", now).map { it.title },
        )
        assertEquals(
            "Russian titles are the usual ones in Russia",
            listOf("Сперва роди", "Vivo", "Acabado pero largo", "Nuevo", "Abandonado"),
            Directory.ranked(list, "RU", now).map { it.title },
        )
    }
}
