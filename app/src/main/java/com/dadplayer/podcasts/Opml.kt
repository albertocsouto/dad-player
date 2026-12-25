package com.dadplayer.podcasts

import java.io.InputStream
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

/** Reads OPML, the standard format for lists of podcasts. */
object Opml {
    /** The podcasts in an OPML list, including those in nested folders. */
    fun read(list: InputStream): List<Podcast> {
        val outlines = Outlines()
        parseXml(list, outlines)
        require(outlines.isOpml) { "not an OPML list" }
        require(outlines.podcasts.isNotEmpty()) { "no podcasts" }
        return outlines.podcasts.distinctBy { it.id }
    }

    private class Outlines : DefaultHandler() {
        var isOpml = false
        val podcasts = mutableListOf<Podcast>()

        override fun startElement(uri: String, local: String, name: String, attributes: Attributes) {
            if (local.equals("opml", ignoreCase = true)) isOpml = true
            if (!local.equals("outline", ignoreCase = true)) return
            val url = attributes.text("xmlUrl")
            if (url.isEmpty() || !Feeds.isOnTheWeb(url)) return
            val address = Feeds.address(url)
            val title = attributes.text("title").ifEmpty { attributes.text("text") }.ifEmpty { address.substringAfter("://") }
            podcasts += Podcast(Feeds.podcastId(address), address, title, opened = System.currentTimeMillis())
        }

        private fun Attributes.text(name: String) =
            (0 until length).firstOrNull { getQName(it).equals(name, ignoreCase = true) }?.let(::getValue)?.trim().orEmpty()
    }
}
