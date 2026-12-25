package com.dadplayer.playback

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper

/** The app's only audio focus request. [FocusPolicy] decides what it means for the [players]. */
internal class AudioFocus(
    private val audio: AudioManager,
    private val isInCall: () -> Boolean,
    players: () -> List<FocusPolicy.Pausable>,
) {
    private val policy = FocusPolicy(players)
    private var isHeld = false

    /** After a call, the focus comes back about a second before the headphones' audio, so resuming waits for the call to end. */
    private var regainedDuringCall = false

    val isWaiting get() = policy.isWaiting

    private val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build(),
        )
        .setWillPauseWhenDucked(false)
        .setOnAudioFocusChangeListener(::onChange, Handler(Looper.getMainLooper()))
        .build()

    /** Requests the focus before playing. False if Android denies it, for instance during a call. */
    fun request(): Boolean {
        if (isHeld) return true
        val result = audio.requestAudioFocus(request)
        isHeld = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        PlaybackLog.add("Audio focus requested: ${describe(result)}")
        return isHeld
    }

    private fun describe(result: Int) = when (result) {
        AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> "granted"
        AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> "delayed"
        else -> "DENIED (${PlaybackLog.importanceNow()})"
    }

    /** Requests or releases the focus after a change in which players share it. */
    fun update() {
        if (policy.anyWantsToPlay) request() else abandonIfIdle()
    }

    fun abandonIfIdle() {
        if (!isHeld || policy.anyWantsToPlay || policy.isWaiting) return
        audio.abandonAudioFocusRequest(request)
        isHeld = false
        PlaybackLog.add("Audio focus released: nothing is playing")
    }

    fun onCallEnded() {
        if (regainedDuringCall) policy.onGain()
        regainedDuringCall = false
    }

    private fun onChange(change: Int) {
        if (change != AudioManager.AUDIOFOCUS_GAIN) regainedDuringCall = false
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                PlaybackLog.add("Audio focus regained")
                isHeld = true
                if (isInCall()) regainedDuringCall = true else Deck.withCause("audio focus regained") { policy.onGain() }
            }

            AudioManager.AUDIOFOCUS_LOSS -> {
                PlaybackLog.add("Audio focus lost: another app is playing")
                Deck.withCause("another app is playing") { policy.onLoss(transient = false) }
                audio.abandonAudioFocusRequest(request)
                isHeld = false
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                PlaybackLog.add("Audio focus lost temporarily (call, assistant…)")
                Deck.withCause("temporary interruption") { policy.onLoss(transient = true) }
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> PlaybackLog.add("Another app plays over: Android lowers the volume")
        }
    }
}
