package com.dadplayer.library

import com.dadplayer.testing.AppTest
import com.dadplayer.testing.FakeStorage
import com.dadplayer.testing.silence
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioFilesTest : AppTest() {
    private val storage = FakeStorage.plug()
    private val files = AudioFiles(app)

    @Test fun findsASingleFile() {
        val file = storage.put("Download/talk.wav", silence(1), modified = 7_000)
        val found = files.find(file)!!
        assertEquals(listOf("talk.wav", "", 7_000L), found.run { listOf(fileName, folder, modified) })
        assertEquals("talk", files.read(found).title)
        assertNull(files.find(storage.file("Download/missing.wav")))
    }

    @Test fun knowsWhetherAFolderIsStillThere() {
        storage.put("Talks/a.mp3", silence(1))
        assertTrue(files.exists(storage.folder("Talks")))
        assertFalse(files.exists(storage.folder("Missing")))
        assertFalse(files.exists(storage.file("Talks")))
    }

    @Test fun aMissingFileCannotBeOpened() {
        assertThrows(IOException::class.java) { open(app, storage.file("missing.mp3")) { } }
    }
}
