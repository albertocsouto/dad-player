package com.dadplayer.library

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * An audio file. Empty strings and zeros mean "unknown".
 *
 * @property id the file's [DocPaths.stableId], or a negative id for podcast episodes.
 * @property folder a path like "Music/Band/Album/".
 * @property cover the URI of an image outside the file, if there is one.
 */
@Entity(tableName = "tracks")
data class Track(
    @PrimaryKey val id: Long,
    val title: String,
    val artist: String = "",
    val albumArtist: String = "",
    val album: String = "",
    val genre: String = "",
    val year: Int = 0,
    val track: Int = 0,
    val disc: Int = 0,
    val compilation: Boolean = false,
    val durationMs: Long = 0,
    val folder: String = "",
    val fileName: String = "",
    val size: Long = 0,
    val modified: Long = 0,
    val uri: String = "",
    val cover: String = "",
)

/** A file found in a granted folder. [tags] come from Android and fill in what [TagReader] doesn't find. */
data class FileRow(
    val id: Long,
    val uri: String,
    val fileName: String,
    val folder: String,
    val size: Long,
    val modified: Long,
    val cover: String = "",
    val durationMs: Long = 0,
    val tags: Tags = Tags(),
)

fun track(row: FileRow, ownTags: Tags): Track {
    val t = ownTags.orElse(row.tags)
    return Track(
        id = row.id,
        title = t.title ?: row.fileName.substringBeforeLast('.').ifBlank { row.fileName },
        artist = t.artist.orEmpty(),
        albumArtist = t.albumArtist.orEmpty(),
        album = t.album ?: lastSegment(row.folder),
        genre = t.genre.orEmpty(),
        year = t.year ?: 0,
        track = t.track ?: 0,
        disc = t.disc ?: 0,
        compilation = t.compilation,
        durationMs = row.durationMs,
        folder = row.folder,
        fileName = row.fileName,
        size = row.size,
        modified = row.modified,
        uri = row.uri,
        cover = row.cover,
    )
}

internal fun lastSegment(path: String) = path.trimEnd('/').substringAfterLast('/')
