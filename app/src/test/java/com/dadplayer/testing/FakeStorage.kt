package com.dadplayer.testing

import android.Manifest
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsProvider
import java.io.File
import java.io.FileNotFoundException
import org.robolectric.Robolectric

/** The phone's files, as Android's folder picker offers them. They're among the app's, which Robolectric deletes after each test. */
class FakeStorage : DocumentsProvider() {
    private class Doc(val content: File?, val modified: Long)

    private val docs = sortedMapOf<String, Doc>()
    private var authority = AUTHORITY

    /** Creates or replaces a file, and the folders above it. */
    fun put(path: String, content: ByteArray, modified: Long = 1_000): Uri {
        path.split('/').dropLast(1).runningReduce { above, name -> "$above/$name" }.forEach { docs.getOrPut(it) { Doc(null, 0) } }
        docs[path] = Doc(File.createTempFile("doc", null, context!!.filesDir).apply { writeBytes(content) }, modified)
        return file(path)
    }

    fun delete(path: String) = docs.keys.removeAll { it == path || it.startsWith("$path/") }

    fun read(path: String) = docs.getValue(path).content!!.readBytes()

    fun file(path: String): Uri = DocumentsContract.buildDocumentUri(authority, STORAGE + path)

    fun folder(path: String): Uri = DocumentsContract.buildTreeDocumentUri(authority, STORAGE + path)

    fun fileIn(folder: String, path: String): Uri = DocumentsContract.buildDocumentUriUsingTree(folder(folder), STORAGE + path)

    private fun doc(id: String) = docs[id.removePrefix(STORAGE)] ?: throw FileNotFoundException(id)

    private fun cursor(columns: Array<String>?, ids: List<String>) = cursor(columns, ids.associateWith(::doc))

    private fun cursor(columns: Array<String>?, found: Map<String, Doc>) = MatrixCursor(columns ?: ALL_COLUMNS).apply {
        for ((id, doc) in found) {
            newRow()
                .add(Document.COLUMN_DOCUMENT_ID, id)
                .add(Document.COLUMN_DISPLAY_NAME, id.substringAfterLast('/').removePrefix(STORAGE))
                .add(Document.COLUMN_MIME_TYPE, if (doc.content == null) Document.MIME_TYPE_DIR else "audio/mpeg")
                .add(Document.COLUMN_SIZE, doc.content?.length() ?: 0)
                .add(Document.COLUMN_LAST_MODIFIED, doc.modified)
        }
    }

    override fun onCreate() = true
    override fun queryRoots(columns: Array<String>?): Cursor = MatrixCursor(emptyArray())
    override fun queryDocument(id: String, columns: Array<String>?): Cursor = cursor(columns, listOf(id))
    override fun isChildDocument(parentId: String, id: String) = id == parentId || id.startsWith("$parentId/")

    override fun queryChildDocuments(parentId: String, columns: Array<String>?, order: String?): Cursor {
        doc(parentId)
        val children = docs.keys.map { STORAGE + it }.filter { it.substringBeforeLast('/', "") == parentId }
        return cursor(columns, children)
    }

    override fun openDocument(id: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        val content = doc(id).content ?: throw FileNotFoundException("$id is a folder")
        return ParcelFileDescriptor.open(content, ParcelFileDescriptor.parseMode(mode))
    }

    companion object {
        const val AUTHORITY = "com.android.externalstorage.documents"
        private const val STORAGE = "primary:"
        private val ALL_COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )

        fun plug(authority: String = AUTHORITY): FakeStorage {
            val info = ProviderInfo().apply {
                this.authority = authority
                exported = true
                grantUriPermissions = true
                readPermission = Manifest.permission.MANAGE_DOCUMENTS
                writePermission = Manifest.permission.MANAGE_DOCUMENTS
            }
            return Robolectric.buildContentProvider(FakeStorage::class.java).create(info).get().also { it.authority = authority }
        }
    }
}
