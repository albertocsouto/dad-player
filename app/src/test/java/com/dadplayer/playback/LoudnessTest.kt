package com.dadplayer.playback

import kotlin.math.log10
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LoudnessTest {
    /** 10 steps, 5 dB each: step 10 is 0 dB, step 1 is -45 dB. */
    private val scale = Scale(10) { if (it == 0) Float.NEGATIVE_INFINITY else (it - 10) * 5f }
    private fun db(gain: Float) = 20 * log10(gain)
    private fun speaker(level: Float, phoneStep: Int?, limit: Float = 1f, isOnlyOutput: Boolean = false) = SpeakerLevel(scale, level, phoneStep, limit, isOnlyOutput)

    @Test fun gainOnlyLowers() {
        assertEquals(1f, scale.gain(0.4f, 4), 0.001f)
        assertEquals("two steps quieter than the phone", -10f, db(scale.gain(0.4f, 6)), 0.01f)
        assertEquals("between two steps", -2.5f, db(scale.gain(0.35f, 4)), 0.01f)
        assertEquals("Android would clip a higher gain", 1f, scale.gain(1f, 4), 0f)
    }

    @Test fun silenceHasNoGain() {
        assertEquals(0f, scale.gain(0f, 5), 0f)
        assertEquals("the phone's speaker is muted", 0f, scale.gain(0.5f, 0), 0f)
        assertTrue(scale.gain(0.01f, 1) in 0f..0.2f)
        assertEquals("a low level isn't silence", 1, scale.step(0.01f))
        assertEquals(0, scale.step(0f))
    }

    @Test fun gainGrowsWithTheLevel() {
        val gains = (0..100).map { scale.gain(it / 100f, 7) }
        assertEquals(gains.sorted(), gains)
    }

    @Test fun aScaleReadDuringACallIsNotTrusted() {
        val silent = Scale(10) { Float.NEGATIVE_INFINITY }
        val unknown = Scale(10) { null }
        for (s in listOf(silent, unknown)) {
            for (step in 0..10) {
                for (level in 0..100) {
                    assertTrue("NaN would crash the player", s.gain(level / 100f, step) in 0f..1f)
                }
            }
        }
        assertEquals(-25f, db(silent.gain(0.5f, 10)), 0.01f)
    }

    @Test fun withoutHeadphonesItIsThePhoneVolume() {
        val s = speaker(0.5f, 5, isOnlyOutput = true)
        s.onPhoneStep(8)
        assertEquals(0.8f, s.level, 0.001f)
        assertEquals(1f, s.gain, 0.001f)
    }

    @Test fun neverGoesAboveTheLimit() {
        val s = speaker(0.5f, 5, limit = 0.6f, isOnlyOutput = true)
        s.onPhoneStep(10)
        assertEquals(0.6f, s.level, 0.001f)
        assertEquals(-20f, db(s.gain), 0.01f)
        s.onHeadphonesConnected()
        s.choose(1f)
        assertEquals(0.6f, s.level, 0.001f)
        assertEquals(-20f, db(s.gain), 0.01f)
    }

    @Test fun loweringTheLimitLowersTheLevel() {
        val s = speaker(0.9f, 9)
        s.limit = 0.5f
        assertEquals(0.5f, s.level, 0.001f)
        s.limit = 1f
        assertEquals("raising the limit doesn't raise the level", 0.5f, s.level, 0.001f)
    }

    @Test fun withHeadphonesTheLevelIsIndependent() {
        val s = speaker(0.4f, 4, isOnlyOutput = true)
        s.onHeadphonesConnected()
        assertEquals("connecting doesn't change it", 1f, s.gain, 0.001f)
        s.choose(0.2f)
        assertEquals(-10f, db(s.gain), 0.01f)
        assertNull(s.requiredStep)
    }

    @Test fun aLouderLevelNeedsToRaiseThePhone() {
        val s = speaker(0.4f, 4)
        s.choose(0.75f)
        assertEquals(8, s.requiredStep)
        s.onRaised(8)
        assertNull(s.requiredStep)
        assertEquals(0.75f, s.level, 0.001f)
        assertEquals("the exact level, between two steps", -2.5f, db(s.gain), 0.01f)
        s.choose(0.8f)
        assertNull("the phone is already loud enough", s.requiredStep)
    }

    @Test fun followsTheChangesOfThePhone() {
        val s = speaker(0.6f, 8)
        s.onPhoneStep(9)
        assertEquals(0.7f, s.level, 0.001f)
        s.onPhoneStep(9)
        assertEquals(0.7f, s.level, 0.001f)
        val notRaisedYet = 1f
        s.choose(notRaisedYet)
        s.onPhoneStep(8)
        assertEquals(0.8f, s.level, 0.001f)
    }

    @Test fun learningThePhoneStepDoesNotChangeTheLevel() {
        val s = speaker(0.4f, phoneStep = null)
        assertNull("an unknown step counts as the loudest", s.requiredStep)
        s.onPhoneStep(5)
        assertEquals(0.4f, s.level, 0.001f)
        s.onPhoneStep(6)
        assertEquals("later changes do count", 0.5f, s.level, 0.001f)
    }

    @Test fun takesThePhoneLevelAfterSilence() {
        val s = speaker(0.4f, 8)
        s.onPhoneStep(0)
        assertEquals(0f, s.level, 0f)
        s.choose(0.5f)
        assertEquals(5, s.requiredStep)
        s.onPhoneStep(3)
        assertEquals(0.3f, s.level, 0.001f)
    }

    @Test fun disconnectingKeepsTheLoudnessWhilePlaying() {
        assertEquals(8, speaker(0.8f, 4).onHeadphonesDisconnected(4, isPlaying = true))
        assertEquals(2, speaker(0.2f, 4).onHeadphonesDisconnected(4, isPlaying = true))
        val same = speaker(0.4f, 4)
        assertNull(same.onHeadphonesDisconnected(4, isPlaying = true))
        assertEquals(1f, same.gain, 0.001f)
    }

    @Test fun disconnectingNeverGetsLouderWhilePaused() {
        val quiet = speaker(0.8f, 4)
        assertNull(quiet.onHeadphonesDisconnected(4, isPlaying = false))
        assertEquals(0.4f, quiet.level, 0.001f)
        assertEquals("doesn't take the phone's 0.8", 2, speaker(0.2f, 8).onHeadphonesDisconnected(8, isPlaying = false))
    }

    @Test fun atTheLimitThePhoneDoesNotChange() {
        val s = speaker(0.6f, 9, limit = 0.6f)
        assertNull(s.onHeadphonesDisconnected(9, isPlaying = true))
        assertEquals(0.6f, s.level, 0.001f)
        assertTrue(s.gain < 1f)
        assertEquals(6, speaker(0.6f, 3, limit = 0.6f).onHeadphonesDisconnected(3, isPlaying = true))
    }
}
