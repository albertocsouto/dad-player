package com.dadplayer.playback

import android.content.Intent
import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

class MediaButtonsTest : PlaybackTest() {
    private fun button(code: Int, action: Int = KeyEvent.ACTION_DOWN, repeat: Int = 0) = Intent(Intent.ACTION_MEDIA_BUTTON).putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(0, 0, action, code, repeat))

    private fun press(code: Int) = assertTrue(handleMediaButton(speaker, button(code)))

    @Test fun eachButtonDoesItsJob() {
        speaker.play(listOf(episode(-1, seconds = 300)))
        speaker.waitToPlay()
        press(KeyEvent.KEYCODE_MEDIA_PAUSE)
        assertFalse(speaker.wantsToPlay)
        press(KeyEvent.KEYCODE_MEDIA_PLAY)
        assertTrue(speaker.wantsToPlay)
        press(KeyEvent.KEYCODE_MEDIA_STOP)
        press(KeyEvent.KEYCODE_HEADSETHOOK)
        assertTrue(speaker.wantsToPlay)
        press(KeyEvent.KEYCODE_MEDIA_NEXT)
        press(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD)
        assertTrue(speaker.positionMs >= 2 * FORWARD_MS)
        press(KeyEvent.KEYCODE_MEDIA_PREVIOUS)
        press(KeyEvent.KEYCODE_MEDIA_REWIND)
        assertTrue(speaker.positionMs < 2 * FORWARD_MS)
        waitForLog("Speaker: ⏸ pause (headphones: ")
    }

    @Test fun onlyTheFirstPressCounts() {
        speaker.play(songs(1, seconds = 60))
        assertTrue(handleMediaButton(speaker, button(KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.ACTION_UP)))
        assertTrue(handleMediaButton(speaker, button(KeyEvent.KEYCODE_MEDIA_PAUSE, repeat = 1)))
        assertTrue(speaker.wantsToPlay)
        assertFalse(handleMediaButton(speaker, button(KeyEvent.KEYCODE_VOLUME_UP)))
        assertFalse(handleMediaButton(speaker, Intent(Intent.ACTION_MEDIA_BUTTON)))
    }

    private fun startedBy(intent: Intent): Intent? {
        MediaButtonReceiver().onReceive(app, intent)
        return shadowOf(app).nextStartedService
    }

    @Test fun aButtonToPlayStartsTheService() {
        assertEquals(PlaybackService::class.java.name, startedBy(button(KeyEvent.KEYCODE_MEDIA_PLAY))!!.component!!.className)
        assertNull(startedBy(button(KeyEvent.KEYCODE_MEDIA_PAUSE)))
        assertNull(startedBy(button(KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.ACTION_UP)))
        assertNull(startedBy(Intent(Intent.ACTION_MEDIA_BUTTON)))
        assertNull(startedBy(Intent("other")))
    }
}
