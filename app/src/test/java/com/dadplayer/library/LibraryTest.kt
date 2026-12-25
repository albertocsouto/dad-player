package com.dadplayer.library

import android.media.MediaMetadataRetriever
import android.net.Uri
import com.dadplayer.testing.AppTest
import com.dadplayer.testing.FakeStorage
import com.dadplayer.testing.silence
import com.dadplayer.testing.tagged
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource

class LibraryTest : AppTest() {
    private val storage = FakeStorage.plug()
    private val library = app.library

    private val songs get() = library.index.value?.allSongs.orEmpty()
    private fun song(fileName: String) = songs.single { it.fileName == fileName }

    private fun addMusic(vararg paths: String): Uri {
        paths.forEach { storage.put(it, silence(1)) }
        return storage.folder("Music").also(library::addFolder).also { waitUntilScanned() }
    }

    private fun waitUntilScanned() {
        advance(0)
        waitUntil("the scan ends") { !library.scanning.value && library.index.value != null }
        val saved = await { app.db.tracks().stamps() }.size
        waitUntil("the index is up to date") { songs.size == saved }
    }

    private fun androidSays(file: Uri, vararg facts: Pair<Int, String>) = facts.forEach { (key, value) ->
        ShadowMediaMetadataRetriever.addMetadata(DataSource.toDataSource(app, file), key, value)
    }

    @Test fun readsTheTagsOfEveryFileInAFolder() {
        storage.put("Music/Band/Album/one.mp3", tagged("v23.mp3"))
        storage.put("Music/Band/Album/cover.jpg", tagged("cover.png"))
        storage.put("Music/Band/Album/notes.txt", ByteArray(3))
        addMusic("Music/two.wav")
        assertEquals("Canción ñ", song("one.mp3").title)
        assertEquals("Music/Band/Album/", song("one.mp3").folder)
        assertEquals(storage.fileIn("Music", "Music/Band/Album/cover.jpg").toString(), song("one.mp3").cover)
        assertEquals("two", song("two.wav").title)
        assertEquals(2, songs.size)
        assertEquals(listOf("Music"), library.folders.value.map(library::label))
    }

    @Test fun androidFillsInWhatTheTagsLack() {
        val file = storage.fileIn("Music", "Music/two.wav")
        androidSays(
            file,
            MediaMetadataRetriever.METADATA_KEY_TITLE to "Two",
            MediaMetadataRetriever.METADATA_KEY_GENRE to "(17)",
            MediaMetadataRetriever.METADATA_KEY_YEAR to "1999",
            MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER to "2/9",
            MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER to "1",
            MediaMetadataRetriever.METADATA_KEY_COMPILATION to "1",
            MediaMetadataRetriever.METADATA_KEY_DURATION to "61000",
        )
        addMusic("Music/two.wav")
        val song = song("two.wav")
        assertEquals(listOf("Two", "Rock", 1999, 2, 1, true, 61_000L), song.run { listOf(title, genre, year, track, disc, compilation, durationMs) })
    }

    @Test fun skipsHiddenFolders() {
        addMusic("Music/seen.mp3", "Music/.trash/hidden.mp3")
        assertEquals(listOf("seen.mp3"), songs.map { it.fileName })
    }

    @Test fun followsTheChangesInTheFolders() {
        addMusic("Music/stays.mp3", "Music/goes.mp3", "Music/changes.mp3")
        storage.delete("Music/goes.mp3")
        storage.put("Music/changes.mp3", tagged("v23.mp3"), modified = 2_000)
        library.rescan()
        waitUntilScanned()
        assertEquals(setOf("stays.mp3", "changes.mp3"), songs.mapTo(mutableSetOf()) { it.fileName })
        waitUntil("the new tags show") { song("changes.mp3").title == "Canción ñ" }
    }

    @Test fun scansAgainOnlyWhenTheLastScanIsOld() {
        addMusic("Music/a.mp3")
        library.rescanIfStale()
        advance(0)
        assertFalse(library.scanning.value)
    }

    @Test fun aRemovedFolderTakesItsMusicAway() {
        val folder = addMusic("Music/a.mp3")
        library.removeFolder(folder)
        waitUntilScanned()
        assertEquals(emptyList<Uri>(), library.folders.value)
        assertEquals(emptyList<Track>(), songs)
        library.removeFolder(folder)
    }

    @Test fun aFolderWithoutAccessHasNoMusic() {
        library.addFolder(storage.folder("Missing"))
        waitUntilScanned()
        assertEquals(emptyList<Track>(), songs)
    }

    @Test fun kidsFoldersAreRemembered() {
        addMusic("Music/Kids/a.mp3", "Music/b.mp3")
        library.markKids("Music/Kids/", kids = true)
        waitUntil("its songs move to the kids' tab") { library.index.value!!.kidsAlbums.isNotEmpty() }
        assertEquals(setOf("Music/Kids/"), Library(app, app.db, app.scope).kidsFolders.value)
        library.markKids("Music/Kids/", kids = false)
        waitUntil("its songs move back") { library.index.value!!.kidsAlbums.isEmpty() }
    }

    @Test fun aFolderTurnedIntoAPodcastComesBackToTheMusic() {
        val folder = addMusic("Music/a.mp3", "Music/Talks/b.mp3")
        val talks = storage.folder("Music/Talks")
        library.convertToPodcast(talks)
        waitUntilScanned()
        assertEquals(listOf("a.mp3"), songs.map { it.fileName })
        library.convertToPodcast(folder)
        waitUntilScanned()
        assertTrue(library.folders.value.isEmpty())
        library.restoreFromPodcast(folder)
        library.restoreFromPodcast(talks)
        waitUntilScanned()
        assertEquals(listOf(folder), library.folders.value)
        assertEquals(2, songs.size)
    }
}
