package com.dadplayer.library

import android.graphics.Bitmap
import coil3.ImageLoader
import coil3.fetch.ImageFetchResult
import coil3.request.Options
import coil3.size.Size
import com.dadplayer.testing.AppTest
import com.dadplayer.testing.FakeStorage
import com.dadplayer.testing.FakeWeb
import com.dadplayer.testing.silence
import com.dadplayer.testing.tagged
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

private const val IMAGE = "https://podcasts.example/cover.png"

class CoversTest : AppTest() {
    private val storage = FakeStorage.plug()
    private val withPicture = Track(1, "a", uri = storage.put("a.mp3", tagged("v23.mp3")).toString(), modified = 5)
    private val withoutPicture = Track(2, "b", uri = storage.put("b.wav", silence(1)).toString())
    private val folderImage = storage.put("cover.png", tagged("cover.png")).toString()

    private fun cover(track: Track): Bitmap? = coverBitmap(app, track, 64)

    @Test fun comesFromTheFileThenItsFolderThenNowhere() {
        assertNotNull(cover(withPicture))
        assertNotNull(cover(withoutPicture.copy(cover = folderImage)))
        assertNull(cover(withoutPicture))
        assertNull(cover(withoutPicture.copy(cover = storage.file("missing.png").toString())))
    }

    @Test fun comesFromTheWebForPodcasts() {
        val episode = Track(-1, "c", cover = IMAGE)
        assertNull(cover(episode))
        FakeWeb.publish(IMAGE, tagged("cover.png"))
        assertNotNull(cover(episode))
        assertNotNull(cover(episode))
        assertEquals(2, FakeWeb.requestsTo(IMAGE).size)
    }

    private fun fetch(track: Track, size: Size) = await {
        val options = Options(app, size = size)
        CoverFetcher.Factory(app).create(Cover(track), options, ImageLoader(app)).fetch() as ImageFetchResult
    }

    @Test fun theImageLoaderGetsItAtAnySize() {
        assertNotNull(fetch(withPicture, Size(10, 10)).image)
        assertNotNull(fetch(withPicture, Size.ORIGINAL).image)
        assertThrows(IOException::class.java) { fetch(withoutPicture, Size.ORIGINAL) }
        assertNotNull(app.newImageLoader(app))
    }

    @Test fun theSameWebImageIsCachedOnce() {
        val keyer = CoverKeyer()
        assertEquals(IMAGE, keyer.key(Cover(Track(-1, "c", cover = IMAGE)), Options(app)))
        assertEquals("cover:1:5:", keyer.key(Cover(withPicture), Options(app)))
    }
}
