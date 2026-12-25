package com.dadplayer.library

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import androidx.core.net.toUri
import java.io.IOException

/** Finds and reads the audio files the user granted access to, as whole folders or one by one. */
class AudioFiles(private val context: Context) {
    private val resolver = context.contentResolver

    /** Null if the file doesn't exist or can't be read. */
    fun find(file: Uri): FileRow? = runCatching {
        entriesAt(file).first().run {
            FileRow(DocPaths.stableId("${file.authority} $id"), file.toString(), name.orEmpty(), folder = "", size, modified)
        }
    }.getOrNull()

    /** False too while the card or drive that holds it is removed. */
    fun exists(folder: Uri): Boolean {
        val document = runCatching { DocumentsContract.buildDocumentUriUsingTree(folder, DocumentsContract.getTreeDocumentId(folder)) }
        return document.getOrNull()?.let(::find) != null
    }

    /** Every audio file under [folder], with its folder's cover image if it has one. [skip] holds document ids of folders to leave out. */
    fun walk(folder: Uri, skip: Set<String> = emptySet()): List<FileRow> {
        val found = mutableListOf<FileRow>()
        val pending = ArrayDeque(listOf(DocumentsContract.getTreeDocumentId(folder)))
        while (pending.isNotEmpty()) {
            val entries = readableEntriesIn(folder, pending.removeLast())
            pending += entries.filter { it.isFolder && !it.isHidden && it.id !in skip }.map { it.id }
            found += audioIn(folder, entries.filterNot { it.isFolder })
        }
        return found
    }

    private fun audioIn(folder: Uri, files: List<Entry>): List<FileRow> {
        fun addressOf(file: Entry) = DocumentsContract.buildDocumentUriUsingTree(folder, file.id).toString()
        val images = files.mapNotNull { file -> DocPaths.coverRank(file.name.orEmpty())?.let { rank -> rank to file } }
        val cover = images.minByOrNull { (rank, _) -> rank }?.let { (_, image) -> addressOf(image) }.orEmpty()
        return files.filter { DocPaths.isAudio(it.name.orEmpty()) }.map {
            FileRow(DocPaths.stableId(it.id), addressOf(it), it.name.orEmpty(), DocPaths.folderOf(it.id), it.size, it.modified, cover)
        }
    }

    private class Entry(val id: String, val name: String?, val isFolder: Boolean, val size: Long, val modified: Long) {
        val isHidden get() = name == null || name.startsWith(".")
    }

    /** Empty when the folder is gone or no longer granted. */
    private fun readableEntriesIn(folder: Uri, id: String): List<Entry> =
        runCatching { entriesAt(DocumentsContract.buildChildDocumentsUriUsingTree(folder, id)) }.getOrDefault(emptyList())

    private fun entriesAt(address: Uri): List<Entry> = resolver.query(address, COLUMNS, null, null)?.use { row ->
        buildList {
            while (row.moveToNext()) {
                add(
                    Entry(
                        row.getString(0) ?: continue,
                        row.getString(1),
                        row.getString(2) == Document.MIME_TYPE_DIR,
                        row.getLong(3),
                        row.getLong(4),
                    ),
                )
            }
        }
    }.orEmpty()

    /** Reads the tags with [TagReader], falling back to Android's retriever, which also gives the duration. */
    fun read(row: FileRow): Track {
        val uri = row.uri.toUri()
        val ownTags = runCatching { open(context, uri) { TagReader.read(it) } }.getOrDefault(Tags())
        val (retrieverTags, durationMs) = runCatching { readWithRetriever(uri) }.getOrDefault(Tags() to 0L)
        return track(row.copy(tags = retrieverTags, durationMs = durationMs), ownTags)
    }

    private fun readWithRetriever(uri: Uri): Pair<Tags, Long> = MediaMetadataRetriever().use { retriever ->
        retriever.setDataSource(context, uri)
        fun text(key: Int) = TagReader.clean(retriever.extractMetadata(key))
        val tags = Tags(
            title = text(MediaMetadataRetriever.METADATA_KEY_TITLE),
            artist = text(MediaMetadataRetriever.METADATA_KEY_ARTIST),
            albumArtist = text(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
            album = text(MediaMetadataRetriever.METADATA_KEY_ALBUM),
            genre = text(MediaMetadataRetriever.METADATA_KEY_GENRE)?.let { TagReader.genres(it).joinToString("; ") }?.ifEmpty { null },
            year = text(MediaMetadataRetriever.METADATA_KEY_YEAR)?.let(TagReader::year),
            track = text(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.let(TagReader::number),
            disc = text(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER)?.let(TagReader::number),
            compilation = text(MediaMetadataRetriever.METADATA_KEY_COMPILATION) == "1",
        )
        tags to (text(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L)
    }

    private companion object {
        val COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )
    }
}

internal fun <T> open(context: Context, uri: Uri, block: (Bytes) -> T): T {
    val file = context.contentResolver.openFileDescriptor(uri, "r") ?: throw IOException("no file")
    return ParcelFileDescriptor.AutoCloseInputStream(file).use { block(ChannelBytes(it.channel)) }
}
