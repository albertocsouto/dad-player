package com.dadplayer.library

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistEditsTest {
    @Test fun addKeepsEachSongOnce() {
        assertEquals(listOf(1L, 2L, 3L), PlaylistEdits.add(listOf(1L, 2L), listOf(2L, 3L, 3L, 1L)))
    }

    @Test fun moveAndRemove() {
        assertEquals(listOf(2L, 3L, 1L), PlaylistEdits.move(listOf(1L, 2L, 3L), 0, 2))
        assertEquals(listOf(3L, 1L, 2L), PlaylistEdits.move(listOf(1L, 2L, 3L), 2, 0))
        assertEquals(listOf(1L, 2L, 3L), PlaylistEdits.move(listOf(1L, 2L, 3L), 0, 5))
        assertEquals(listOf(1L, 3L), PlaylistEdits.remove(listOf(1L, 2L, 3L), 1))
    }

    private val library = listOf(
        Track(1, "Uno", fileName = "01 Uno.mp3", folder = "Music/Grupo/Disco A/"),
        Track(2, "Uno otra", fileName = "01 Uno.mp3", folder = "Music/Grupo/Disco B/"),
        Track(3, "Tres", fileName = "Tres canción.flac", folder = "Music/Sueltas/"),
    )

    @Test fun m3uMatchesByFileAndFolders() {
        val m3u = """
            #EXTM3U
            #EXTINF:200,Grupo - Uno
            /storage/emulated/0/Music/Grupo/Disco B/01 Uno.mp3
            C:\Users\yo\Music\Grupo\Disco A\01 Uno.mp3
            file:///sdcard/Music/Sueltas/Tres%20canci%C3%B3n.flac
            ../no/está.mp3
        """.trimIndent()
        assertEquals(M3u.Found(listOf(2L, 1L, 3L), missing = 1), M3u.read(m3u, library))
    }

    @Test fun m3uRoundTrip() {
        val text = M3u.write(library)
        assertEquals(M3u.Found(listOf(1L, 2L, 3L), missing = 0), M3u.read(text, library))
    }
}
