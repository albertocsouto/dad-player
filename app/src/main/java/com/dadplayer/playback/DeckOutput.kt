@file:OptIn(UnstableApi::class)

package com.dadplayer.playback

import android.media.AudioDeviceInfo
import android.media.AudioRouting
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer

/** Android doesn't always notify a change of route, so it's checked this long after playback starts. */
private const val ROUTE_CHECK_MS = 1_000L

fun isSpeaker(device: AudioDeviceInfo) = device.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER

fun isBluetooth(device: AudioDeviceInfo) =
    device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || device.type == AudioDeviceInfo.TYPE_BLE_HEADSET

/**
 * Where a player sounds and how loud.
 *
 * @param accepts whether a device is this player's output.
 * @param isRequired whether the player stays silent without that output, instead of playing elsewhere.
 */
internal class DeckOutput(
    private val exo: ExoPlayer,
    private val title: String,
    private val accepts: (AudioDeviceInfo) -> Boolean,
    private val isRequired: Boolean,
) {
    private val main = Handler(Looper.getMainLooper())
    private var audioTrack: AudioTrack? = null

    /** The output this player should use, if it's connected. */
    var device by mutableStateOf<AudioDeviceInfo?>(null)
        private set

    /** The output Android is really using. */
    var routed by mutableStateOf<AudioDeviceInfo?>(null)
        private set

    val isMissing get() = isRequired && device == null

    /** For a moment after a call, Android may send the headphones' player to the speaker. */
    private val isMisrouted get() = isRequired && routed?.let(::isSpeaker) == true

    /** Multiplies the sound, from 0 to 1. Set by [Volumes]. */
    var gain = 1f
        set(value) {
            field = value
            applyVolume()
        }

    /** A second factor, for the sleep timer. */
    var fade = 1f
        set(value) {
            field = value
            applyVolume()
        }

    private fun applyVolume() {
        exo.volume = if (isMissing || isMisrouted) 0f else gain * fade
    }

    /** Follows the [connected] outputs. [onMissing] is called when the one this player requires is gone. */
    fun update(connected: List<AudioDeviceInfo>, onMissing: () -> Unit) {
        val route = route(connected, accepts, isRequired)
        if (route.device?.id != device?.id) PlaybackLog.add("$title: its output is ${PlaybackLog.describe(route.device)}")
        if (route.blocked) {
            muteBeforePausing()
            onMissing()
        }
        device = route.device
        exo.setPreferredAudioDevice(route.device)
        applyVolume()
    }

    /** Pausing takes a moment, and not even one sample may reach another output. */
    private fun muteBeforePausing() {
        exo.volume = 0f
    }

    /** Called on the playback thread each time ExoPlayer creates an AudioTrack. */
    fun onAudioTrack(track: AudioTrack) {
        val sampleRate = track.sampleRate
        track.addOnRoutingChangedListener(AudioRouting.OnRoutingChangedListener { onRouted(it.routedDevice) }, main)
        main.post {
            audioTrack = track
            PlaybackLog.add("$title: new audio track ($sampleRate Hz)")
            onRouted(track.routedDevice)
        }
    }

    fun checkRouteSoon() {
        main.postDelayed({ audioTrack?.let { onRouted(it.routedDevice) } }, ROUTE_CHECK_MS)
    }

    private fun onRouted(to: AudioDeviceInfo?) {
        val hasChanged = to?.id != routed?.id
        routed = to
        if (hasChanged) PlaybackLog.add("$title: plays on ${PlaybackLog.describe(to)}" + if (isMisrouted) ", muted" else "")
        applyVolume()
    }

    /**
     * Stops the sound without pausing the player, so nothing else notices. Meanwhile Android's media volume is that of the other
     * player's output, which is what [Volumes] needs.
     */
    fun setSilenced(silenced: Boolean) {
        val track = audioTrack?.takeIf { it.state == AudioTrack.STATE_INITIALIZED } ?: return
        try {
            if (silenced) {
                track.pause()
            } else if (exo.isPlaying) {
                track.play()
            }
        } catch (_: IllegalStateException) {
            PlaybackLog.add("$title: its audio track was released while silencing it")
        }
    }
}
