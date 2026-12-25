package com.dadplayer.library

import java.net.URLDecoder

/** Reads and writes playlist files, to exchange playlists with other apps. */
object M3u {
    /** The songs of a file that are in the library, and how many are [missing]. */
    data class Found(val trackIds: List<Long>, val missing: Int)

    /** Matches songs by file name and, if several share it, by the folders above it. */
    fun read(text: String, tracks: List<Track>): Found {
        val tracksByFileName = tracks.groupBy { it.fileName.lowercase() }
        val matches = pathsIn(text).map { path ->
            val folders = path.dropLast(1)
            tracksByFileName[path.lastOrNull()?.lowercase()].orEmpty().maxByOrNull { sharedFolders(it.folder, folders) }
        }
        return Found(PlaylistEdits.add(emptyList(), matches.mapNotNull { it?.id }), missing = matches.count { it == null })
    }

    /** Paths may be absolute, relative, from Windows or `file://` URIs. */
    private fun pathsIn(text: String): List<List<String>> = text.lines()
        .map { it.trim().removePrefix(BYTE_ORDER_MARK) }
        .filter { it.isNotEmpty() && !it.startsWith("#") }
        .map { line -> decoded(line).replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." && it != ".." } }

    private fun decoded(line: String) =
        runCatching { URLDecoder.decode(line.removePrefix("file://").replace("+", "%2B"), "UTF-8") }.getOrDefault(line)

    /** How many parent folders match, starting from the innermost. */
    private fun sharedFolders(folder: String, others: List<String>): Int {
        val fromTheFileUp = folder.lowercase().split('/').filter { it.isNotEmpty() }.asReversed()
        return fromTheFileUp.zip(others.map { it.lowercase() }.asReversed()).takeWhile { (a, b) -> a == b }.size
    }

    /** Writes full paths on the main storage. */
    fun write(tracks: List<Track>): String = buildString {
        appendLine("#EXTM3U")
        for (track in tracks) {
            val name = listOf(track.artist, track.title).filter { it.isNotBlank() }.joinToString(" - ")
            appendLine("#EXTINF:${track.durationMs / 1000},$name")
            appendLine("$MAIN_STORAGE/${track.folder}${track.fileName}")
        }
    }

    private const val BYTE_ORDER_MARK = "\uFEFF"
    private const val MAIN_STORAGE = "/storage/emulated/0"
}
