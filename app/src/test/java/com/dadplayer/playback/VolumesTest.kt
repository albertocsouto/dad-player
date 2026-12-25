package com.dadplayer.playback

import android.content.Intent
import android.database.ContentObserver
import android.provider.Settings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

private const val SPEAKER_SETTING = "volume_music_speaker"
private const val SPEAKER_DEVICE = 2
private const val HEADPHONES_DEVICE = 128
private const val SETTLED_MS = 3_000L

class VolumesTest : PlaybackTest() {
    private val volumes get() = decks.volumes
    private fun level(step: Int) = step.toFloat() / phone.loudest

    /** Android announces that its media volume is now that of [device]. */
    private fun androidSwitchesTo(device: Int, stream: Int = 3) {
        app.sendBroadcast(
            Intent("android.media.STREAM_DEVICES_CHANGED_ACTION")
                .putExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", stream)
                .putExtra("android.media.EXTRA_VOLUME_STREAM_DEVICES", device),
        )
        advance(0)
    }

    private fun androidStoresTheSpeakerAt(step: Int) {
        Settings.System.putInt(app.contentResolver, SPEAKER_SETTING, step)
        val address = Settings.System.getUriFor(SPEAKER_SETTING)
        shadowOf(app.contentResolver).getContentObservers(address).forEach { observer: ContentObserver -> observer.dispatchChange(false, address) }
        advance(0)
    }

    private fun playBoth() {
        androidStoresTheSpeakerAt(9)
        connectHeadphones()
        val songs = songs(2, seconds = 300)
        speaker.play(songs.take(1))
        headphones.play(songs.drop(1))
        speaker.waitToPlay()
        headphones.waitToPlay()
        androidSwitchesTo(HEADPHONES_DEVICE)
        letItPlay(SETTLED_MS)
    }

    @Test fun withoutHeadphonesItIsThePhonesVolume() {
        assertFalse(volumes.areSeparate)
        volumes.change(speaker, level(5))
        assertEquals(5, phone.volume)
        assertEquals(level(5), speaker.volume)
        volumes.step(speaker, up = true)
        assertEquals(6, phone.volume)
        volumes.step(speaker, up = false)
        assertEquals(5, phone.volume)
        phone.volume = 3
        volumes.refresh()
        assertEquals(level(3), speaker.volume)
        phone.mute(true)
        volumes.refresh()
        assertEquals(0f, speaker.volume)
        volumes.change(headphones, 1f)
        assertEquals("they aren't connected", 3, phone.volume)
    }

    @Test fun theLimitHoldsTheSpeakerDown() {
        volumes.changeLimit(level(6))
        volumes.change(speaker, 1f)
        assertEquals(6, phone.volume)
        assertEquals(level(6), speaker.volume)
        volumes.changeLimit(0f)
        assertTrue(volumes.limit > 0)
    }

    @Test fun withHeadphonesEachPlayerHasItsOwn() {
        playBoth()
        assertTrue(volumes.areSeparate)
        assertEquals(level(9), speaker.volume)
        volumes.change(headphones, level(12))
        assertEquals(12, phone.volume)
        assertEquals(level(12), headphones.volume)
        volumes.change(speaker, level(4))
        assertEquals("the headphones stay", 12, phone.volume)
        assertEquals(level(4), speaker.volume)
        assertTrue(speaker.loudness < 1f)
        assertEquals(1f, headphones.loudness)
    }

    @Test fun raisingTheSpeakerSilencesTheHeadphonesForAnInstant() {
        playBoth()
        volumes.change(speaker, level(13))
        advance(450)
        androidSwitchesTo(SPEAKER_DEVICE)
        advance(100)
        assertEquals(13, phone.volume)
        androidStoresTheSpeakerAt(13)
        waitForLog("Speaker: raised to step 13 of ${phone.loudest}")
        androidSwitchesTo(HEADPHONES_DEVICE)
        letItPlay(SETTLED_MS)
        assertEquals(level(13), speaker.volume)
        assertTrue(headphones.isPlaying)
    }

    @Test fun ifAndroidDoesNotSwitchTheSpeakerStaysAsLoudAsItWas() {
        playBoth()
        volumes.change(speaker, level(13))
        letItPlay(SETTLED_MS)
        waitForLog("Speaker: its volume can't be raised now")
        assertEquals(level(9), speaker.volume)
        volumes.change(speaker, level(13))
        volumes.change(speaker, level(3))
        letItPlay(SETTLED_MS)
        assertEquals("the last touch wins", level(3), speaker.volume)
    }

    @Test fun theVolumeOfTheHeadphonesWaitsWhileOnlyTheSpeakerPlays() {
        playBoth()
        headphones.pause()
        headphones.waitToStop()
        androidSwitchesTo(SPEAKER_DEVICE)
        letItPlay(SETTLED_MS)
        volumes.change(headphones, level(4))
        assertEquals(level(4), headphones.volume)
        assertEquals("Android's volume is the speaker's now", 9, phone.volume)
        headphones.resume()
        headphones.waitToPlay()
        androidSwitchesTo(HEADPHONES_DEVICE)
        letItPlay(SETTLED_MS)
        assertEquals(4, phone.volume)
        assertEquals(1f, headphones.loudness)
    }

    @Test fun withTheSpeakerAloneItRisesAtOnce() {
        playBoth()
        headphones.pause()
        headphones.waitToStop()
        androidSwitchesTo(SPEAKER_DEVICE)
        volumes.change(speaker, level(14))
        advance(500)
        assertEquals(14, phone.volume)
    }

    @Test fun whenTheHeadphonesGoTheSpeakerKeepsItsLevel() {
        playBoth()
        volumes.change(speaker, level(4))
        phone.disconnect()
        letItPlay(SETTLED_MS)
        assertFalse(volumes.areSeparate)
        assertEquals(4, phone.volume)
        assertEquals(level(4), speaker.volume)
        phone.connect()
        phone.disconnect()
        phone.connect()
        letItPlay(SETTLED_MS)
        assertTrue(volumes.areSeparate)
    }

    @Test fun ignoresTheOtherStreams() {
        volumes
        phone.volume = 2
        androidSwitchesTo(SPEAKER_DEVICE, stream = 5)
        assertEquals(level(9), speaker.volume)
        androidSwitchesTo(device = 0)
        assertEquals(level(2), speaker.volume)
    }

    @Test fun restoresTheSpeakerOnlyWithHeadphones() {
        volumes.restoreSpeaker(level(2))
        assertEquals(level(9), speaker.volume)
        connectHeadphones()
        letItPlay(SETTLED_MS)
        volumes.restoreSpeaker(level(2))
        assertEquals(level(2), speaker.volume)
    }

    @Test fun startsWithTheHeadphonesConnected() {
        Settings.System.putInt(app.contentResolver, SPEAKER_SETTING, 7)
        phone.connect()
        assertTrue(volumes.areSeparate)
        assertEquals(level(7), speaker.volume)
        assertEquals(level(9), headphones.volume)
    }
}
