package com.dadplayer.podcasts

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class OpmlTest {
    private fun list(xml: String) = Opml.read(xml.byteInputStream())

    @Test fun readsListsWithFolders() {
        val subs = list(
            """<?xml version='1.0' encoding='UTF-8' standalone='no' ?>
            <opml version="2.0"><head><title>Subscriptions</title><dateCreated>22 Dec 26 10:00:00 +0100</dateCreated></head><body>
            <outline text="Nadie sabe nada" title="Nadie sabe nada" type="rss" xmlUrl="https://ejemplo.es/nsn.xml?a=1&amp;b=2" htmlUrl="https://ejemplo.es" />
            <outline text="Local" title="Local" xmlUrl="local:content://x" />
            <outline text="Carpeta"><outline text="Otro ñ" xmlUrl="http://otro.org/feed" /></outline>
            <outline text="Repetido" xmlUrl="https://otro.org/feed/" /><outline xmlUrl="https://sin.titulo/feed" /></body></opml>""",
        )
        assertEquals(
            listOf(
                "https://ejemplo.es/nsn.xml?a=1&b=2" to "Nadie sabe nada",
                "http://otro.org/feed" to "Otro ñ",
                "https://sin.titulo/feed" to "sin.titulo/feed",
            ),
            subs.map { it.url to it.title },
        )
    }

    @Test fun rejectsOtherDocuments() {
        assertThrows(Exception::class.java) { list("<rss><channel/></rss>") }
        assertThrows(Exception::class.java) { list("hola") }
        assertThrows(Exception::class.java) { list("<opml><body/></opml>") }
    }
}
