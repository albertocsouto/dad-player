package com.dadplayer.playback

import android.os.Handler
import android.os.Looper
import android.os.SystemClock

private const val FADE_MS = 15_000L
private const val FADE_STEP_MS = 250L
private const val MAX_WAIT_MS = 30_000L

/** When a player will pause: at a time of [SystemClock.elapsedRealtime], or at the end of the current track if null. */
data class SleepTimer(val at: Long?)

/** Counts down to the end of a [SleepTimer]. During the last seconds, [onFade] gets a volume factor that falls from 1 to 0. */
class SleepCountdown(private val onFade: (Float) -> Unit, private val onEnd: () -> Unit) {
    private val main = Handler(Looper.getMainLooper())
    private var end = 0L

    fun start(at: Long) {
        cancel()
        end = at
        main.post(tick)
    }

    fun cancel() = main.removeCallbacks(tick)

    private val tick = object : Runnable {
        override fun run() {
            val left = end - SystemClock.elapsedRealtime()
            if (left <= 0) return onEnd()
            val isFading = left < FADE_MS
            if (isFading) onFade(left.toFloat() / FADE_MS)
            main.postDelayed(this, if (isFading) FADE_STEP_MS else minOf(left - FADE_MS + 1, MAX_WAIT_MS))
        }
    }
}
