package com.dadplayer.podcasts

import com.dadplayer.library.DocPaths
import java.util.Locale

/** Addresses and ids of podcasts and their episodes. */
object Feeds {
    private val FEED_SCHEME = Regex("^feed:(//)?", RegexOption.IGNORE_CASE)
    private val WEB = setOf("http", "https")

    /** The same podcast gets the same id whatever its source (search, backup, typed URL), so it's never followed twice. */
    fun podcastId(url: String) = DocPaths.stableId("podcast " + address(url).substringAfter("://").trimEnd('/').lowercase(Locale.ROOT))

    fun episodeId(podcast: Long, guid: String) = -DocPaths.stableId("episode $podcast $guid")

    /** Completes a web address written in any usual way: "a.es/f", "feed://a.es/f", "feed:https://a.es/f"… */
    fun address(text: String): String {
        val address = text.trim().replace(FEED_SCHEME, "")
        return schemeOf(address).takeIf { it in WEB }.let { it ?: "https" } + "://" + address.substringAfter("://")
    }

    /** Podcast lists may have others, such as folders of the phone that exported them. */
    fun isOnTheWeb(url: String) = schemeOf(url.trim().replace(FEED_SCHEME, "")) in WEB

    private fun schemeOf(address: String) = address.substringBefore("://", "https").lowercase(Locale.ROOT)
}

/** Songs and episodes share the same queues. Episodes have negative ids, and songs never do. */
fun isEpisode(id: Long) = id < 0
