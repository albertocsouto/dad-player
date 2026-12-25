package com.dadplayer.podcasts

/** The metadata of a web page: its feed, and its Open Graph image and description. */
class WebPage(private val html: String) {
    val feed: String?
        get() = LINK.findAll(html).map { it.value }
            .firstOrNull { "application/rss+xml" in it || "application/atom+xml" in it }
            ?.let { HREF.find(it)?.groupValues?.get(1) }
            ?.withPlainAmpersands()

    val image get() = property("image").withPlainAmpersands()
    val description get() = property("description")

    private fun property(name: String) = Regex("<meta property=\"og:$name\" content=\"([^\"]+)").find(html)?.groupValues?.get(1).orEmpty()

    private fun String.withPlainAmpersands() = replace("&amp;", "&")

    private companion object {
        val LINK = Regex("<link\\b[^>]*>", RegexOption.IGNORE_CASE)
        val HREF = Regex("href=[\"']([^\"']+)", RegexOption.IGNORE_CASE)
    }
}
