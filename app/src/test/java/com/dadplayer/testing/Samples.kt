package com.dadplayer.testing

import java.nio.ByteBuffer
import java.nio.ByteOrder

private const val SAMPLE_RATE = 8_000
private const val BYTES_PER_SAMPLE = 2
private const val HEADER_BYTES = 44

/** A silent song that lasts [seconds]. */
fun silence(seconds: Int): ByteArray {
    val size = SAMPLE_RATE * BYTES_PER_SAMPLE * seconds
    return ByteBuffer.allocate(HEADER_BYTES + size).order(ByteOrder.LITTLE_ENDIAN)
        .put("RIFF".toByteArray()).putInt(HEADER_BYTES - 8 + size)
        .put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1)
        .putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * BYTES_PER_SAMPLE).putShort(BYTES_PER_SAMPLE.toShort()).putShort(16)
        .put("data".toByteArray()).putInt(size)
        .array()
}

/** One of the files in `resources/tags`. */
fun tagged(name: String): ByteArray = FakeWeb::class.java.getResourceAsStream("/tags/$name")!!.readBytes()

/** A podcast feed whose episodes are named after their numbers. */
fun feed(title: String, vararg episodes: Int, about: String = "About $title", image: String = "", link: String = "", notes: Boolean = true) = """
    <rss version="2.0"><channel><title>$title</title><description>$about</description><link>$link</link>
    <image><url>$image</url></image>${episodes.joinToString("") { episode(it, notes) }}</channel></rss>"""

private fun episode(number: Int, hasNotes: Boolean) = """
    <item><title>Episode $number</title><guid>$number</guid><pubDate>${number.toString().padStart(2, '0')} Dec 2026 10:00:00 GMT</pubDate>
    ${if (hasNotes) "<description>Notes $number</description>" else ""}
    <enclosure url="https://audio.example/$number.mp3?from=feed" length="1000" type="audio/mpeg"/></item>"""
