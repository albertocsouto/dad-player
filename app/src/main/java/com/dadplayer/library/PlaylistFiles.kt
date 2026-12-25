package com.dadplayer.library

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Exchanges playlists with other apps as .m3u files. */
class PlaylistFiles(private val context: Context) {
    /** A playlist read from a file. The [name] may be blank. */
    data class ImportedPlaylist(val name: String, val songs: M3u.Found)

    /** Looks for the songs of a file among [tracks]. Null if the file can't be read. */
    suspend fun read(file: Uri, tracks: List<Track>): ImportedPlaylist? = withContext(Dispatchers.IO) {
        val text = runCatching { context.contentResolver.openInputStream(file)?.use { it.readBytes().utf8OrLatin1() } }.getOrNull()
        text?.let { ImportedPlaylist(nameOf(file).substringBeforeLast('.'), M3u.read(it, tracks)) }
    }

    /** Whether the file could be written. */
    suspend fun write(file: Uri, tracks: List<Track>): Boolean = withContext(Dispatchers.IO) {
        runCatching { context.contentResolver.openOutputStream(file)!!.use { it.write(M3u.write(tracks).toByteArray()) } }.isSuccess
    }

    private fun nameOf(file: Uri): String {
        val name = context.contentResolver.query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
        return name ?: file.lastPathSegment.orEmpty()
    }
}
