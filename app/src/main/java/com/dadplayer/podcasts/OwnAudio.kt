package com.dadplayer.podcasts

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import com.dadplayer.R
import com.dadplayer.attempt
import com.dadplayer.library.AudioFiles
import com.dadplayer.library.DocPaths
import com.dadplayer.library.FileRow
import com.dadplayer.library.Library
import com.dadplayer.library.ROWS_PER_QUERY
import com.dadplayer.library.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Android keeps up to 512 grants per app and drops the oldest ones, the music folders', to make room for new ones. */
private const val MAX_GRANTS = 480
private const val FILES_PER_BATCH = 32

/** The user's own audio as podcasts: one for each folder, plus one for the files chosen one by one. Nothing is copied. */
class OwnAudio(private val context: Context, private val library: Library, private val dao: PodcastDao) {
    private val resolver = context.contentResolver
    private val reader = AudioFiles(context)
    private val updateLock = Mutex()
    private val Podcast.folder get() = url.removePrefix(LOCAL_SCHEME).toUri()

    /** Adds files to the podcast of individual files. Returns a message for the user. */
    suspend fun addFiles(chosen: List<Uri>): String = withContext(Dispatchers.IO) {
        updateLock.withLock {
            val known = dao.episodesOf(INDIVIDUAL_FILES_ID).mapTo(HashSet()) { it.url }
            val new = chosen.filter { it.toString() !in known }
            if (new.isEmpty()) return@withContext context.getString(R.string.files_already_there)
            val room = (MAX_GRANTS - resolver.persistedUriPermissions.size).coerceAtLeast(0)
            val files = new.take(room).filter(::keepAccess).mapNotNull(reader::find)
            if (files.isNotEmpty() && dao.podcast(INDIVIDUAL_FILES_ID) == null) dao.put(listOf(podcastOfChosenFiles()))
            put(files, INDIVIDUAL_FILES_ID)
            val added = context.resources.getQuantityString(R.plurals.files_added, files.size, files.size)
            when {
                new.size > room -> added + context.getString(R.string.files_no_room)
                files.size < new.size -> added + context.getString(R.string.files_unreadable)
                else -> added
            }
        }
    }

    private fun podcastOfChosenFiles() = Podcast(
        INDIVIDUAL_FILES_ID,
        INDIVIDUAL_FILES,
        context.getString(R.string.my_audio),
        named = true,
        opened = System.currentTimeMillis(),
    )

    /** Turns a folder into a podcast, and takes it out of the music library. Returns a message for the user. */
    suspend fun addFolder(folder: Uri): String = withContext(Dispatchers.IO) {
        val url = LOCAL_SCHEME + folder
        val id = DocPaths.stableId("podcast $url")
        if (dao.podcast(id) != null) return@withContext context.getString(R.string.folder_already_there)
        library.convertToPodcast(folder)
        val path = library.label(folder)
        val name = path.substringAfterLast("› ")
        dao.put(listOf(refresh(Podcast(id, url, name, author = path, named = true, opened = System.currentTimeMillis()))))
        when (val count = dao.episodesOf(id).size) {
            0 -> context.getString(R.string.folder_added_empty, name)
            else -> context.resources.getQuantityString(R.plurals.folder_added, count, name, count)
        }
    }

    /** Forgets an individual file, which stays on the phone. */
    suspend fun removeFile(row: EpisodeRow) {
        releaseAccess(row.episode.url)
        forget(listOf(row.id))
        if (dao.episodesOf(INDIVIDUAL_FILES_ID).isEmpty()) dao.delete(INDIVIDUAL_FILES_ID)
    }

    /** Releases the access to a podcast's files, which stay on the phone. */
    suspend fun releaseFiles(podcast: Podcast) {
        if (podcast.id == INDIVIDUAL_FILES_ID) {
            dao.episodesOf(podcast.id).forEach { releaseAccess(it.url) }
        } else {
            library.restoreFromPodcast(podcast.folder)
        }
    }

    /** Updates a podcast with the files added or deleted since the last time. */
    suspend fun refresh(podcast: Podcast): Podcast = updateLock.withLock {
        when {
            podcast.id == INDIVIDUAL_FILES_ID -> podcast.also { forgetDeletedFiles() }
            reader.exists(podcast.folder) -> refreshFolder(podcast)
            else -> podcast.copy(problem = context.getString(R.string.folder_unreadable))
        }
    }

    private suspend fun forgetDeletedFiles() {
        val deleted = dao.episodesOf(INDIVIDUAL_FILES_ID).filter { isDeleted(it.url.toUri()) }
        deleted.forEach { releaseAccess(it.url) }
        forget(deleted.map { it.id })
    }

    private suspend fun refreshFolder(podcast: Podcast): Podcast {
        val files = reader.walk(podcast.folder)
        val known = dao.episodesOf(podcast.id).associateBy { it.id }
        put(files.filter { it.differsFrom(known[it.episodeId(podcast.id)]) }, podcast.id)
        forget((known.keys - files.mapTo(HashSet()) { it.episodeId(podcast.id) }).toList())
        val cover = files.firstOrNull { it.cover.isNotEmpty() }?.cover.orEmpty()
        return podcast.copy(problem = "", image = cover, refreshed = System.currentTimeMillis())
    }

    private fun FileRow.differsFrom(known: Episode?) =
        known == null || known.size != size || known.published != modified || known.image != cover

    private fun FileRow.episodeId(podcast: Long) = Feeds.episodeId(podcast, id.toString())

    private suspend fun put(files: List<FileRow>, podcast: Long) = coroutineScope {
        for (batch in files.chunked(FILES_PER_BATCH)) {
            val read = batch.map { file -> async(Dispatchers.IO) { file to reader.read(file) } }.awaitAll()
            dao.putEpisodes(read.map { (file, track) -> episode(podcast, file, track) })
            dao.putNotes(read.map { (file, track) -> Notes(file.episodeId(podcast), notes(file, track)) })
        }
    }

    private fun episode(podcast: Long, file: FileRow, track: Track) =
        Episode(file.episodeId(podcast), podcast, track.title, file.uri, file.cover, published = file.modified, track.durationMs, file.size)

    private fun notes(file: FileRow, track: Track): String {
        val folderName = file.folder.trimEnd('/').substringAfterLast('/')
        val albumInItsTags = track.album.takeIf { it != folderName }.orEmpty()
        val about = listOf(track.artist, albumInItsTags).filter { it.isNotBlank() }.joinToString(" · ")
        return listOf(about, context.getString(R.string.file_named, file.fileName)).filter { it.isNotEmpty() }.joinToString("\n")
    }

    private suspend fun forget(ids: List<Long>) = ids.chunked(ROWS_PER_QUERY).forEach {
        dao.deleteNotes(it)
        dao.deleteEpisodes(it)
    }

    private fun keepAccess(file: Uri) =
        runCatching { resolver.takePersistableUriPermission(file, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess

    private fun releaseAccess(url: String) {
        attempt { resolver.releasePersistableUriPermission(url.toUri(), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    /** Whether a file has really been deleted. On a card or in the cloud it may just be out of reach. */
    private fun isDeleted(file: Uri): Boolean {
        val isOnInternalStorage = when (file.authority) {
            "com.android.externalstorage.documents" -> DocumentsContract.getDocumentId(file).startsWith("primary:")
            "com.android.providers.downloads.documents", "com.android.providers.media.documents" -> true
            else -> false
        }
        return isOnInternalStorage && reader.find(file) == null
    }
}
