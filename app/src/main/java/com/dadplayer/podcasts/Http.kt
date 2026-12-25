package com.dadplayer.podcasts

import androidx.annotation.StringRes
import com.dadplayer.R
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 30_000
private const val MAX_REDIRECTS = 10
private const val MAX_TEXT_BYTES = 3_000_000
private const val BUFFER_BYTES = 16_384
private const val IMAGE_LOCKS = 6
private const val TEMPORARY_REDIRECT = 307
private const val PERMANENT_REDIRECT = 308

/** The app's only HTTP client. It needs no library: podcasts only take plain requests. */
object Http {
    const val USER_AGENT = "DadPlayer (Android)"

    class Response(
        val url: String,
        val body: InputStream,
        val etag: String,
        val modified: String,
        private val connection: HttpURLConnection,
    ) : Closeable {
        override fun close() {
            body.close()
            connection.disconnect()
        }
    }

    class HttpError(val code: Int) : IOException("HTTP $code")

    /**
     * Null if nothing has changed since [etag] or [modified]. Follows redirects itself, because `HttpURLConnection` doesn't
     * follow those between http and https.
     */
    fun get(address: String, etag: String = "", modified: String = ""): Response? {
        var url = URL(address)
        repeat(MAX_REDIRECTS) {
            val connection = connect(url, etag, modified)
            when (val code = connection.responseCode) {
                in 200..299 -> return connection.response()

                HttpURLConnection.HTTP_NOT_MODIFIED -> return null.also { connection.disconnect() }

                in REDIRECTS -> {
                    url = URL(url, connection.getHeaderField("Location") ?: throw HttpError(code))
                    connection.disconnect()
                }

                else -> throw HttpError(code).also { connection.disconnect() }
            }
        }
        throw IOException("too many redirects")
    }

    private val REDIRECTS = setOf(
        HttpURLConnection.HTTP_MOVED_PERM,
        HttpURLConnection.HTTP_MOVED_TEMP,
        HttpURLConnection.HTTP_SEE_OTHER,
        TEMPORARY_REDIRECT,
        PERMANENT_REDIRECT,
    )

    private fun connect(url: URL, etag: String, modified: String) = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = READ_TIMEOUT_MS
        instanceFollowRedirects = false
        setRequestProperty("User-Agent", USER_AGENT)
        if (etag.isNotEmpty()) setRequestProperty("If-None-Match", etag)
        if (modified.isNotEmpty()) setRequestProperty("If-Modified-Since", modified)
    }

    private fun HttpURLConnection.response() =
        Response(url.toString(), inputStream, getHeaderField("ETag").orEmpty(), getHeaderField("Last-Modified").orEmpty(), this)

    fun addressAfterRedirects(address: String): String = get(address)!!.use { it.url }

    /** The body as text, truncated at [MAX_TEXT_BYTES]. */
    fun text(address: String): String = get(address)!!.use { response ->
        val text = ByteArrayOutputStream()
        val buffer = ByteArray(BUFFER_BYTES)
        while (text.size() < MAX_TEXT_BYTES) {
            val count = response.body.read(buffer)
            if (count <= 0) break
            text.write(buffer, 0, count)
        }
        text.toString("UTF-8")
    }

    /** A message for the user. */
    @StringRes
    fun explain(error: Exception): Int = when (error) {
        is HttpError -> when (error.code) {
            404, 410 -> R.string.feed_gone
            401, 403 -> R.string.feed_private
            else -> R.string.feed_server_fails
        }

        is UnknownHostException, is java.net.ConnectException, is java.net.NoRouteToHostException -> R.string.feed_no_connection

        is SocketTimeoutException -> R.string.feed_timeout

        is IOException -> R.string.feed_unreachable

        else -> R.string.feed_not_a_podcast
    }

    /** Striped locks: several images download at once, but never the same one twice. */
    private val locks = Array(IMAGE_LOCKS) { Any() }

    fun image(address: String, folder: File): File? = synchronized(locks[address.hashCode().mod(locks.size)]) {
        val file = File(folder, Integer.toHexString(address.hashCode()) + "-" + address.length)
        if (file.exists()) return@synchronized file
        folder.mkdirs()
        val part = File(folder, file.name + ".part")
        runCatching {
            get(address)!!.use { response -> part.outputStream().use { response.body.copyTo(it) } }
            part.renameTo(file)
            file
        }.onFailure { part.delete() }.getOrNull()
    }
}
