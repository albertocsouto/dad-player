package com.dadplayer.library

import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/** Random access to the bytes of a file, so tag readers can be tested without one. */
interface Bytes {
    val size: Long

    /** Reads up to [n] bytes from [pos], fewer near the end of the file. */
    fun read(pos: Long, n: Int): ByteArray
}

class ArrayBytes(private val bytes: ByteArray) : Bytes {
    override val size get() = bytes.size.toLong()
    override fun read(pos: Long, n: Int): ByteArray =
        if (pos < 0 || pos >= bytes.size) ByteArray(0) else bytes.copyOfRange(pos.toInt(), minOf(size, pos + n).toInt())
}

class ChannelBytes(private val channel: FileChannel) : Bytes {
    override val size: Long = channel.size()
    override fun read(pos: Long, n: Int): ByteArray {
        if (pos < 0 || pos >= size || n <= 0) return ByteArray(0)
        val buffer = ByteBuffer.allocate(minOf(n.toLong(), size - pos).toInt())
        while (buffer.hasRemaining()) {
            if (channel.read(buffer, pos + buffer.position()) <= 0) break
        }
        return buffer.array().copyOf(buffer.position())
    }
}

/** Larger tags are truncated, so a corrupt length can't exhaust the memory. */
internal const val MAX_TAG_SIZE = 16 shl 20

internal fun Bytes.readUpToMax(pos: Long, length: Long) = read(pos, minOf(length, MAX_TAG_SIZE.toLong()).toInt())

internal fun ByteArray.startsWith(text: String, at: Int = 0) =
    size >= at + text.length && text.indices.all { this[at + it] == text[it].code.toByte() }

internal fun ByteArray.latin1(from: Int, length: Int) = String(this, from, minOf(length, size - from), Charsets.ISO_8859_1)
internal fun ByteArray.u8(i: Int) = this[i].toInt() and 0xFF
internal fun ByteArray.u16(i: Int) = (u8(i) shl 8) or u8(i + 1)
internal fun ByteArray.u24(i: Int) = (u8(i) shl 16) or (u8(i + 1) shl 8) or u8(i + 2)
internal fun ByteArray.u32(i: Int) = (u8(i) shl 24) or (u8(i + 1) shl 16) or (u8(i + 2) shl 8) or u8(i + 3)
internal fun ByteArray.u32LittleEndian(i: Int) = u8(i) or (u8(i + 1) shl 8) or (u8(i + 2) shl 16) or (u8(i + 3) shl 24)
internal fun ByteArray.synchsafe(i: Int) = (u8(i) shl 21) or (u8(i + 1) shl 14) or (u8(i + 2) shl 7) or u8(i + 3)
internal fun ByteArray.from(start: Int) = if (start >= size) ByteArray(0) else copyOfRange(start, size)
internal infix fun Int.has(flag: Int) = this and flag != 0

/** For old files that don't say their encoding. Latin-1 text is rarely valid UTF-8, so it's safe to try that first. */
internal fun ByteArray.utf8OrLatin1(): String = try {
    Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(this)).toString()
} catch (_: CharacterCodingException) {
    String(this, Charsets.ISO_8859_1)
}
