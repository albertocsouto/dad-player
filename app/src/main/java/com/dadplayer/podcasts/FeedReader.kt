package com.dadplayer.podcasts

import java.io.InputStream
import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler

data class Feed(
    val title: String,
    val author: String,
    val about: String,
    val image: String,
    val link: String,
    val episodes: List<FeedEpisode>,
)

data class FeedEpisode(
    val guid: String,
    val title: String,
    val notes: String,
    val url: String,
    val image: String,
    val published: Long,
    val durationMs: Long,
    val size: Long,
)

/** Reads RSS and Atom feeds, with the iTunes and Media RSS extensions. */
object FeedReader {
    fun read(feed: InputStream): Feed {
        val handler = FeedHandler()
        parseXml(feed, handler)
        require(handler.isFeed) { "not a feed" }
        return handler.feed()
    }
}

private const val ATOM = "http://www.w3.org/2005/Atom"
private const val ITUNES = "http://www.itunes.com/dtds/podcast-1.0.dtd"
private const val MEDIA = "http://search.yahoo.com/mrss/"

private enum class Field { TITLE, ITUNES_TITLE, AUTHOR, NOTES, IMAGE, LINK, GUID, DATE, UPDATED, DURATION, AUDIO, SIZE, VIDEO }

private class FeedHandler : DefaultHandler() {
    var isFeed = false
        private set
    private val openElements = ArrayDeque<String>()
    private val text = StringBuilder()
    private val podcast = HashMap<Field, String>()
    private var episode: HashMap<Field, String>? = null
    private val episodes = mutableListOf<FeedEpisode>()

    fun feed() = Feed(
        title = podcast[Field.TITLE].orEmpty(),
        author = podcast[Field.AUTHOR].orEmpty(),
        about = podcast[Field.NOTES].orEmpty(),
        image = podcast[Field.IMAGE].orEmpty(),
        link = podcast[Field.LINK].orEmpty(),
        episodes = episodes.distinctBy { it.guid },
    )

    /** Keeps the first value of each field, except for the notes, where the longest wins. */
    private fun record(field: Field, value: String?) {
        val new = value?.trim().orEmpty()
        if (new.isEmpty()) return
        val fields = episode ?: podcast
        val old = fields[field]
        val isLongerNotes = field == Field.NOTES && new.length > old.orEmpty().length
        if (old == null || isLongerNotes) fields[field] = new
    }

    override fun startElement(uri: String, local: String, name: String, attributes: Attributes) {
        if (openElements.isEmpty()) isFeed = local in FEED_ROOTS
        openElements += local
        text.setLength(0)
        fun attribute(key: String): String? = attributes.getValue(key) ?: attributes.getValue("", key)
        when {
            local in EPISODE_ELEMENTS -> episode = HashMap()

            local == "enclosure" -> recordAudio(attribute("url"), attribute("type"), attribute("length"))

            local == "link" && uri == ATOM -> when (attribute("rel") ?: "alternate") {
                "enclosure" -> recordAudio(attribute("href"), attribute("type"), attribute("length"))
                "alternate" -> record(Field.LINK, attribute("href"))
            }

            local == "image" && uri == ITUNES -> record(Field.IMAGE, attribute("href"))

            local == "content" && uri == MEDIA && attribute("type").orEmpty().startsWith("audio") ->
                recordAudio(attribute("url"), attribute("type"), attribute("fileSize"))
        }
    }

    private fun recordAudio(url: String?, type: String?, size: String?) {
        val isOtherMedia = NOT_AUDIO.any { type.orEmpty().startsWith(it, ignoreCase = true) }
        val alreadyHasAudio = Field.AUDIO in episode.orEmpty()
        if (url.isNullOrBlank() || isOtherMedia || alreadyHasAudio) return
        record(Field.AUDIO, url)
        record(Field.SIZE, size)
    }

    override fun characters(ch: CharArray, start: Int, length: Int) {
        text.appendRange(ch, start, start + length)
    }

    override fun endElement(uri: String, local: String, name: String) {
        openElements.removeLastOrNull()
        val parent = openElements.lastOrNull()
        if (local in EPISODE_ELEMENTS) finishEpisode() else fieldFor(uri, local, parent)?.let { record(it, text.toString()) }
        text.setLength(0)
    }

    private fun fieldFor(uri: String, local: String, parent: String?): Field? = when {
        local == "url" && parent == "image" && episode == null -> Field.IMAGE
        local == "name" && parent == "author" -> Field.AUTHOR
        local == "videoId" -> Field.VIDEO
        local == "description" && uri == MEDIA && Field.VIDEO in episode.orEmpty() -> Field.NOTES
        parent !in FIELD_PARENTS || uri == MEDIA -> null
        local == "title" -> if (uri == ITUNES) Field.ITUNES_TITLE else Field.TITLE
        local == "link" -> if (uri == ATOM) null else Field.LINK
        else -> FIELDS_BY_ELEMENT[local]
    }

    private fun finishEpisode() {
        episode?.let(::episodeFrom)?.let { episodes += it }
        episode = null
    }

    /** Entries without audio aren't episodes, except for YouTube videos. Shorts are left out: their links don't lead to a video page. */
    private fun episodeFrom(fields: Map<Field, String>): FeedEpisode? {
        val video = fields[Field.LINK]?.takeIf { Field.VIDEO in fields && YouTube.isVideo(it) }
        val url = fields[Field.AUDIO] ?: video ?: return null
        return FeedEpisode(
            guid = fields[Field.GUID] ?: url,
            title = fields[Field.TITLE] ?: fields[Field.ITUNES_TITLE] ?: url.substringAfterLast('/').substringBefore('?'),
            notes = fields[Field.NOTES].orEmpty(),
            url = url.replace(" ", "%20"),
            image = fields[Field.IMAGE].orEmpty(),
            published = FeedTimes.date(fields[Field.DATE] ?: fields[Field.UPDATED].orEmpty()),
            durationMs = FeedTimes.duration(fields[Field.DURATION].orEmpty()),
            size = fields[Field.SIZE]?.toLongOrNull() ?: 0,
        )
    }

    private companion object {
        val NOT_AUDIO = listOf("image", "text", "application/pdf")
        val FEED_ROOTS = setOf("rss", "feed", "RDF")
        val EPISODE_ELEMENTS = setOf("item", "entry")
        val FIELD_PARENTS = setOf("item", "entry", "channel", "feed")
        val FIELDS_BY_ELEMENT = mapOf(
            "guid" to Field.GUID, "id" to Field.GUID,
            "pubDate" to Field.DATE, "published" to Field.DATE, "date" to Field.DATE, "updated" to Field.UPDATED,
            "duration" to Field.DURATION, "author" to Field.AUTHOR, "logo" to Field.IMAGE,
            "description" to Field.NOTES, "encoded" to Field.NOTES, "summary" to Field.NOTES,
            "subtitle" to Field.NOTES, "content" to Field.NOTES,
        )
    }
}
