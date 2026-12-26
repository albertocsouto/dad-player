package com.dadplayer.playback

import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock

/**
 * An app may take the focus for a moment and return it hours later, such as when the user closes a video the next day. By then,
 * resuming would start the music out of nowhere.
 */
private const val MAX_INTERRUPTION_MS = 5 * 60_000L

/** The app's only audio focus request. [FocusPolicy] decides what it means for the [players]. */
internal class AudioFocus(
    private val audio: AudioManager,
    private val isInCall: () -> Boolean,
    players: () -> List<FocusPolicy.Pausable>,
) {
    private val main = Handler(Looper.getMainLooper())
    private val policy = FocusPolicy(players)
    private var isHeld = false

    /** Whether Android will return the focus when the apps that took it release it. */
    private var isInLine = false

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
        .setOnAudioFocusChangeListener(::onChange, main)
        .build()

    /**
     * Requests the focus before playing. False if Android denies it, for instance during a call. After playing something during an
     * interruption, the user decides, so its end changes nothing.
     */
    fun request(): Boolean {
        if (isHeld) return true
        val result = audio.requestAudioFocus(request)
        PlaybackLog.add("Audio focus requested: ${describe(result)}")
        if (result != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        isHeld = true
        isInLine = true
        stopWaiting()
        return true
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
        if (!isInLine || policy.anyWantsToPlay || policy.isWaiting) return
        release()
        PlaybackLog.add("Audio focus released: nothing is playing")
    }

    private fun release() {
        main.removeCallbacks(timer)
        audio.abandonAudioFocusRequest(request)
        isHeld = false
        isInLine = false
    }

    /** The timer stops while the phone sleeps, so the time is checked again when the focus comes back. */
    private var interruptedAt = 0L
    private val isTooLong get() = SystemClock.elapsedRealtime() - interruptedAt >= MAX_INTERRUPTION_MS
    private val timer = Runnable { if (isInCall()) startTimer() else giveUp() }

    private fun startTimer() {
        interruptedAt = SystemClock.elapsedRealtime()
        main.removeCallbacks(timer)
        main.postDelayed(timer, MAX_INTERRUPTION_MS)
    }

    private fun giveUp() {
        PlaybackLog.add("The interruption is too long: nothing will resume by itself")
        stopWaiting()
        abandonIfIdle()
    }

    private fun stopWaiting() {
        main.removeCallbacks(timer)
        policy.forget()
    }

    /** However long the call was, the interruption counts from its end. */
    fun onCallEnded() {
        if (regainedDuringCall) {
            policy.onGain()
        } else if (policy.isWaiting) {
            startTimer()
        }
        regainedDuringCall = false
    }

    private fun onGain() {
        isHeld = true
        main.removeCallbacks(timer)
        when {
            isInCall() -> regainedDuringCall = true
            isTooLong -> giveUp()
            else -> Deck.withCause("audio focus regained") { policy.onGain() }
        }
    }

    private fun onChange(change: Int) {
        if (change != AudioManager.AUDIOFOCUS_GAIN) regainedDuringCall = false
        when (change) {
            AudioManager.AUDIOFOCUS_GAIN -> {
                PlaybackLog.add("Audio focus regained")
                onGain()
            }

            AudioManager.AUDIOFOCUS_LOSS -> {
                PlaybackLog.add("Audio focus lost: another app is playing")
                Deck.withCause("another app is playing") { policy.onLoss(transient = false) }
                release()
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                PlaybackLog.add("Audio focus lost temporarily (call, assistant…)")
                isHeld = false
                startTimer()
                Deck.withCause("temporary interruption") { policy.onLoss(transient = true) }
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> PlaybackLog.add("Another app plays over: Android lowers the volume")
        }
    }
}
