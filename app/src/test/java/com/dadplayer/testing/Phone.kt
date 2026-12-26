package com.dadplayer.testing

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Looper
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.AudioDeviceInfoBuilder
import org.robolectric.shadows.ShadowAudioTrack
import org.robolectric.util.ReflectionHelpers

private const val MUSIC = AudioManager.STREAM_MUSIC
private const val NORMAL_VOLUME = 9

/** What surrounds the app: the speaker, the headphones, the calls and the other apps. */
class Phone(context: Context) {
    val audio: AudioManager = context.getSystemService(AudioManager::class.java)
    private val shadow = Shadow.extract<AudioFocusLine>(audio)

    val speaker = device(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, id = 1)
    val headphones = device(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, id = 2)

    var volume: Int
        get() = audio.getStreamVolume(MUSIC)
        set(value) = audio.setStreamVolume(MUSIC, value, 0)

    val loudest get() = audio.getStreamMaxVolume(MUSIC)

    init {
        shadow.setOutputDevices(listOf(speaker))
        soundGoesTo(speaker)
        volume = NORMAL_VOLUME
    }

    fun device(type: Int, id: Int): AudioDeviceInfo = AudioDeviceInfoBuilder.newBuilder().setType(type).build().also {
        val port = ReflectionHelpers.getField<Any>(it, "mPort")
        ReflectionHelpers.setField(ReflectionHelpers.getField(port, "mHandle"), "mId", id)
    }

    fun connect(device: AudioDeviceInfo = headphones) {
        shadow.addOutputDevice(device, false)
        tellTheApp { it.onAudioDevicesAdded(arrayOf(device)) }
    }

    fun disconnect(device: AudioDeviceInfo = headphones) {
        shadow.removeOutputDevice(device, false)
        tellTheApp { it.onAudioDevicesRemoved(arrayOf(device)) }
    }

    /** Robolectric would tell ExoPlayer too, but on the wrong thread. */
    private fun tellTheApp(news: (AudioDeviceCallback) -> Unit) {
        val listeners = ReflectionHelpers.getField<Set<AudioDeviceCallback>>(shadow, "audioDeviceCallbacks")
        listeners.filter { it.javaClass.name.startsWith("com.dadplayer") }.forEach(news)
        idle()
    }

    /** Where Android really sends the sound of the app. */
    fun soundGoesTo(device: AudioDeviceInfo?) = ShadowAudioTrack.setRoutedDevice(device)

    fun startCall() = changeMode(AudioManager.MODE_IN_CALL)

    fun endCall() = changeMode(AudioManager.MODE_NORMAL)

    private fun changeMode(mode: Int) {
        audio.mode = mode
        idle()
    }

    fun denyFocus(result: Int = AudioManager.AUDIOFOCUS_REQUEST_FAILED) = shadow.setNextFocusRequestResponse(result)

    /** Whether the app has the audio focus, or will get it back after an interruption. */
    val isAppInFocusLine get() = shadow.hasTheApp

    fun changeFocus(change: Int) {
        if (change == AudioManager.AUDIOFOCUS_LOSS) shadow.hasTheApp = false
        shadow.lastAudioFocusRequest.listener.onAudioFocusChange(change)
        idle()
    }

    /** The sounds active in the whole phone, one for each of [usages]. */
    fun sounds(vararg usages: Int) {
        shadow.setActivePlaybackConfigurationsFor(usages.map { AudioAttributes.Builder().setUsage(it).build() }, true)
        idle()
    }

    fun mute(isMuted: Boolean) = shadow.setIsStreamMute(MUSIC, isMuted)

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
}
