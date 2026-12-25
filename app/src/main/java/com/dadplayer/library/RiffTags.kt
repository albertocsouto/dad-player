package com.dadplayer.library

private const val CHUNK_HEADER_SIZE = 8
private const val FIRST_CHUNK = 12L

/** Reads the INFO list of a WAV file, and its ID3 chunk if it has one. */
internal class RiffTags(private val file: Bytes, private val found: FoundTags) {
    fun read() {
        var at = FIRST_CHUNK
        while (at + CHUNK_HEADER_SIZE <= file.size) {
            val header = file.read(at, CHUNK_HEADER_SIZE)
            val length = header.u32LittleEndian(4).toLong() and 0xFFFFFFFFL
            val body = at + CHUNK_HEADER_SIZE
            when (header.latin1(0, 4)) {
                "LIST" -> if (file.read(body, 4).startsWith("INFO")) readInfo(body + 4, body + length)
                "id3 ", "ID3 " -> Id3Tags(file, found).readVersion2(body)
            }
            at = body + padded(length)
        }
    }

    private fun readInfo(start: Long, end: Long) {
        var at = start
        while (at + CHUNK_HEADER_SIZE <= end) {
            val header = file.read(at, CHUNK_HEADER_SIZE)
            val length = header.u32LittleEndian(4)
            if (length !in 0..MAX_TAG_SIZE) return
            val key = keyOf(header.latin1(0, 4))
            if (key != null) found.add(key, file.read(at + CHUNK_HEADER_SIZE, length).utf8OrLatin1().substringBefore('\u0000'))
            at += CHUNK_HEADER_SIZE + padded(length.toLong())
        }
    }

    private fun padded(length: Long) = length + (length and 1)

    private fun keyOf(id: String) = when (id) {
        "INAM" -> TagKey.TITLE
        "IART" -> TagKey.ARTIST
        "IPRD" -> TagKey.ALBUM
        "IGNR" -> TagKey.GENRE
        "ICRD" -> TagKey.DATE
        "IPRT", "ITRK" -> TagKey.TRACK
        else -> null
    }
}
