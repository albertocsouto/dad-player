package com.dadplayer.podcasts

import java.util.Locale

/** Where a YouTube link leads: directly to a [feed], or to a [video] or [page] from which to find the channel's. */
data class YouTubeLink(val feed: String? = null, val video: String? = null, val page: String? = null)

/** Recognises YouTube links and builds the addresses of its feeds. */
object YouTube {
    private const val SITE = "https://www.youtube.com"
    private const val FEEDS = "$SITE/feeds/videos.xml"
    private const val CHANNEL_FEED = "$FEEDS?channel_id=UC"
    private const val PLAYLIST_FEED = "$FEEDS?playlist_id="
    private const val NO_SHORTS_PLAYLIST = "UULF"
    private const val OEMBED = "$SITE/oembed?format=json&url=$SITE/watch?v="
    private val VIDEO_PATHS = setOf("shorts", "live", "embed", "v")
    private val LEGACY_CHANNEL_PATHS = setOf("c", "user")

    /** Parses any link to a video, channel or playlist. Null if it isn't from YouTube. */
    fun link(url: String): YouTubeLink? {
        val address = Feeds.address(url).substringBefore('#')
        val location = address.substringAfter("://").substringBefore('?')
        val host = location.substringBefore('/').lowercase(Locale.ROOT)
        val path = location.substringAfter('/', "").split('/')
        val first = path[0]
        val second = path.getOrNull(1).orEmpty()
        val query = address.substringAfter('?', "").split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        fun asked(key: String) = query[key].orEmpty()
        return when {
            host == "youtu.be" -> YouTubeLink(video = first).takeIf { first.isNotEmpty() }
            host != "youtube.com" && !host.endsWith(".youtube.com") -> null
            first == "feeds" -> YouTubeLink(feed = address)
            first == "channel" && second.startsWith("UC") -> YouTubeLink(feed = CHANNEL_FEED + second.removePrefix("UC"))
            first == "playlist" && asked("list").isNotEmpty() -> YouTubeLink(feed = PLAYLIST_FEED + asked("list"))
            first == "watch" && asked("v").isNotEmpty() -> YouTubeLink(video = asked("v"))
            first in VIDEO_PATHS && second.isNotEmpty() -> YouTubeLink(video = second)
            first.startsWith("@") -> YouTubeLink(page = "$SITE/$first")
            first in LEGACY_CHANNEL_PATHS && second.isNotEmpty() -> YouTubeLink(page = "$SITE/$first/$second")
            else -> null
        }
    }

    /**
     * A playlist YouTube keeps for each channel with its videos but not its shorts, which otherwise fill most of the 15
     * entries of the feed. It's undocumented, so it complements the feed instead of replacing it.
     */
    fun feedWithoutShorts(feed: String): String? =
        if (feed.startsWith(CHANNEL_FEED)) PLAYLIST_FEED + NO_SHORTS_PLAYLIST + feed.removePrefix(CHANNEL_FEED) else null

    /** The oEmbed address of a video, whose JSON includes its channel. */
    fun detailsUrl(video: String) = OEMBED + video

    fun isVideo(url: String) = url.startsWith("$SITE/watch")
}
