package com.dadplayer.podcasts

import org.junit.Assert.assertEquals
import org.junit.Test

class WebPageTest {
    @Test fun readsTheMetadataOfAPage() {
        val page = """<html><head><link rel="canonical" href="https://a.es"><link rel="alternate" type="application/rss+xml" title="RSS" href="https://a.es/f?a=1&amp;b=2">
            <meta property="og:image" content="https://a.es/i.jpg"><meta property="og:description" content="Dos &amp; tres"></head></html>"""
        assertEquals("https://a.es/f?a=1&b=2", WebPage(page).feed)
        assertEquals(null, WebPage("<html><link rel='stylesheet' href='x.css'></html>").feed)
        assertEquals("https://a.es/i.jpg", WebPage(page).image)
        assertEquals("", WebPage("<html></html>").description)
    }
}
