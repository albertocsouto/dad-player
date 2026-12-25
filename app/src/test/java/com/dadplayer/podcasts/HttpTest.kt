package com.dadplayer.podcasts

import com.dadplayer.R
import com.dadplayer.testing.AppTest
import com.dadplayer.testing.FakeWeb
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val PAGE = "https://site.example/page"

class HttpTest : AppTest() {
    @Test fun followsRedirectsBetweenHttpAndHttps() {
        FakeWeb.redirect("http://old.example/a", "https://site.example/b")
        FakeWeb.redirect("https://site.example/b", "/page")
        FakeWeb.publish(PAGE, "hello")
        assertEquals("hello", Http.text("http://old.example/a"))
        assertEquals(PAGE, Http.addressAfterRedirects("http://old.example/a"))
    }

    @Test fun givesUpOnRedirectsThatGoNowhere() {
        FakeWeb.redirect(PAGE, PAGE)
        assertEquals("too many redirects", assertThrows(IOException::class.java) { Http.get(PAGE) }.message)
        FakeWeb.publish(PAGE, code = 301)
        assertEquals(301, assertThrows(Http.HttpError::class.java) { Http.get(PAGE) }.code)
    }

    @Test fun asksOnlyForWhatHasChanged() {
        FakeWeb.publish(PAGE, code = 304)
        assertNull(Http.get(PAGE, etag = "e1", modified = "yesterday"))
        val request = FakeWeb.requestsTo(PAGE).single()
        assertEquals("e1", request.getRequestProperty("If-None-Match"))
        assertEquals("yesterday", request.getRequestProperty("If-Modified-Since"))
    }

    @Test fun cutsEndlessTexts() {
        FakeWeb.publish(PAGE, ByteArray(4_000_000) { 'a'.code.toByte() })
        assertTrue(Http.text(PAGE).length in 3_000_000..3_100_000)
    }

    @Test fun explainsWhatFailed() {
        val explanations = mapOf(
            Http.HttpError(404) to R.string.feed_gone,
            Http.HttpError(403) to R.string.feed_private,
            Http.HttpError(500) to R.string.feed_server_fails,
            UnknownHostException() to R.string.feed_no_connection,
            ConnectException() to R.string.feed_no_connection,
            SocketTimeoutException() to R.string.feed_timeout,
            IOException() to R.string.feed_unreachable,
            IllegalArgumentException() to R.string.feed_not_a_podcast,
        )
        explanations.forEach { (error, text) -> assertEquals(error.toString(), text, Http.explain(error)) }
    }

    @Test fun anImageThatFailsLeavesNoFile() {
        val folder = File(app.cacheDir, "images")
        FakeWeb.publish(PAGE, code = 500)
        assertNull(Http.image(PAGE, folder))
        assertEquals(emptyList<File>(), folder.listFiles()!!.toList())
    }
}
