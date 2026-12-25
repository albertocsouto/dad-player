package com.dadplayer.library

import java.io.ByteArrayOutputStream

private const val FRONT_COVER = 3
private const val HEADER_SIZE = 10
private const val VERSION_1_SIZE = 128

/** Reads ID3v1, at the end of a file, and ID3v2.2 to 2.4, anywhere in it. */
internal class Id3Tags(private val file: Bytes, private val found: FoundTags) {
    private object TagFlags {
        const val UNSYNCHRONISED = 0x80
        const val EXTENDED_HEADER = 0x40
        const val FOOTER = 0x10
    }

    private object FrameFlags3 {
        const val COMPRESSED_OR_ENCRYPTED = 0x00C0
        const val GROUPED = 0x0020
    }

    private object FrameFlags4 {
        const val COMPRESSED_OR_ENCRYPTED = 0x000C
        const val GROUPED = 0x0040
        const val UNSYNCHRONISED = 0x0002
        const val WITH_LENGTH = 0x0001
    }

    /** Reads the tag at [start], if there is one, and returns where it ends. */
    fun readVersion2(start: Long): Long {
        val header = file.read(start, HEADER_SIZE)
        if (header.size < HEADER_SIZE || !header.startsWith("ID3")) return start
        val version = header[3].toInt()
        val flags = header.u8(5)
        val size = header.synchsafe(6)
        val body = start + HEADER_SIZE
        val end = body + size + if (flags has TagFlags.FOOTER) HEADER_SIZE else 0
        if (version !in 2..4) return end
        if (flags has TagFlags.UNSYNCHRONISED && version < 4) {
            val tag = unsynchronise(file.readUpToMax(body, size.toLong()))
            readFrames(ArrayBytes(tag), 0, tag.size.toLong(), version, flags)
        } else {
            readFrames(file, body, body + size, version, flags)
        }
        return end
    }

    private fun readFrames(source: Bytes, start: Long, end: Long, version: Int, tagFlags: Int) {
        var at = start
        if (tagFlags has TagFlags.EXTENDED_HEADER && version >= 3) at += extendedHeaderSize(source.read(start, 4), version) ?: return
        val headerSize = if (version == 2) 6 else 10
        while (at + headerSize <= end) {
            val header = source.read(at, headerSize)
            val isPadding = header.size < headerSize || header[0].toInt() == 0
            if (isPadding) break
            val id = header.latin1(0, if (version == 2) 3 else 4)
            val length = when (version) {
                2 -> header.u24(3)
                3 -> header.u32(4)
                else -> header.synchsafe(4)
            }
            val flags = if (version == 2) 0 else header.u16(8)
            at += headerSize
            if (length <= 0 || at + length > end) break
            if (isWanted(id)) plainFrame(source.readUpToMax(at, length.toLong()), version, flags)?.let { readFrame(id, it, version) }
            at += length
        }
    }

    private fun extendedHeaderSize(size: ByteArray, version: Int): Int? = when {
        size.size < 4 -> null
        version == 3 -> 4 + size.u32(0)
        else -> size.synchsafe(0)
    }

    private fun isPicture(id: String) = id == "APIC" || id == "PIC"
    private fun isUserText(id: String) = id == "TXXX" || id == "TXX"
    private fun isWanted(id: String) = keyOf(id) != null || isUserText(id) || (isPicture(id) && found.wantPicture)

    private fun readFrame(id: String, body: ByteArray, version: Int) {
        when {
            isPicture(id) -> readPicture(body, version)

            isUserText(id) -> {
                val texts = textsIn(body)
                val description = texts.firstOrNull()?.uppercase().orEmpty()
                found.add(vorbisKey(description) ?: keyOf(description), *texts.drop(1).toTypedArray())
            }

            else -> found.add(keyOf(id), *textsIn(body).toTypedArray())
        }
    }

