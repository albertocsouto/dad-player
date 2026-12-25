package com.dadplayer.library

/** Localised names for music without tags. */
data class FallbackNames(
    val unknownArtist: String = "Unknown artist",
    val variousArtists: String = "Various artists",
    val noGenre: String = "No genre",
    val noAlbum: String = "No album",
)

data class Album(
    val key: String,
    val title: String,
    val artist: String,
    val year: Int,
    val tracks: List<Track>,
    val hasVariousArtists: Boolean = false,
) {
    val artistKey get() = artist.simplified()
    val cover get() = tracks.first()
    val discs get() = tracks.map { it.disc.coerceAtLeast(1) }.distinct().size
}

data class Artist(val key: String, val name: String, val albums: List<Album>) {
    val tracks get() = albums.flatMap { it.tracks }
    val cover get() = albums.first().cover
}

data class Genre(val key: String, val name: String, val tracks: List<Track>)

data class Folder(val path: String, val tracks: List<Track>) {
    val name get() = lastSegment(path).ifBlank { path }
    val parent get() = path.trimEnd('/').substringBeforeLast('/', "")
}

data class Results(val albums: List<Album>, val artists: List<Artist>, val songs: List<Track>) {
    val isEmpty get() = albums.isEmpty() && artists.isEmpty() && songs.isEmpty()
}

/**
 * Identifies the album of a track. With an album artist, that artist and the album's name are enough, wherever the files
 * are. Without one, only files in the same folder count as the same album.
 */
val Track.albumKey
    get() =
        if (albumArtist.isNotBlank()) {
            "a|${albumArtist.simplified()}|${album.simplified()}"
        } else {
            "f|${folderOfAllDiscs(folder)}|${album.simplified()}"
        }

private val DISC_FOLDER = Regex("""(?i)^(cd|dis[ck]o?)\s*\d+$""")

private fun folderOfAllDiscs(folder: String): String {
    val isOneDisc = DISC_FOLDER.matches(lastSegment(folder))
    return if (isOneDisc) folder.trimEnd('/').substringBeforeLast('/', "") + "/" else folder
}
