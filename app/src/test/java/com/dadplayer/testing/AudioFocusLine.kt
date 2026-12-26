package com.dadplayer.testing

import android.media.AudioFocusRequest as FocusRequest
import android.media.AudioManager
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAudioManager

/** Knows whether the app is in Android's line for the audio focus. Robolectric only remembers the last request and the last release. */
@Implements(AudioManager::class)
class AudioFocusLine : ShadowAudioManager() {
    var hasTheApp = false

    @Implementation
    override fun requestAudioFocus(request: FocusRequest): Int = super.requestAudioFocus(request).also {
        if (it == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) hasTheApp = true
    }

    @Implementation
    override fun abandonAudioFocusRequest(request: FocusRequest): Int {
        hasTheApp = false
        return super.abandonAudioFocusRequest(request)
    }
}
