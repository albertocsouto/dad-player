package com.dadplayer.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FoldersTest {
    @Test fun folderOfDocument() {
        assertEquals("Music/Rock/", DocPaths.folderOf("primary:Music/Rock/x.mp3"))
        assertEquals("", DocPaths.folderOf("primary:x.mp3"))
        assertEquals("Música/", DocPaths.folderOf("1A2B-3C4D:Música/y.flac"))
    }

    @Test fun labels() {
        fun label(id: String) = DocPaths.label(id, internalStorage = "Internal", cardOrUsb = "Card")
        assertEquals("Music › Rock", label("primary:Music/Rock"))
        assertEquals("Internal", label("primary:"))
        assertEquals("Card › Música", label("1A2B-3C4D:Música"))
    }

    @Test fun audioByExtensionNotPlaylists() {
        assertTrue(DocPaths.isAudio("01 Canción.FLAC"))
        assertTrue(DocPaths.isAudio("voz.opus"))
        assertFalse(DocPaths.isAudio("lista.m3u"))
        assertFalse(DocPaths.isAudio("cover.jpg"))
        assertFalse(DocPaths.isAudio("sin extensión"))
    }

    @Test fun coverImages() {
        assertEquals(0, DocPaths.coverRank("Cover.JPG"))
        assertEquals(1, DocPaths.coverRank("folder.png"))
        assertEquals(3, DocPaths.coverRank("AlbumArt_{1234}_Large.jpg"))
        assertNull(DocPaths.coverRank("cover.txt"))
        assertNull(DocPaths.coverRank("foto.jpg"))
    }

    @Test fun stableIds() {
        val a = DocPaths.stableId("primary:Music/a.mp3")
        assertEquals(a, DocPaths.stableId("primary:Music/a.mp3"))
        assertNotEquals(a, DocPaths.stableId("primary:Music/b.mp3"))
        assertEquals("saved lists and queues hold these ids", 9202658794185451979, DocPaths.stableId("primary:Music/Rock/x.mp3"))
        assertTrue(a >= (1L shl 62))
    }

    @Test fun kidsFoldersCoverSubfolders() {
        val kids = setOf("Music/Infantil/")
        assertTrue(FolderSets.contains(kids, "Music/Infantil/Peppa/"))
        assertFalse(FolderSets.contains(kids, "Music/InfantilNo/"))
        assertEquals(setOf("Music/"), FolderSets.add(setOf("Music/A/", "Music/B/"), "Music/"))
        assertEquals(kids, FolderSets.add(kids, "Music/Infantil/Peppa/"))
    }

    @Test fun treeCountsSongsBelow() {
        val tree = folderTree(mapOf("Music/A/x/" to 3, "Music/A/" to 1, "Music/B/" to 2, "Download/" to 5))
        assertEquals(11, tree.songs)
        assertEquals(listOf("Download", "Music"), tree.children.map { it.name })
        assertEquals(listOf("A" to 4, "B" to 2), tree.find("Music/")!!.children.map { it.name to it.songs })
        assertEquals(3, tree.find("Music/A/x/")!!.songs)
    }
}
