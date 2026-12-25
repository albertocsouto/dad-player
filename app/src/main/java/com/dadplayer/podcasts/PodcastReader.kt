package com.dadplayer.podcasts

import android.content.Context
import org.json.JSONObject

/** Reads podcasts from their servers, and finds the feed behind web pages and YouTube links. */
class PodcastReader(private val context: Context, private val dao: PodcastDao) {
    /** Downloads a feed, saves its episodes and returns the updated podcast, with a [Podcast.problem] if it failed. */
    suspend fun refresh(podcast: Podcast): Podcast {
        val now = System.currentTimeMillis()
        return try {
            val response = Http.get(podcast.url, podcast.etag, podcast.modified) ?: return podcast.copy(refreshed = now, problem = "")
            val feed = completed(podcast, response.use { FeedReader.read(it.body) })
            saveEpisodes(podcast.id, feed.episodes)
            podcast.copy(
                title = if (podcast.named) podcast.title else feed.title.ifEmpty { podcast.title },
                author = feed.author,
                about = feed.about.ifEmpty { podcast.about },
                image = feed.image.ifEmpty { podcast.image },
                link = feed.link,
                etag = response.etag,
                modified = response.modified,
                refreshed = now,
                problem = "",
            )
        } catch (e: Exception) {
            podcast.copy(problem = context.getString(Http.explain(e)))
        }
    }

    fun preview(address: String): Feed = Http.get(Feeds.address(address))!!.use { FeedReader.read(it.body) }

    private suspend fun saveEpisodes(podcast: Long, episodes: List<FeedEpisode>) {
        dao.putEpisodes(episodes.map { it.row(podcast) })
        dao.putNotes(episodes.filter { it.notes.isNotEmpty() }.map { Notes(Feeds.episodeId(podcast, it.guid), it.notes) })
    }

    private fun FeedEpisode.row(podcast: Long) =
        Episode(Feeds.episodeId(podcast, guid), podcast, title, url, image, published, durationMs, size)

    private fun completed(podcast: Podcast, feed: Feed): Feed {
        val isYouTube = YouTube.link(podcast.url) != null
        return if (isYouTube) withDetailsFromPage(podcast, withoutShorts(podcast, feed)) else feed
    }

    private fun withoutShorts(podcast: Podcast, feed: Feed): Feed {
        val address = YouTube.feedWithoutShorts(podcast.url) ?: return feed
        val longVideos = runCatching { preview(address) }.getOrNull() ?: return feed
        return feed.copy(episodes = (feed.episodes + longVideos.episodes).distinctBy { it.guid })
    }

    /** The feed of a YouTube channel lacks its picture and its description, so they come from its page. */
    private fun withDetailsFromPage(podcast: Podcast, feed: Feed): Feed {
        val alreadyKnown = podcast.image.isNotEmpty() || feed.image.isNotEmpty()
        if (alreadyKnown || feed.link.isEmpty()) return feed
        val page = runCatching { pageAt(feed.link) }.getOrNull() ?: return feed
        return feed.copy(image = page.image, about = page.description)
    }

    fun pageAt(address: String) = WebPage(Http.text(address))

    /** The feed of a YouTube link. For a video, that of its channel. */
    fun channelFeed(link: YouTubeLink): String {
        link.feed?.let { return it }
        val page = link.page ?: JSONObject(Http.text(YouTube.detailsUrl(link.video!!))).getString("author_url")
        return requireNotNull(pageAt(page).feed) { "no channel" }
    }
}
