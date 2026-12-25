package com.dadplayer.library

import java.io.ByteArrayOutputStream
import java.util.Base64

private const val FRONT_COVER = 3
private const val COMMENTS_BLOCK = 4
private const val PICTURE_BLOCK = 6
private const val PAGE_HEADER_SIZE = 27
private const val FULL_SEGMENT = 255

internal fun vorbisKey(name: String) = when (name) {
    "TITLE" -> TagKey.TITLE
    "ARTIST" -> TagKey.ARTIST
    "ALBUMARTIST", "ALBUM ARTIST", "ALBUM_ARTIST" -> TagKey.ALBUM_ARTIST
    "ALBUM" -> TagKey.ALBUM
    "GENRE" -> TagKey.GENRE
    "DATE", "YEAR", "ORIGINALDATE" -> TagKey.DATE
    "TRACKNUMBER", "TRACK" -> TagKey.TRACK
    "DISCNUMBER", "DISC" -> TagKey.DISC
    "COMPILATION" -> TagKey.COMPILATION
    else -> null
}

/** Reads Vorbis comments, in FLAC and in Ogg (Vorbis and Opus). */
internal class VorbisTags(private val found: FoundTags) {
    fun readFlac(file: Bytes, start: Long) {
        var at = start + 4
        while (at + 4 <= file.size) {
            val header = file.read(at, 4)
            val isLast = header.u8(0) has 0x80
            val type = header.u8(0) and 0x7F
            val length = header.u24(1)
            at += 4
            if (type == COMMENTS_BLOCK) readComments(file.readUpToMax(at, length.toLong()), 0)
            if (type == PICTURE_BLOCK && found.wantPicture) readPicture(file.readUpToMax(at, length.toLong()))
            at += length
            if (isLast) break
        }
    }

    fun readOgg(file: Bytes) {
        val comments = secondPacket(file) ?: return
        when {
            comments.size > 7 && comments[0].toInt() == 3 && comments.startsWith("vorbis", at = 1) -> readComments(comments, 7)
            comments.startsWith("OpusTags") -> readComments(comments, 8)
        }
    }

    /** The comments are the second packet of the first stream, and may span several pages. */
    private fun secondPacket(file: Bytes): ByteArray? {
        var packets = 0
        var packet = ByteArrayOutputStream()
        var firstStream: Int? = null
        var at = 0L
        while (at + PAGE_HEADER_SIZE <= file.size && packet.size() < MAX_TAG_SIZE) {
            val header = file.read(at, PAGE_HEADER_SIZE)
            if (!header.startsWith("OggS")) return null
            val segments = file.read(at + PAGE_HEADER_SIZE, header.u8(26)).map { it.toInt() and 0xFF }
            val bodyStart = at + PAGE_HEADER_SIZE + segments.size
            val stream = header.u32LittleEndian(14)
            if (firstStream == null) firstStream = stream
            if (stream == firstStream) {
                val body = file.read(bodyStart, segments.sum())
                var offset = 0
                for (length in segments) {
                    packet.write(body, offset, minOf(length, body.size - offset))
                    offset += length
                    if (length == FULL_SEGMENT) continue
                    if (++packets == 2) return packet.toByteArray()
                    packet = ByteArrayOutputStream()
                }
            }
            at = bodyStart + segments.sum()
        }
        return null
    }

    private fun readComments(bytes: ByteArray, start: Int) {
        if (start + 4 > bytes.size) return
        val afterVendor = start + 4 + bytes.u32LittleEndian(start)
        if (afterVendor + 4 > bytes.size) return
        var at = afterVendor + 4
        repeat(bytes.u32LittleEndian(afterVendor)) {
            if (at + 4 > bytes.size) return
            val length = bytes.u32LittleEndian(at)
            at += 4
            if (length < 0 || at + length > bytes.size) return
            readComment(String(bytes, at, length, Charsets.UTF_8))
            at += length
        }
    }

    private fun readComment(comment: String) {
        val name = comment.substringBefore('=', "").uppercase()
        val value = comment.substringAfter('=', "")
        if (name != "METADATA_BLOCK_PICTURE") return found.add(vorbisKey(name), value)
        if (found.wantPicture) runCatching { Base64.getMimeDecoder().decode(value) }.onSuccess(::readPicture)
    }

    private fun readPicture(block: ByteArray) {
        if (block.size < 32) return
        val type = block.u32(0)
        val afterMimeType = 8 + block.u32(4)
        if (afterMimeType + 4 > block.size) return
        val afterDescription = afterMimeType + 4 + block.u32(afterMimeType)
        val sizeAt = afterDescription + 16
        if (sizeAt + 4 > block.size) return
        val image = sizeAt + 4
        val length = block.u32(sizeAt)
        val isComplete = length > 0 && image + length <= block.size
        if (isComplete) found.offerPicture(block.copyOfRange(image, image + length), isFront = type == FRONT_COVER)
    }
}
