package com.dadplayer.podcasts

import androidx.annotation.StringRes
import com.dadplayer.R
import java.net.URLEncoder
import java.time.OffsetDateTime
import java.util.concurrent.ConcurrentHashMap
import org.json.JSONArray
import org.json.JSONObject

/** A podcast found in the [Directory]. Its [feed] is the URL to follow. */
data class DirectoryPodcast(
    val title: String,
    val author: String,
    val feed: String,
    val image: String,
    val genre: String,
    val episodes: Int,
    val lastEpisodeAt: Long,
)

/** The categories of the directory. [number] is Apple's genre id; null for all of them. */
enum class Category(val number: Int?, @StringRes val title: Int) {
    ALL(null, R.string.category_all),
    COMEDY(1303, R.string.category_comedy),
    NEWS(1489, R.string.category_news),
    HISTORY(1487, R.string.category_history),
    TRUE_CRIME(1488, R.string.category_true_crime),
    SOCIETY(1324, R.string.category_society),
    SCIENCE(1533, R.string.category_science),
    SPORTS(1545, R.string.category_sports),
    KIDS(1305, R.string.category_kids),
    EDUCATION(1304, R.string.category_education),
    HEALTH(1512, R.string.category_health),
    TECHNOLOGY(1318, R.string.category_technology),
    FILM(1309, R.string.category_film),
    MUSIC(1310, R.string.category_music),
    FICTION(1483, R.string.category_fiction),
    BUSINESS(1321, R.string.category_business),
    LEISURE(1502, R.string.category_leisure),
    ARTS(1301, R.string.category_arts),
}

/**
 * Searches Apple Podcasts' public directory, which needs no key and has charts by category for each country. The only data sent
 * is the country and the text of each search.
 */
object Directory {
    private const val APPLE = "https://itunes.apple.com"
    private const val YEAR_MS = 365 * 24 * 3_600_000L
    private const val MAX_ABANDONED_EPISODES = 3
    private val answers = ConcurrentHashMap<String, List<DirectoryPodcast>>()

    fun search(words: String, country: String): List<DirectoryPodcast> {
        val term = URLEncoder.encode(words, "UTF-8")
        return cached("$APPLE/search?media=podcast&country=$country&limit=50&term=$term") { ranked(podcastsIn(Http.text(it)), country) }
    }

    /** The most popular podcasts. The chart doesn't include the feeds, so they take a second request. */
    fun top(category: Category, country: String): List<DirectoryPodcast> {
        val genre = category.number?.let { "genre=$it/" }.orEmpty()
        return cached("$APPLE/$country/rss/toppodcasts/limit=100/${genre}json") { chart ->
            val ids = idsIn(Http.text(chart))
            if (ids.isEmpty()) return@cached emptyList()
            ranked(podcastsIn(Http.text("$APPLE/lookup?country=$country&id=${ids.joinToString(",")}"), ids), country)
        }
    }

    private fun cached(address: String, ask: (String) -> List<DirectoryPodcast>) =
        answers[address] ?: ask(address).also { answers[address] = it }

    /** The ids in a chart, in order. With a single podcast, "entry" is an object instead of an array. */
    fun idsIn(chart: String): List<Long> {
        val feed = JSONObject(chart).getJSONObject("feed")
        val entries = feed.optJSONArray("entry")?.objects() ?: listOfNotNull(feed.optJSONObject("entry"))
        return entries.map { it.getJSONObject("id").getJSONObject("attributes").getString("im:id").toLong() }
    }

    /** The podcasts in a response, in the order of [ids] if given. Those without a feed are exclusive to Apple and left out. */
    fun podcastsIn(answer: String, ids: List<Long>? = null): List<DirectoryPodcast> {
        val found = JSONObject(answer).getJSONArray("results").objects().filter { it.optString("feedUrl").isNotEmpty() }
        val order = ids.orEmpty().withIndex().associate { it.value to it.index }
        return found.sortedBy {
            order[it.optLong("collectionId")] ?: Int.MAX_VALUE
        }.map(::toPodcast).distinctBy { Feeds.podcastId(it.feed) }
    }

    private fun JSONArray.objects() = (0 until length()).map(::getJSONObject)

    private fun toPodcast(podcast: JSONObject) = DirectoryPodcast(
        title = podcast.optString("collectionName"),
        author = podcast.optString("artistName"),
        feed = podcast.getString("feedUrl"),
        image = podcast.optString("artworkUrl600").replace("600x600bb", "300x300bb"),
        genre = podcast.optString("primaryGenreName"),
        episodes = podcast.optInt("trackCount"),
        lastEpisodeAt = runCatching { OffsetDateTime.parse(podcast.optString("releaseDate")).toInstant().toEpochMilli() }.getOrDefault(0),
    )

    /** Moves abandoned podcasts to the end and, if the [country] uses the Latin alphabet, those with a title in another one. */
    fun ranked(podcasts: List<DirectoryPodcast>, country: String, now: Long = System.currentTimeMillis()): List<DirectoryPodcast> {
        val isLatin = usesLatinAlphabet(country)
        val (last, first) = podcasts.partition { it.isAbandoned(now) || (isLatin && it.hasNonLatinTitle()) }
        return first + last
    }

    private fun DirectoryPodcast.isAbandoned(now: Long) = episodes <= MAX_ABANDONED_EPISODES && now - lastEpisodeAt > YEAR_MS

    private fun DirectoryPodcast.hasNonLatinTitle(): Boolean {
        val letters = title.filter(Char::isLetter)
        return letters.count { Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN } > letters.length / 2
    }
}
