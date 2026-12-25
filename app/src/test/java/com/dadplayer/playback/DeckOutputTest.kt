package com.dadplayer.playback

import androidx.media3.exoplayer.ExoPlayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckOutputTest : PlaybackTest() {
    private val exo = ExoPlayer.Builder(app).build()
    private val output = DeckOutput(exo, "Headphones", ::isBluetooth, isRequired = true)

    @Test fun isMutedBeforePausing() {
        output.update(listOf(phone.speaker, phone.headphones)) { throw AssertionError("they are connected") }
        output.gain = 0.5f
        assertEquals(0.5f, exo.volume)
        var volumeWhenPausing: Float? = null
        output.update(listOf(phone.speaker)) { volumeWhenPausing = exo.volume }
        assertEquals("pausing takes a moment, and nothing may sound meanwhile", 0f, volumeWhenPausing)
        assertTrue(output.isMissing)
        exo.release()
    }
}
