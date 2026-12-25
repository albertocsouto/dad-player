package com.dadplayer.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.view.KeyEvent
import androidx.core.content.IntentCompat

private val PLAY_KEYS = setOf(KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK)

private val Intent.keyEvent get() = IntentCompat.getParcelableExtra(this, Intent.EXTRA_KEY_EVENT, KeyEvent::class.java)

private val KeyEvent.isFirstPress get() = action == KeyEvent.ACTION_DOWN && repeatCount == 0

/** Runs in [deck] the action of a headphone button. False if it isn't a media button. */
fun handleMediaButton(deck: Deck, intent: Intent): Boolean {
    val key = intent.keyEvent ?: return false
    val action = when (key.keyCode) {
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_HEADSETHOOK -> deck::toggle
        KeyEvent.KEYCODE_MEDIA_PLAY -> deck::resume
        KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.KEYCODE_MEDIA_STOP -> deck::pause
        KeyEvent.KEYCODE_MEDIA_NEXT -> deck::onNextButton
        KeyEvent.KEYCODE_MEDIA_PREVIOUS -> deck::onPreviousButton
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> deck::forward
        KeyEvent.KEYCODE_MEDIA_REWIND -> deck::back
        else -> return false
    }
    if (key.isFirstPress) {
        Deck.withCause("headphones: ${KeyEvent.keyCodeToString(key.keyCode).removePrefix("KEYCODE_MEDIA_")}") { action() }
    }
    return true
}

/** Receives the headphone buttons while [PlaybackService] isn't running, and starts it when one asks to play. */
class MediaButtonReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MEDIA_BUTTON) return
        val key = intent.keyEvent ?: return
        if (key.isFirstPress && key.keyCode in PLAY_KEYS) {
            val service = Intent(context, PlaybackService::class.java).setAction(Intent.ACTION_MEDIA_BUTTON).putExtras(intent)
            context.startForegroundService(service)
        }
    }
}
