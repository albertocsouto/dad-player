package com.dadplayer.testing

import android.media.AudioTrack
import android.os.SystemClock
import java.nio.ByteBuffer
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.annotation.RealObject
import org.robolectric.shadows.ShadowAudioTrack

private const val CAPACITY_MS = 500

/**
 * An audio track that takes as long as the sound it gets. Robolectric's plays everything at once, so a song would end before the
 * test could do anything with it.
 */
@Implements(AudioTrack::class)
class RealTimeAudioTrack : ShadowAudioTrack() {
    @RealObject private lateinit var track: AudioTrack
    private var received = 0L
    private var played = 0L
    private var countedAt = 0L

    private val frameBytes get() = track.format.frameSizeInBytes
    private fun framesIn(ms: Long) = ms * track.sampleRate / 1_000

    private fun countPlayed() {
        val now = SystemClock.elapsedRealtime()
        if (track.playState == AudioTrack.PLAYSTATE_PLAYING) played = minOf(received, played + framesIn(now - countedAt))
        countedAt = now
    }

    @Implementation
    override fun native_write_native_bytes(audio: ByteBuffer, position: Int, bytes: Int, format: Int, isBlocking: Boolean): Int {
        countPlayed()
        val room = framesIn(CAPACITY_MS.toLong()) - (received - played)
        val accepted = minOf(bytes.toLong(), room * frameBytes).toInt()
        received += accepted / frameBytes
        return super.native_write_native_bytes(audio, position, accepted, format, isBlocking)
    }

    @Implementation
    override fun getPlaybackHeadPosition(): Int {
        countPlayed()
        return played.toInt()
    }

    @Implementation
    override fun play() {
        countPlayed()
        super.play()
    }

    @Implementation
    override fun flush() {
        super.flush()
        received = 0
        played = 0
    }
}
