package com.dadplayer.podcasts

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedReaderTest {
    private fun feed(xml: String) = FeedReader.read(xml.byteInputStream())
    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()

    @Test fun readsRss() {
        val f = feed(
            """<?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd" xmlns:content="http://purl.org/rss/1.0/modules/content/" xmlns:atom="http://www.w3.org/2005/Atom">
            <channel><atom:link href="https://a.es/feed" rel="self"/><title>El programa</title><link>https://a.es</link><description>De todo</description>
            <itunes:author>Ana</itunes:author><itunes:image href="https://a.es/p.jpg"/><image><url>https://a.es/peque.jpg</url><title>No soy el título</title></image>
            <item><title>Uno &amp; dos</title><itunes:title>Uno</itunes:title><guid isPermaLink="false">g1</guid><pubDate>Tue, 22 Dec 2026 10:30:00 +0100</pubDate>
              <description>corto</description><content:encoded><![CDATA[<p>Notas <a href="https://x.es">largas</a></p>]]></content:encoded>
              <enclosure url="https://a.es/1 a.mp3?t=1&amp;u=2" length="1234" type="audio/mpeg"/><itunes:duration>1:02:03</itunes:duration><itunes:image href="https://a.es/1.jpg"/></item>
            <item><title>Sin guid</title><pubDate>1 Jan 26 8:05 GMT</pubDate><enclosure url="https://a.es/2.mp3" type="audio/mpeg"/></item>
            <item><title>Solo texto</title><guid>g3</guid></item></channel></rss>""",
        )
        assertEquals("El programa", f.title)
        assertEquals("Ana", f.author)
        assertEquals("https://a.es/p.jpg", f.image)
        assertEquals("https://a.es", f.link)
        assertEquals(2, f.episodes.size)
        val e = f.episodes[0]
        assertEquals(
            FeedEpisode(
                "g1",
                "Uno & dos",
                """<p>Notas <a href="https://x.es">largas</a></p>""",
                "https://a.es/1%20a.mp3?t=1&u=2",
                "https://a.es/1.jpg",
                at("2026-12-22T09:30:00Z"),
                3_723_000,
                1234,
            ),
            e,
        )
        assertEquals("https://a.es/2.mp3", f.episodes[1].guid)
        assertEquals(at("2026-01-01T08:05:00Z"), f.episodes[1].published)
    }

    @Test fun readsTheAudioOfMediaRss() {
        val audio = """<media:content url="https://a.es/1.mp3" type="audio/mpeg" fileSize="7"/>"""
        val video = """<media:content url="https://a.es/1.mp4" type="video/mp4"/>"""
        val f = feed("""<rss xmlns:media="http://search.yahoo.com/mrss/"><channel><item><title>Uno</title>$video$audio</item></channel></rss>""")
        assertEquals(listOf("https://a.es/1.mp3" to 7L), f.episodes.map { it.url to it.size })
    }

    @Test fun readsAtom() {
        val f = feed(
            """<feed xmlns="http://www.w3.org/2005/Atom"><title>Atómico</title><author><name>Bea</name></author><logo>https://b.es/l.png</logo><link href="https://b.es"/>
            <entry><id>urn:1</id><title>Primero</title><updated>2026-12-20T08:00:00Z</updated><published>2026-12-19T08:00:00+01:00</published><summary>hola</summary>
            <link rel="alternate" href="https://b.es/1"/><link rel="enclosure" type="audio/ogg" length="9" href="https://b.es/1.ogg"/></entry></feed>""",
        )
        assertEquals("Atómico", f.title)
        assertEquals("Bea", f.author)
        assertEquals("https://b.es/l.png", f.image)
        assertEquals(
            FeedEpisode("urn:1", "Primero", "hola", "https://b.es/1.ogg", "", at("2026-12-19T07:00:00Z"), 0, 9),
            f.episodes.single(),
        )
    }

    /** YouTube's format: entries without audio, some of them shorts. */
    @Test fun readsAYouTubeChannel() {
        fun entry(id: String, title: String, link: String) = """<entry><id>yt:video:$id</id><yt:videoId>$id</yt:videoId><title>$title</title>
            <link rel="alternate" href="https://www.youtube.com/$link"/><author><name>Canal</name></author><published>2026-12-20T14:00:19+00:00</published>
            <media:group><media:title>$title</media:title><media:content url="https://www.youtube.com/v/$id?version=3" type="application/x-shockwave-flash"/>
            <media:thumbnail url="https://i1.ytimg.com/vi/$id/hqdefault.jpg"/><media:description>Notas de $title</media:description></media:group></entry>"""
        val f = feed(
            """<?xml version="1.0" encoding="UTF-8"?><feed xmlns:yt="http://www.youtube.com/xml/schemas/2015" xmlns:media="http://search.yahoo.com/mrss/" xmlns="http://www.w3.org/2005/Atom">
            <link rel="self" href="http://www.youtube.com/feeds/videos.xml?channel_id=UCabc"/><id>yt:channel:abc</id><title>Canal</title>
            <link rel="alternate" href="https://www.youtube.com/channel/UCabc"/><author><name>Canal</name></author>
            ${entry("s1", "Corto", "shorts/s1")}${entry("v1", "Programa", "watch?v=v1")}</feed>""",
        )
        assertEquals("Canal", f.title)
        assertEquals("https://www.youtube.com/channel/UCabc", f.link)
        assertEquals(
            listOf(
                FeedEpisode(
                    "yt:video:v1",
                    "Programa",
                    "Notas de Programa",
                    "https://www.youtube.com/watch?v=v1",
                    "",
                    at("2026-12-20T14:00:19Z"),
                    0,
                    0,
                ),
            ),
            f.episodes,
        )
        assertTrue(YouTube.isVideo(f.episodes[0].url))
    }

    @Test fun rejectsOtherDocuments() {
        assertThrows(Exception::class.java) { feed("<html><body>404</body></html>") }
    }
}
