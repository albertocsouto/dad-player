package com.dadplayer.playback

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.PowerManager
import androidx.core.content.ContextCompat

/** Logs the changes in the phone that may explain why playback stopped. */
internal object PhoneStateLogger : BroadcastReceiver() {
    private val ACTIONS = listOf(
        Intent.ACTION_SCREEN_OFF,
        Intent.ACTION_SCREEN_ON,
        PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED,
        PowerManager.ACTION_POWER_SAVE_MODE_CHANGED,
        AudioManager.ACTION_AUDIO_BECOMING_NOISY,
    )

    fun start(app: Application) {
        val filter = IntentFilter().apply { ACTIONS.forEach(::addAction) }
        ContextCompat.registerReceiver(app, this, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onReceive(context: Context, intent: Intent) {
        val power = context.getSystemService(PowerManager::class.java)
        val change = when (intent.action) {
            Intent.ACTION_SCREEN_OFF -> "Screen off"
            Intent.ACTION_SCREEN_ON -> "Screen on"
            PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED -> "Doze: ${power.isDeviceIdleMode}"
            PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> "Battery saver: ${power.isPowerSaveMode}"
            AudioManager.ACTION_AUDIO_BECOMING_NOISY -> "Android warns that audio is about to move to the speaker"
            else -> return
        }
        PlaybackLog.add(change)
    }
}
