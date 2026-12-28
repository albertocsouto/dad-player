package com.dadplayer.playback

import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Shorter sounds are ignored: a game effect, or one of the app's own tracks being replaced by the next. */
private const val SETTLE_MS = 250L

/** How long the speaker is silent. Android takes about 50 ms to reroute the other app, which needs 150 more to sound (measured). */
private const val SILENCE_MS = 250L

/** Prevents stuttering beside an app that starts and stops all the time. */
private const val MAX_MOVES_PER_MINUTE = 3
private const val MINUTE_MS = 60_000L

/** The speaker's player must have been playing for this long for a new sound to be from another app. */
private const val ALREADY_PLAYING_MS = 1_000L

/**
 * Keeps other apps on the headphones while the speaker's player is playing.
 *
 * When every active sound has a preferred output, Android sends whatever starts next there too. So with only the speaker's
 * player active, another app would start on the speaker even with headphones connected. If the player is silent for an instant,
 * Android decides again, and moves the other app to the headphones for good.
 *
 * Android doesn't tell which app plays or where, only how many sounds are active. That's why this happens every time another app
 * starts while the speaker's player is playing.
 *
 * With the headphones' player active too, Android already chooses the headphones. Besides, it counts that player's sound before the
 * player says it's playing, so it would look like another app.
 */
class OtherAppsRouter(
    private val audio: AudioManager,
    private val scope: CoroutineScope,
    private val speaker: Deck,
    private val headphones: Deck,
) {
    /** The lowest count of other apps' sounds since the last check. If it's zero, the current ones have just started. */
    private var fewestOthers = 0
    private var settling: Job? = null
    private var isMoving = false
    private var speakerPlayingSince: Long? = null
    private val recentMoves = ArrayDeque<Long>()

    init {
        val callback = object : AudioManager.AudioPlaybackCallback() {
            override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) = onPlaybackChanged(configs)
        }
        audio.registerAudioPlaybackCallback(callback, Handler(Looper.getMainLooper()))
    }

    private fun countOthers(configs: List<AudioPlaybackConfiguration>): Int {
        val own = listOf(speaker, headphones).count { it.isPlaying }
        return (configs.count { it.audioAttributes.usage in MUSIC_USAGES } - own).coerceAtLeast(0)
    }

    private fun onPlaybackChanged(configs: List<AudioPlaybackConfiguration>) {
        val now = SystemClock.elapsedRealtime()
        speakerPlayingSince = if (speaker.isPlaying) speakerPlayingSince ?: now else null
        if (isMoving) return
        fewestOthers = minOf(fewestOthers, countOthers(configs))
        settling?.cancel()
        settling = scope.launch {
            delay(SETTLE_MS)
            val others = countOthers(audio.activePlaybackConfigurations)
            val hasStarted = others > 0 && fewestOthers == 0
            fewestOthers = others
            val wasSpeakerPlaying = speaker.isPlaying && now - (speakerPlayingSince ?: now) > ALREADY_PLAYING_MS
            val goesToTheSpeaker = headphones.device != null && !headphones.wantsToPlay
            if (hasStarted && wasSpeakerPlaying && goesToTheSpeaker) moveToHeadphones()
        }
    }

    private fun moveToHeadphones() {
        val now = SystemClock.elapsedRealtime()
        while (recentMoves.isNotEmpty() && now - recentMoves.first() > MINUTE_MS) recentMoves.removeFirst()
        if (recentMoves.size >= MAX_MOVES_PER_MINUTE) return
        recentMoves += now
        isMoving = true
        scope.launch {
            speaker.setSilenced(true)
            delay(SILENCE_MS)
            speaker.setSilenced(false)
            PlaybackLog.add("Another app starts playing: ${speaker.title} was silenced to move it to the headphones")
            delay(SETTLE_MS)
            fewestOthers = countOthers(audio.activePlaybackConfigurations)
            isMoving = false
        }
    }

    private companion object {
        val MUSIC_USAGES = setOf(AudioAttributes.USAGE_MEDIA, AudioAttributes.USAGE_GAME, AudioAttributes.USAGE_UNKNOWN)
    }
}
