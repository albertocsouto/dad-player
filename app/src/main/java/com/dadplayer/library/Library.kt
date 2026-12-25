package com.dadplayer.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.edit
import com.dadplayer.R
import com.dadplayer.attempt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Increase it when [TagReader] improves, to read every file again. */
private const val TAGS_VERSION = 1

private const val FILES_PER_BATCH = 32
private const val STALE_AFTER_MS = 5 * 60_000L

/** The music in the folders the user granted through Android's folder picker. */
class Library(private val context: Context, private val db: Db, private val scope: CoroutineScope) {
    private val resolver = context.contentResolver
    private val prefs = context.getSharedPreferences("library", Context.MODE_PRIVATE)
    private val files = AudioFiles(context)
    private val names = FallbackNames(
        unknownArtist = context.getString(R.string.unknown_artist),
        variousArtists = context.getString(R.string.various_artists),
        noGenre = context.getString(R.string.no_genre),
        noAlbum = context.getString(R.string.no_album),
    )

    private val _index = MutableStateFlow<Index?>(null)

    /** Null until the saved library has loaded. */
    val index: StateFlow<Index?> = _index.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    private val _kidsFolders = MutableStateFlow(savedSet(KIDS_KEY))
    val kidsFolders: StateFlow<Set<String>> = _kidsFolders.asStateFlow()

    private var podcastFolderIds = savedSet(PODCASTS_KEY)
    private var formerMusicFolderIds = savedSet(FORMER_MUSIC_KEY)

    private val _folders = MutableStateFlow(musicFolders())

    /** As tree URIs. */
    val folders: StateFlow<List<Uri>> = _folders.asStateFlow()

    private val scanLock = Mutex()
    private var currentScan: Job? = null
    private var lastScanAt = 0L

    init {
        scope.launch {
            combine(db.tracks().all(), _kidsFolders, ::Pair).collect { (tracks, kidsFolders) ->
                _index.value = withContext(Dispatchers.Default) { Index(tracks, kidsFolders, names) }
            }
        }
    }

    private fun savedSet(key: String) = prefs.getStringSet(key, emptySet())!!.toSet()

    private val Uri.folderId get() = DocumentsContract.getTreeDocumentId(this)

    private fun musicFolders() = resolver.persistedUriPermissions
        .filter { it.isReadPermission && DocumentsContract.isTreeUri(it.uri) }
        .map { it.uri }
        .filter { it.folderId !in podcastFolderIds }
        .sortedBy(::label)

    fun label(folder: Uri): String =
        DocPaths.label(folder.folderId, context.getString(R.string.internal_storage), context.getString(R.string.card_or_usb))

    fun markKids(folder: String, kids: Boolean) {
        _kidsFolders.value = if (kids) FolderSets.add(_kidsFolders.value, folder) else _kidsFolders.value - folder
        prefs.edit { putStringSet(KIDS_KEY, _kidsFolders.value) }
    }

    fun addFolder(folder: Uri) {
        keepAccess(folder)
        refreshFolders()
    }

    fun removeFolder(folder: Uri) {
        releaseAccess(folder)
        refreshFolders()
    }

    fun convertToPodcast(folder: Uri) {
        if (folder in _folders.value) formerMusicFolderIds += folder.folderId
        keepAccess(folder)
        podcastFolderIds += folder.folderId
        savePodcastFolders()
        refreshFolders()
    }

    fun restoreFromPodcast(folder: Uri) {
        podcastFolderIds -= folder.folderId
        if (folder.folderId !in formerMusicFolderIds) releaseAccess(folder)
        formerMusicFolderIds -= folder.folderId
        savePodcastFolders()
        refreshFolders()
    }

    private fun savePodcastFolders() = prefs.edit {
        putStringSet(PODCASTS_KEY, podcastFolderIds)
        putStringSet(FORMER_MUSIC_KEY, formerMusicFolderIds)
    }

    private fun keepAccess(folder: Uri) = resolver.takePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION)

    /** Releasing fails if the user has already revoked the access in Android's settings. */
    private fun releaseAccess(folder: Uri) {
        attempt { resolver.releasePersistableUriPermission(folder, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    private fun refreshFolders() {
        _folders.value = musicFolders()
        rescan()
    }

    fun rescan() {
        currentScan?.cancel()
        currentScan = scope.launch {
            scanLock.withLock {
                _scanning.value = true
                try {
                    scan()
                } finally {
                    _scanning.value = false
                    lastScanAt = System.currentTimeMillis()
                }
            }
        }
    }

    /** Android doesn't notify changes in granted folders, so they are scanned again when the last scan is old. */
    fun rescanIfStale() {
        if (System.currentTimeMillis() - lastScanAt > STALE_AFTER_MS) rescan()
    }

    private suspend fun scan() = withContext(Dispatchers.IO) {
        val folders = musicFolders()
        _folders.value = folders
        val found = folders.flatMap { files.walk(it, skip = podcastFolderIds) }.distinctBy { it.id }
        val known = db.tracks().stamps().associateBy { it.id }
        val tagReaderImproved = prefs.getInt(TAGS_KEY, 0) != TAGS_VERSION
        saveInBatches(found.filter { tagReaderImproved || it.stamp != known[it.id] })
        val gone = known.keys - found.mapTo(HashSet()) { it.id }
        gone.chunked(ROWS_PER_QUERY).forEach { db.tracks().delete(it) }
        prefs.edit { putInt(TAGS_KEY, TAGS_VERSION) }
    }

    private val FileRow.stamp get() = Stamp(id, size, modified, uri, cover)

    private suspend fun saveInBatches(changed: List<FileRow>) = changed.chunked(FILES_PER_BATCH).forEach { batch ->
        db.tracks().upsert(coroutineScope { batch.map { async { files.read(it) } }.awaitAll() })
    }

    private companion object {
        const val TAGS_KEY = "tags"
        const val KIDS_KEY = "kids"
        const val PODCASTS_KEY = "podcasts"
        const val FORMER_MUSIC_KEY = "podcasts.music"
    }
}
