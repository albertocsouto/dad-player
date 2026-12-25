package com.dadplayer.backup

import android.net.Uri
import androidx.room.Room
import com.dadplayer.playback.PlaybackTest
import com.dadplayer.podcasts.Episode
import com.dadplayer.podcasts.Feeds
import com.dadplayer.podcasts.ImportSummary
import com.dadplayer.podcasts.Mark
import com.dadplayer.podcasts.Podcast
import com.dadplayer.podcasts.PodcastDb
import com.dadplayer.podcasts.PodcastRow
import com.dadplayer.podcasts.Podcasts
import com.dadplayer.testing.FakeWeb
import com.dadplayer.testing.feed
import com.dadplayer.testing.silence
import com.dadplayer.ui.design.Appearance
import com.dadplayer.ui.design.DARK_THEMES
import com.dadplayer.ui.design.LIGHT_THEMES
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private const val SHOW = "https://show.example/feed"

class BackupsTest : PlaybackTest() {
    private val podcasts = app.podcasts
    private val dao = app.podcastDb.dao()
    private val nothingChanged = Settings(lightTheme = "material", darkTheme = "material", speeds = mapOf("speaker" to 1f, "headphones" to 1f))

    /** As in the app, the players exist before any backup. */
    @Before fun restoreThePlayers() {
        decks
    }

    private fun import(file: Uri, backups: Backups = app.backups, podcasts: Podcasts = app.podcasts): Result<Imported> {
        backups.import(file)
        backups.import(file)
        waitUntil("the import ends") { backups.result.value != null && podcasts.refreshing.value == null }
        return backups.result.value!!.also { backups.consumeResult() }
    }

    private fun import(content: String) = import(storage.put("import", content.toByteArray()))

    private fun export(): String {
        assertTrue(await { app.backups.export(storage.put("backup.json", "x".repeat(100_000).toByteArray())) })
        return storage.read("backup.json").decodeToString()
    }

    private fun saved() = Json.decodeFromString<Backup>(export())

    private fun followed(condition: (List<PodcastRow>) -> Boolean) = waitFor(podcasts.podcasts, condition).associateBy { it.podcast.title }

    @Test fun aBackupTakesThePodcastsToAnotherPhone() {
        FakeWeb.publish(SHOW, feed("Show", 1, 2), headers = mapOf("ETag" to "e1"))
        assertNull(await { podcasts.add(SHOW) })
        val podcast = followed { it.size == 1 }.getValue("Show").podcast
        val (second, first) = waitFor(podcasts.episodes(podcast.id))
        podcasts.progress.mark(first, played = true)
        podcasts.reportProgress(second.id, positionMs = 90_000, durationMs = 600_000, finished = false)
        waitUntil("the progress is saved") { await { dao.marks() }.size == 2 }
        export()

        val otherDb = Room.inMemoryDatabaseBuilder(app, PodcastDb::class.java).build()
        val other = Podcasts(app, otherDb, app.library, app.scope)
        val settings = AppSettings(app.themes, app.podcastCountry, app.library, decks)
        val imported = import(storage.file("backup.json"), Backups(app, other, settings, app.scope), other)
        assertEquals(Imported(ImportSummary(podcasts = 1, known = 0, heard = 2), hasSettings = true), imported.getOrThrow())
        assertEquals("Show" to podcast.opened, waitFor(other.podcasts) { it.size == 1 }.single().podcast.run { title to opened })
        val episodes = waitFor(other.episodes(podcast.id)) { found -> found.size == 2 && found.any { it.played } }
        assertEquals(listOf(false to 90_000L, true to 0L), episodes.map { it.played to it.positionMs })
        assertEquals(90_000, other.startPosition(second.id))
        assertEquals("without the ETag, the server sends the notes again", "Notes 2", await { other.notes(second.id) })
        otherDb.close()
    }

    @Test fun importingTwiceChangesNothing() {
        FakeWeb.publish(SHOW, feed("Show", 1))
        assertNull(await { podcasts.add(SHOW) })
        val backup = export()
        assertEquals(ImportSummary(podcasts = 0, known = 1, heard = 0), import(backup).getOrThrow().podcasts)
        assertEquals(1, followed { it.size == 1 }.size)
    }

