package com.dadplayer.library

import java.nio.ByteBuffer
import java.security.MessageDigest

/**
 * Helpers for the document ids of the Storage Access Framework, which look like "primary:Music/Rock/song.mp3": a volume,
 * then a path inside it.
 */
object DocPaths {
    private const val AWAY_FROM_SMALL_IDS = 1L shl 62

    /** "primary:Music/Rock/x.mp3" → "Music/Rock/". */
    fun folderOf(documentId: String): String {
        val parent = documentId.substringAfter(':', documentId).substringBeforeLast('/', "")
        return if (parent.isEmpty()) "" else "$parent/"
    }

    /** "primary:Music/Rock" → "Music › Rock". Any other volume than the primary one is a card or a USB drive. */
    fun label(treeDocumentId: String, internalStorage: String, cardOrUsb: String): String {
        val path = treeDocumentId.substringAfter(':', "").trim('/').split('/').filter { it.isNotEmpty() }
        val volume = if (treeDocumentId.substringBefore(':') == "primary") emptyList() else listOf(cardOrUsb)
        return (volume + path).joinToString(" › ").ifEmpty { internalStorage }
    }

    private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "m4b", "aac", "ogg", "oga", "opus", "flac", "wav", "mka")

    /** Goes by the extension because playlists (.m3u) also have an audio MIME type. */
    fun isAudio(fileName: String) = extensionOf(fileName) in AUDIO_EXTENSIONS

    private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
    private val COVER_NAMES_BEST_FIRST = listOf("cover", "folder", "front", "albumart", "album")

    /** Rank of an image as its folder's cover, best first; null if it isn't one. */
    fun coverRank(fileName: String): Int? {
        if (extensionOf(fileName) !in IMAGE_EXTENSIONS) return null
        val name = fileName.substringBeforeLast('.').lowercase()
        val rank = COVER_NAMES_BEST_FIRST.indexOf(if (name.startsWith("albumart")) "albumart" else name)
        return rank.takeIf { it >= 0 }
    }

    private fun extensionOf(fileName: String) = fileName.substringAfterLast('.', "").lowercase()

    /**
     * The same file gets the same id through any granted folder that contains it, so playlists and queues survive when
     * folders are added and removed.
     */
    fun stableId(documentId: String): Long {
        val digest = MessageDigest.getInstance("SHA-256").digest(documentId.toByteArray())
        val positive = ByteBuffer.wrap(digest).getLong() and Long.MAX_VALUE
        return positive or AWAY_FROM_SMALL_IDS
    }
}

/** Sets of folders that stand for all their subfolders too. Paths look like "Music/Kids/". */
object FolderSets {
    fun contains(folders: Set<String>, folder: String) = folders.any { folder.startsWith(it) }

    /** Adds [folder] and drops the ones inside it. Does nothing if a parent folder is already there. */
    fun add(folders: Set<String>, folder: String): Set<String> {
        if (folder.isEmpty() || contains(folders, folder)) return folders
        return folders.filterNot { it.startsWith(folder) }.toSet() + folder
    }
}

/** A folder in the tree, with the number of songs in it and its subfolders. */
data class FolderNode(val path: String, val name: String, val songs: Int, val children: List<FolderNode>) {
    fun find(target: String): FolderNode? =
        if (path == target) this else children.firstNotNullOfOrNull { if (target.startsWith(it.path)) it.find(target) else null }
}

/** Builds the folder tree from the number of songs in each folder. Folders without music are left out. */
fun folderTree(counts: Map<String, Int>): FolderNode {
    fun build(path: String): FolderNode {
        val below = counts.filterKeys { it.startsWith(path) }
        val names = below.keys.mapNotNull { it.removePrefix(path).substringBefore('/', "").ifEmpty { null } }.distinct()
        val children = names.map { build("$path$it/") }.sortedBy { it.name.lowercase() }
        return FolderNode(path, path.trimEnd('/').substringAfterLast('/'), below.values.sum(), children)
    }
    return build("")
}
