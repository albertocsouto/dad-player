package com.dadplayer.library

import com.dadplayer.testing.AppTest
import com.dadplayer.testing.FakeStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistsTest : AppTest() {
    private val storage = FakeStorage.plug()
    private val playlists = app.playlists
    private val lists get() = playlists.all.value

    private fun create(name: String, vararg songs: Long): Long {
        var id: Long? = null
        playlists.create(name, songs.toList()) { id = it }
        waitUntil("the list is created") { lists.any { it.id == id && it.trackIds.size == songs.distinct().size } }
        return id!!
    }

    @Test fun keepsEachSongOnceAndSortsTheListsByName() {
        create("  travel ", 3, 1, 3)
        create("Bedtime")
        assertEquals(listOf("Bedtime" to emptyList(), "travel" to listOf(3L, 1L)), lists.map { it.name to it.trackIds })
    }

    @Test fun changesNameAndSongsAndGoesAway() {
        val id = create("Old", 1, 2)
        playlists.rename(id, " New ")
        playlists.set(id, listOf(2, 1))
        waitUntil("it changes") { lists == listOf(Playlist(id, "New", listOf(2, 1))) }
        playlists.delete(id)
        waitUntil("it's deleted") { lists.isEmpty() }
    }

    private val song = Track(1, "Song", artist = "Band", folder = "Music/", fileName = "song.mp3", durationMs = 61_000)

    @Test fun travelsToAnotherAppAndBack() {
        val file = storage.put("trip.m3u", ByteArray(0))
        assertTrue(await { app.playlistFiles.write(file, listOf(song)) })
        assertTrue(storage.read("trip.m3u").decodeToString().contains("/storage/emulated/0/Music/song.mp3"))
        val read = await { app.playlistFiles.read(file, listOf(song)) }!!
        assertEquals(PlaylistFiles.ImportedPlaylist("trip", M3u.Found(listOf(1), missing = 0)), read)
    }

    @Test fun aMissingFileIsNotAnError() {
        val missing = storage.file("missing.m3u")
        assertNull(await { app.playlistFiles.read(missing, listOf(song)) })
        assertFalse(await { app.playlistFiles.write(missing, listOf(song)) })
    }
}
