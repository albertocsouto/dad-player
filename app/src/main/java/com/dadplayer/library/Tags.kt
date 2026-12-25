package com.dadplayer.library

/** The tags the app uses. Null means the file doesn't have them. */
data class Tags(
    val title: String? = null,
    val artist: String? = null,
    val albumArtist: String? = null,
    val album: String? = null,
    val genre: String? = null,
    val year: Int? = null,
    val track: Int? = null,
    val disc: Int? = null,
    val compilation: Boolean = false,
) {
    fun orElse(other: Tags) = Tags(
        title ?: other.title, artist ?: other.artist, albumArtist ?: other.albumArtist, album ?: other.album,
        genre ?: other.genre, year ?: other.year, track ?: other.track, disc ?: other.disc,
        compilation || other.compilation,
    )
}

internal enum class TagKey { TITLE, ARTIST, ALBUM_ARTIST, ALBUM, GENRE, DATE, TRACK, DISC, COMPILATION }

/** Collects what the readers of each format find, in any order. */
internal class FoundTags(val wantPicture: Boolean) {
    private val values = LinkedHashMap<TagKey, MutableList<String>>()
    private var pictureIsFront = false
    var picture: ByteArray? = null
        private set
    var fallback: Tags? = null

    fun add(key: TagKey?, vararg texts: String) {
        if (key == null) return
        texts.mapNotNull(TagReader::clean).forEach { values.getOrPut(key) { mutableListOf() }.add(it) }
    }

    fun offerPicture(data: ByteArray, isFront: Boolean) {
        val isBetter = picture == null || (isFront && !pictureIsFront)
        if (data.isEmpty() || !isBetter) return
        picture = data
        pictureIsFront = isFront
    }

    private fun first(key: TagKey) = values[key]?.firstOrNull()
    private fun all(key: TagKey) = values[key]?.distinct()?.joinToString("; ")

    fun tags(): Tags {
        val found = Tags(
            title = first(TagKey.TITLE),
            artist = all(TagKey.ARTIST),
            albumArtist = all(TagKey.ALBUM_ARTIST),
            album = first(TagKey.ALBUM),
            genre = values[TagKey.GENRE]?.flatMap(TagReader::genres)?.distinct()?.joinToString("; ")?.ifEmpty { null },
            year = first(TagKey.DATE)?.let(TagReader::year),
            track = first(TagKey.TRACK)?.let(TagReader::number),
            disc = first(TagKey.DISC)?.let(TagReader::number),
            compilation = first(TagKey.COMPILATION)?.let { it == "1" || it.equals("true", ignoreCase = true) } ?: false,
        )
        return fallback?.let(found::orElse) ?: found
    }
}

/**
 * Reads tags directly from the file: ID3v1 and ID3v2.2 to 2.4 (MP3, WAV), Vorbis comments (FLAC, Ogg Vorbis, Opus), MP4
 * atoms (M4A, AAC) and RIFF INFO (WAV). Only the metadata is read, never the audio.
 *
 * It exists because Android's `MediaMetadataRetriever` misses some of them, such as WAV tags and the Vorbis `DATE`.
 */
object TagReader {
    fun read(file: Bytes): Tags = runCatching { scan(file, wantPicture = false).tags() }.getOrDefault(Tags())

    /** The embedded cover as an encoded image, preferring the front cover. */
    fun picture(file: Bytes): ByteArray? = runCatching { scan(file, wantPicture = true).picture }.getOrNull()

    private fun scan(file: Bytes, wantPicture: Boolean): FoundTags {
        val found = FoundTags(wantPicture)
        val head = file.read(0, 12)
        when {
            head.startsWith("ID3") -> {
                val end = Id3Tags(file, found).readVersion2(0)
                if (file.read(end, 4).startsWith("fLaC")) VorbisTags(found).readFlac(file, end) else Id3Tags(file, found).readVersion1()
            }

            head.startsWith("fLaC") -> VorbisTags(found).readFlac(file, 0)

            head.startsWith("OggS") -> VorbisTags(found).readOgg(file)

            head.startsWith("ftyp", at = 4) -> Mp4Tags(file, found).read()

            head.startsWith("RIFF") && head.startsWith("WAVE", at = 8) -> RiffTags(file, found).read()

            else -> Id3Tags(file, found).readVersion1()
        }
        return found
    }

    /** Trims [text]. Null if it's blank or a placeholder. */
    fun clean(text: String?): String? {
        val trimmed = text?.replace('\u0000', ' ')?.trim() ?: return null
        return trimmed.takeUnless { it.isEmpty() || it.equals("<unknown>", ignoreCase = true) }
    }

    /** "2003-05-01", "2003" → 2003. */
    fun year(text: String): Int? = Regex("""\d{4}""").find(text)?.value?.toInt()?.takeIf { it > 0 }

    /** "3/12", "03" → 3. Null for zero, which means unknown. */
    fun number(text: String): Int? = Regex("""^\s*(\d+)""").find(text)?.groupValues?.get(1)?.toIntOrNull()?.takeIf { it > 0 }

    /** The genre names in a tag, which may be "(17)", "17", "(17)Rock" or "Rock; Pop". */
    fun genres(text: String): List<String> = text.split(';').mapNotNull { part ->
        val value = part.trim()
        val numbered = Regex("""^\((\d+)\)(.*)$""").find(value)
        when {
            numbered != null -> clean(numbered.groupValues[2]) ?: GENRE_NAMES.getOrNull(numbered.groupValues[1].toInt())
            value.isNotEmpty() && value.all(Char::isDigit) -> GENRE_NAMES.getOrNull(value.toInt())
            value == "(RX)" || value == "RX" -> "Remix"
            value == "(CR)" || value == "CR" -> "Cover"
            else -> clean(value)
        }
    }
}