    /** The frame's data with its flags undone, or null if it's compressed or encrypted. */
    private fun plainFrame(raw: ByteArray, version: Int, flags: Int): ByteArray? = when (version) {
        3 -> when {
            flags has FrameFlags3.COMPRESSED_OR_ENCRYPTED -> null
            flags has FrameFlags3.GROUPED -> raw.from(1)
            else -> raw
        }

        4 -> if (flags has FrameFlags4.COMPRESSED_OR_ENCRYPTED) {
            null
        } else {
            val skipped = (if (flags has FrameFlags4.GROUPED) 1 else 0) + (if (flags has FrameFlags4.WITH_LENGTH) 4 else 0)
            raw.from(skipped).let { if (flags has FrameFlags4.UNSYNCHRONISED) unsynchronise(it) else it }
        }

        else -> raw
    }

    private fun keyOf(id: String) = when (id) {
        "TIT2", "TT2" -> TagKey.TITLE
        "TPE1", "TP1" -> TagKey.ARTIST
        "TPE2", "TP2" -> TagKey.ALBUM_ARTIST
        "TALB", "TAL" -> TagKey.ALBUM
        "TCON", "TCO" -> TagKey.GENRE
        "TDRC", "TYER", "TYE", "TDOR", "TORY" -> TagKey.DATE
        "TRCK", "TRK" -> TagKey.TRACK
        "TPOS", "TPA" -> TagKey.DISC
        "TCMP", "TCP" -> TagKey.COMPILATION
        else -> null
    }

    /** The values of a text frame. ID3v2.4 allows several, separated by NUL. */
    private fun textsIn(body: ByteArray): List<String> {
        if (body.isEmpty()) return emptyList()
        return decode(body.from(1), encoding = body[0].toInt())
            .split('\u0000').map { it.replace("\uFEFF", "").trim() }.filter { it.isNotEmpty() }
    }

    private fun decode(bytes: ByteArray, encoding: Int): String = when (encoding) {
        1 -> String(bytes, Charsets.UTF_16)
        2 -> String(bytes, Charsets.UTF_16BE)
        3 -> String(bytes, Charsets.UTF_8)
        else -> String(bytes, Charsets.ISO_8859_1)
    }

    private fun readPicture(body: ByteArray, version: Int) {
        if (body.size < 4) return
        val usesTwoBytes = body[0].toInt() in 1..2
        val afterFormat = if (version == 2) 4 else endOfText(body, 1, usesTwoBytes = false)
        if (afterFormat >= body.size) return
        val type = body.u8(afterFormat)
        val image = endOfText(body, afterFormat + 1, usesTwoBytes)
        if (image <= body.size) found.offerPicture(body.from(image), isFront = type == FRONT_COVER)
    }

    /** The position after a NUL-terminated text. */
    private fun endOfText(bytes: ByteArray, start: Int, usesTwoBytes: Boolean): Int {
        var at = start
        if (usesTwoBytes) {
            while (at + 1 < bytes.size && (bytes[at].toInt() != 0 || bytes[at + 1].toInt() != 0)) at += 2
            return at + 2
        }
        while (at < bytes.size && bytes[at].toInt() != 0) at++
        return at + 1
    }

    private fun unsynchronise(bytes: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(bytes.size)
        var i = 0
        while (i < bytes.size) {
            out.write(bytes[i].toInt())
            if (bytes[i] == 0xFF.toByte() && i + 1 < bytes.size && bytes[i + 1].toInt() == 0) i++
            i++
        }
        return out.toByteArray()
    }

    fun readVersion1() {
        if (file.size < VERSION_1_SIZE) return
        val tag = file.read(file.size - VERSION_1_SIZE, VERSION_1_SIZE)
        if (!tag.startsWith("TAG")) return
        fun field(from: Int, length: Int) = TagReader.clean(tag.latin1(from, length).substringBefore('\u0000'))
        val hasTrack = tag[125].toInt() == 0 && tag[126].toInt() != 0
        found.fallback = Tags(
            title = field(3, 30),
            artist = field(33, 30),
            album = field(63, 30),
            year = field(93, 4)?.let(TagReader::year),
            track = if (hasTrack) tag.u8(126) else null,
            genre = GENRE_NAMES.getOrNull(tag.u8(127)),
        )
    }
}
