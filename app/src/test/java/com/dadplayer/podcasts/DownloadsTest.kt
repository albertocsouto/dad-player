package com.dadplayer.podcasts

import android.app.DownloadManager
import android.content.Intent
import com.dadplayer.testing.AppTest
import com.dadplayer.testing.FakeWeb
import com.dadplayer.testing.feed
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDownloadManager.ShadowRequest

private const val SHOW = "https://show.example/feed"

class DownloadsTest : AppTest() {
    private val podcasts = app.podcasts
    private val downloads = podcasts.downloads
    private val service = app.getSystemService(DownloadManager::class.java)

    @Before fun followAShow() {
        FakeWeb.publish(SHOW, feed("Show", 1, 2))
        assertNull(await { podcasts.add(SHOW) })
    }

    private fun episode(condition: (EpisodeRow) -> Boolean = { true }): EpisodeRow {
        val show = waitFor(podcasts.podcasts) { it.isNotEmpty() }.single().podcast.id
        return waitFor(podcasts.episodes(show)) { rows -> condition(rows.last()) }.last()
    }

    private fun startDownload(): ShadowRequest {
        downloads.start(episode())
        val job = episode { (it.job ?: -1) >= 0 }.job!!
        return shadowOf(shadowOf(service).getRequest(job))
    }

    private fun androidEndsIt() = app.sendBroadcast(Intent(DownloadManager.ACTION_DOWNLOAD_COMPLETE))

    @Test fun downloadsFromWhereTheRedirectsLead() {
        FakeWeb.redirect("https://audio.example/1.mp3?from=feed", "https://cdn.example/1.mp3")
        FakeWeb.publish("https://cdn.example/1.mp3", "audio")
        val request = startDownload()
        assertEquals("https://cdn.example/1.mp3", request.uri.toString())
        assertEquals(listOf("Episode 1", "Show"), listOf(request.title, request.description))
        assertTrue(episode().downloading)
        assertEquals(mapOf(request.id to 0f), await { downloads.progress() })
        request.totalSize = 200
        request.bytesSoFar = 50
        assertEquals(mapOf(request.id to 0.25f), await { downloads.progress() })
    }

    @Test fun keepsTheFileWhenItEnds() {
        val request = startDownload()
        val file = File(request.destination.path!!).apply { parentFile!!.mkdirs() }.also { it.writeText("audio") }
        request.status = DownloadManager.STATUS_SUCCESSFUL
        androidEndsIt()
        val row = episode { it.downloaded }
        assertEquals(file.path, podcasts.localFile(row.id))
        assertEquals(1, waitFor(podcasts.downloaded) { it.isNotEmpty() }.size)
        downloads.remove(row.id)
        episode { !it.downloaded }
        waitUntil("the file is deleted") { !file.exists() }
        assertNull(podcasts.localFile(row.id))
        downloads.remove(row.id)
    }

    @Test fun saysWhichOneFailed() {
        startDownload().status = DownloadManager.STATUS_FAILED
        androidEndsIt()
        waitUntil("the failure shows") { downloads.failed.value == "Episode 1" }
        episode { it.job == null }
        downloads.consumeFailure()
        assertNull(downloads.failed.value)
    }

    @Test fun waitsForTheOnesThatHaveNotEnded() {
        startDownload().status = DownloadManager.STATUS_RUNNING
        androidEndsIt()
        advance(100)
        assertTrue(episode().downloading)
        assertNull(downloads.failed.value)
    }

    @Test fun unfollowingCancelsItsDownloads() {
        val job = startDownload().id
        podcasts.unfollow(waitFor(podcasts.podcasts) { it.isNotEmpty() }.single().podcast.id)
        waitFor(podcasts.podcasts) { it.isEmpty() }
        assertNull(shadowOf(service).getRequest(job))
        assertFalse(await { downloads.progress() }.containsKey(job))
    }

    @Test fun forgetsTheOnesThatNeverStarted() {
        val row = episode()
        await { app.podcastDb.dao().putDownload(Download(row.id, row.episode.url, job = -1, path = "")) }
        val restarted = Podcasts(app, app.podcastDb, app.library, app.scope)
        waitFor(restarted.episodes(row.episode.podcast)) { rows -> rows.last().job == null }
    }

    @Test fun remembersThemWhenTheAppStartsAgain() {
        val request = startDownload()
        File(request.destination.path!!).apply { parentFile!!.mkdirs() }.writeText("audio")
        request.status = DownloadManager.STATUS_SUCCESSFUL
        val restarted = Podcasts(app, app.podcastDb, app.library, app.scope)
        waitUntil("the download that ended meanwhile is found") { restarted.localFile(episode().id) != null }
        episode { it.downloaded }
        val restartedAgain = Podcasts(app, app.podcastDb, app.library, app.scope)
        waitUntil("it's still there") { restartedAgain.localFile(episode().id) != null }
    }
}