    @Test fun whatIsNewerHereStays() {
        val podcast = Podcast(Feeds.podcastId(SHOW), SHOW, "Show")
        val episode = Episode(-1, podcast.id, "Old title", "https://audio.example/1.mp3", "", published = 1, durationMs = 9, size = 1)
        await {
            dao.put(listOf(podcast))
            dao.putEpisodes(listOf(episode))
            podcasts.progress.merge(listOf(Mark(-1, 5_000, 9_000, played = false, at = 50)))
        }
        waitUntil("the progress is saved") { await { dao.marks() }.size == 1 }
        val backup = export()
        await { dao.putEpisodes(listOf(episode.copy(title = "New title"))) }
        podcasts.reportProgress(-1, positionMs = 7_000, durationMs = 90_000, finished = false)
        import(backup)
        assertEquals("New title", waitFor(podcasts.episodes(podcast.id)).single().episode.title)
        assertEquals(7_000, podcasts.startPosition(-1))
    }

    @Test fun theUsersFilesStayButNotTheirProgress() {
        val talk = storage.put("Download/talk.wav", silence(1))
        await { podcasts.own.addFiles(listOf(talk)) }
        val row = waitFor(podcasts.podcasts) { it.size == 1 }.single().podcast.let { waitFor(podcasts.episodes(it.id)) { found -> found.isNotEmpty() } }.single()
        podcasts.progress.mark(row, played = true)
        waitUntil("the progress is saved") { await { dao.marks() }.size == 1 }
        val backup = saved()
        assertEquals(0 to 0, backup.library.run { podcasts.size to episodes.size })
        assertEquals(listOf(row.id), backup.library.marks.map { it.id })
    }

    @Test fun aBackupBringsTheSettingsBack() {
        assertEquals(nothingChanged, saved().settings)
        app.themes.choose(Appearance.DARK)
        app.themes.choose(DARK_THEMES.first { it.id == "nord" })
        app.themes.choose(LIGHT_THEMES.first { it.id == "latte" })
        app.podcastCountry.choose("JP")
        decks.volumes.changeLimit(0.4f)
        decks.changeSpeed(headphones, 1.5f)
        app.library.markKids("Music/Kids/", kids = true)
        val chosen = saved().settings
        val backup = export()

        assertTrue(import("""{"library":{"podcasts":[]}}""").getOrThrow().hasSettings)
        assertEquals(listOf(Appearance.SYSTEM, null, 1f), saved().settings.run { listOf(appearance, podcastCountry, speakerLimit) })
        app.library.markKids("Music/Kids/", kids = false)
        app.library.markKids("Stories/", kids = true)
        import(backup)
        assertEquals(chosen.copy(kidsFolders = setOf("Stories/", "Music/Kids/")), saved().settings)
    }

    @Test fun theFirstBackupsCanStillBeRead() {
        val backup = javaClass.getResourceAsStream("/backup/first.json")!!.readBytes().decodeToString()
        assertEquals(Imported(ImportSummary(podcasts = 1, known = 0, heard = 2), hasSettings = true), import(backup).getOrThrow())
        val podcast = followed { it.size == 1 }.getValue("My show").podcast
        assertEquals(listOf("Ann", true, 5L), podcast.run { listOf(author, named, opened) })
        assertEquals(listOf("Started", "Heard"), waitFor(podcasts.episodes(podcast.id)) { it.size == 2 }.map { it.episode.title })
        assertEquals(60_000, podcasts.startPosition(-12))
        assertEquals(
            Settings(Appearance.DARK, "latte", "nord", "MX", 0.5f, mapOf("headphones" to 1.5f, "speaker" to 1.1f), setOf("Music/Kids/")),
            saved().settings,
        )
    }

    @Test fun impossibleSettingsAreIgnored() {
        val settings = """{"appearance":"NEON","darkTheme":"gone","podcastCountry":"AD","speakerLimit":7,"speeds":{"speaker":0,"other":2}}"""
        assertTrue(import("""{"library":{"podcasts":[]},"settings":$settings}""").isSuccess)
        assertEquals(nothingChanged.copy(speeds = mapOf("speaker" to 0.5f, "headphones" to 1f)), saved().settings)
    }

    @Test fun followsTheNewPodcastsOfAList() {
        val list = """<opml><body><outline text="Show" xmlUrl="$SHOW"/><outline xmlUrl="https://other.example/feed"/></body></opml>"""
        assertEquals(Imported(ImportSummary(podcasts = 2, known = 0, heard = 0), hasSettings = false), import(list).getOrThrow())
        assertEquals(ImportSummary(podcasts = 0, known = 2, heard = 0), import(list).getOrThrow().podcasts)
        assertEquals(setOf("Show", "other.example/feed"), followed { it.size == 2 }.keys)
        assertNull(app.backups.result.value)
    }

    @Test fun rejectsAnythingElse() {
        assertTrue(import("""{"another":"file"}""").isFailure)
        assertTrue(import("<opml><body/></opml>").isFailure)
        assertTrue(import("a photo").isFailure)
        assertTrue(import(storage.file("missing")).isFailure)
        assertFalse(await { app.backups.export(storage.file("missing")) })
    }
}
