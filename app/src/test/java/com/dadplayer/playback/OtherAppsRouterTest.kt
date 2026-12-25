package com.dadplayer.playback

import android.media.AudioAttributes
import org.junit.Assert.assertEquals
import org.junit.Test

private const val MUSIC = AudioAttributes.USAGE_MEDIA
private const val MOVED = "Another app starts playing: Speaker was silenced to move it to the headphones"

class OtherAppsRouterTest : PlaybackTest() {
    private val moves get() = log.count { it == MOVED }

    private fun playOnTheSpeaker() {
        speaker.play(songs(1, seconds = 600))
        speaker.waitToPlay()
        phone.sounds(MUSIC)
        letItPlay(2_000)
    }

    private fun anotherAppPlaysAndStops() {
        phone.sounds(MUSIC, MUSIC)
        letItPlay(1_000)
        phone.sounds(MUSIC)
        letItPlay(1_000)
    }

    @Test fun movesAnAppThatStartsToTheHeadphones() {
        connectHeadphones()
        playOnTheSpeaker()
        anotherAppPlaysAndStops()
        waitForLog(MOVED)
        assertEquals(1, moves)
        speaker.waitToPlay()
    }

    @Test fun doesNotStutterBesideAnAppThatNeverSettles() {
        connectHeadphones()
        playOnTheSpeaker()
        repeat(3) { anotherAppPlaysAndStops() }
        waitUntil("it has moved it three times") { moves == 3 }
        repeat(2) { anotherAppPlaysAndStops() }
        advance(100)
        assertEquals(3, moves)
        speaker.keepPlaying(61_000)
        anotherAppPlaysAndStops()
        waitUntil("it moves apps again") { moves == 4 }
    }

    @Test fun leavesAlarmsShortSoundsAndPhonesWithoutHeadphonesAlone() {
        connectHeadphones()
        playOnTheSpeaker()
        phone.sounds(MUSIC, AudioAttributes.USAGE_ALARM)
        letItPlay(1_000)
        phone.sounds(MUSIC, MUSIC)
        advance(100)
        phone.sounds(MUSIC)
        letItPlay(1_000)
        phone.disconnect()
        anotherAppPlaysAndStops()
        assertEquals(0, moves)
    }
}
