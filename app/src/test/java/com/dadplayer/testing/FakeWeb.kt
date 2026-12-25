package com.dadplayer.testing

import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLConnection
import java.net.URLStreamHandler
import java.net.URLStreamHandlerFactory
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** The internet of the tests, with only the addresses they publish. The rest fail as they do without a connection. */
object FakeWeb : URLStreamHandlerFactory {
    private class Answer(val code: Int, val body: ByteArray, val headers: Map<String, String>, val failure: IOException?)

    private val answers = ConcurrentHashMap<String, Answer>()
    private val requests = CopyOnWriteArrayList<URLConnection>()

    init {
        URL.setURLStreamHandlerFactory(this)
    }

    fun disconnect() {
        answers.clear()
        requests.clear()
    }

    fun publish(address: String, body: ByteArray, code: Int = 200, headers: Map<String, String> = emptyMap()) {
        answers[address] = Answer(code, body, headers, failure = null)
    }

    fun publish(address: String, body: String = "", code: Int = 200, headers: Map<String, String> = emptyMap()) = publish(address, body.toByteArray(), code, headers)

    fun redirect(from: String, to: String) = publish(from, code = 302, headers = mapOf("Location" to to))

    fun fail(address: String, failure: IOException) {
        answers[address] = Answer(0, ByteArray(0), emptyMap(), failure)
    }

    fun requestsTo(address: String) = requests.filter { it.url.toString() == address }

    override fun createURLStreamHandler(protocol: String): URLStreamHandler? = if (protocol == "http" || protocol == "https") Handler else null

    private object Handler : URLStreamHandler() {
        override fun openConnection(url: URL): URLConnection = Connection(url).also { requests += it }
    }

    private class Connection(url: URL) : HttpURLConnection(url) {
        private val answer by lazy {
            val found = answers[url.toString()] ?: throw UnknownHostException(url.host)
            found.failure?.let { throw it }
            found
        }

        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = answer.code
        override fun getInputStream(): InputStream = ByteArrayInputStream(answer.body)
        override fun getContentLengthLong() = answer.body.size.toLong()
        override fun getHeaderField(name: String) = answer.headers[name]
        override fun getHeaderFields(): Map<String, List<String>> = answer.headers.mapValues { listOf(it.value) }
    }
}
