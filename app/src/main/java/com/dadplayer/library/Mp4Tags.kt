package com.dadplayer.library

import java.nio.ByteBuffer

private const val TYPE_AND_LOCALE_SIZE = 8

/** Reads the iTunes tags in the "moov.udta.meta.ilst" atom of an MP4. */
internal class Mp4Tags(private val file: Bytes, private val found: FoundTags) {
    private class Atom(val type: String, val body: Long, val end: Long)

    fun read() {
        val movie = atomsIn(0, file.size).named("moov")
        val meta = movie?.child("udta")?.child("meta") ?: return
        val list = atomsIn(meta.body + versionSize(meta), meta.end).named("ilst") ?: return
        for (item in atomsIn(list.body, list.end)) {
            if (isWanted(item.type)) atomsIn(item.body, item.end).filter { it.type == "data" }.forEach { readValue(item.type, it) }
        }
    }

    /** The "meta" atom starts with a version in MP4, but not in old QuickTime files. */
    private fun versionSize(meta: Atom) = if (file.read(meta.body + 4, 4).startsWith("hdlr")) 0 else 4

    private fun atomsIn(start: Long, end: Long) = sequence {
        var at = start
        while (at + 8 <= end) {
            val header = file.read(at, 16)
            if (header.size < 8) break
            val shortSize = header.u32(0).toLong() and 0xFFFFFFFFL
            val hasLongSize = shortSize == 1L && header.size >= 16
            val headerSize = if (hasLongSize) 16 else 8
            val size = when {
                hasLongSize -> ByteBuffer.wrap(header, 8, 8).long
                shortSize == 0L -> end - at
                else -> shortSize
            }
            if (size < headerSize) break
            yield(Atom(header.latin1(4, 4), at + headerSize, minOf(at + size, end)))
            at += size
        }
    }

    private fun Sequence<Atom>.named(type: String) = firstOrNull { it.type == type }
    private fun Atom.child(type: String) = atomsIn(body, end).named(type)

    private fun isWanted(type: String) = keyOf(type) != null || type == "gnre" || (type == "covr" && found.wantPicture)

    private fun readValue(type: String, data: Atom) {
        val length = (data.end - data.body - TYPE_AND_LOCALE_SIZE).toInt()
        if (length !in 0..MAX_TAG_SIZE) return
        val value = file.read(data.body + TYPE_AND_LOCALE_SIZE, length)
        when (type) {
            "covr" -> found.offerPicture(value, isFront = true)
            "trkn", "disk" -> if (value.size >= 4) found.add(keyOf(type), value.u16(2).toString())
            "cpil" -> if (value.isNotEmpty()) found.add(TagKey.COMPILATION, if (value[0].toInt() != 0) "1" else "0")
            "gnre" -> if (value.size >= 2) GENRE_NAMES.getOrNull(value.u16(0) - 1)?.let { found.add(TagKey.GENRE, it) }
            else -> found.add(keyOf(type), String(value, Charsets.UTF_8))
        }
    }

    private fun keyOf(type: String) = when (type) {
        "©nam" -> TagKey.TITLE
        "©ART" -> TagKey.ARTIST
        "aART" -> TagKey.ALBUM_ARTIST
        "©alb" -> TagKey.ALBUM
        "©gen" -> TagKey.GENRE
        "©day" -> TagKey.DATE
        "trkn" -> TagKey.TRACK
        "disk" -> TagKey.DISC
        "cpil" -> TagKey.COMPILATION
        else -> null
    }
}
