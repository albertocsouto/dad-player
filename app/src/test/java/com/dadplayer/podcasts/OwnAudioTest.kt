package com.dadplayer.podcasts

import android.content.Intent
import android.net.Uri
import com.dadplayer.testing.AppTest
import com.dadplayer.testing.FakeStorage
import com.dadplayer.testing.silence
import com.dadplayer.testing.tagged
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DOWNLOADS = "com.android.providers.downloads.documents"

class OwnAudioTest : AppTest() {
    private val storage = FakeStorage.plug()
    private val podcasts = app.podcasts
    private val own = podcasts.own
    private val grants get() = app.contentResolver.persistedUriPermissions.map { it.uri }

    private fun followed(condition: (List<PodcastRow>) -> Boolean = { it.isNotEmpty() }) = waitFor(podcasts.podcasts, condition)
    private fun episodes(podcast: Long, condition: (List<EpisodeRow>) -> Boolean = { true }) = waitFor(podcasts.episodes(podcast), condition)
    private fun addFiles(vararg files: Uri) = await { own.addFiles(files.toList()) }

    private fun refresh() {
        podcasts.refresh()
        waitUntil("the podcasts are up to date") { podcasts.refreshing.value == null }
    }

    @Test fun chosenFilesShareAPodcast() {
        val talk = storage.put("Download/talk.mp3", tagged("v23.mp3"))
        assertEquals("1 audio file added to “My audio”", addFiles(talk))
        assertEquals("Already in “My audio”", addFiles(talk))
        val other = storage.put("Download/other.wav", silence(1))
        assertEquals("1 audio file added to “My audio”. The rest can't be read", addFiles(talk, other, storage.file("Download/missing.mp3")))
        val podcast = followed().single().podcast
        assertEquals("My audio", podcast.title)
        val rows = episodes(podcast.id).associateBy { it.episode.title }
        assertEquals(setOf("Canción ñ", "other"), rows.keys)
        assertTrue(rows.values.all { it.own })
        assertEquals("Artista Uno · Álbum Prueba\nFile: talk.mp3", await { podcasts.notes(rows.getValue("Canción ñ").id) })
        assertEquals("File: other.wav", await { podcasts.notes(rows.getValue("other").id) })
    }

    @Test fun removingTheLastFileRemovesThePodcast() {
        val files = listOf("a.wav", "b.wav").map { storage.put(it, silence(1)) }
        addFiles(*files.toTypedArray())
        val (first, second) = episodes(INDIVIDUAL_FILES_ID)
        podcasts.removeFile(first)
        episodes(INDIVIDUAL_FILES_ID) { it.size == 1 }
        podcasts.removeFile(second)
        followed { it.isEmpty() }
        assertEquals(emptyList<Uri>(), grants)
    }

    @Test fun deletedFilesAreForgottenButNotTheUnreachable() {
        val onTheCard = Uri.parse("content://${FakeStorage.AUTHORITY}/document/1234-ABCD%3Atalk.mp3")
        val downloads = FakeStorage.plug(DOWNLOADS)
        val downloaded = downloads.put("c.wav", silence(1))
        val cloud = FakeStorage.plug("cloud.example")
        val inTheCloud = cloud.put("d.wav", silence(1))
        addFiles(storage.put("a.wav", silence(1)), storage.put("b.wav", silence(1)), downloaded, inTheCloud, onTheCard)
        assertEquals(4, episodes(INDIVIDUAL_FILES_ID).size)
        storage.delete("a.wav")
        downloads.delete("c.wav")
        cloud.delete("d.wav")
        refresh()
        assertEquals(setOf("b", "d"), episodes(INDIVIDUAL_FILES_ID) { it.size == 2 }.mapTo(mutableSetOf()) { it.episode.title })
    }

    @Test fun androidAllowsALimitedNumberOfFiles() {
        repeat(479) {
            app.contentResolver.takePersistableUriPermission(storage.file("$it"), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val message = addFiles(storage.put("a.wav", silence(1)), storage.put("b.wav", silence(1)))
        assertTrue(message, "There's no room for more" in message)
        assertEquals(1, episodes(INDIVIDUAL_FILES_ID).size)
    }

    @Test fun aFolderIsAPodcastThatFollowsItsFiles() {
        storage.put("Talks/a.wav", silence(1))
        storage.put("Talks/cover.jpg", tagged("cover.png"))
        val folder = storage.folder("Talks")
        assertEquals("“Talks”: 1 audio file", await { own.addFolder(folder) })
        assertEquals("You've already added that folder", await { own.addFolder(folder) })
        val podcast = followed().single().podcast
        assertEquals(storage.fileIn("Talks", "Talks/cover.jpg").toString(), podcast.image)
        storage.put("Talks/b.wav", silence(1), modified = 9_000)
        storage.delete("Talks/a.wav")
        podcasts.refreshOwnAudio()
        episodes(podcast.id) { rows -> rows.map { it.episode.title } == listOf("b") }
        storage.delete("Talks")
        refresh()
        followed { it.single().podcast.problem == "The folder can't be read" }
        podcasts.unfollow(podcast.id)
        followed { it.isEmpty() }
        waitUntil("the access is released") { grants.isEmpty() }
    }

    @Test fun anEmptyFolderWaitsForItsFiles() {
        storage.put("Empty/notes.txt", ByteArray(1))
        assertEquals("“Empty” has no audio yet. New files will show up automatically", await { own.addFolder(storage.folder("Empty")) })
    }

    @Test fun unfollowingTheChosenFilesReleasesThem() {
        addFiles(storage.put("a.wav", silence(1)))
        podcasts.unfollow(INDIVIDUAL_FILES_ID)
        followed { it.isEmpty() }
        waitUntil("the access is released") { grants.isEmpty() }
    }
}
