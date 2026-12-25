@file:OptIn(UnstableApi::class)

package com.dadplayer.playback

import android.app.Application
import android.content.Context
import android.media.AudioTrack
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioOutput
import androidx.media3.exoplayer.audio.AudioOutputProvider
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.AudioTrackAudioOutput
import androidx.media3.exoplayer.audio.AudioTrackAudioOutputProvider
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioOutputProvider
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.dadplayer.podcasts.EpisodeSource
import com.dadplayer.podcasts.Http
import java.io.File

/**
 * Selects the Android thread that mixes a player's audio. Each thread plays on a single device, so if both players shared one,
 * they would sound on the same output. [DEFAULT] uses the deep-buffer thread, and [LOW_LATENCY] the primary one.
 */
enum class OutputMode(val performanceMode: Int?) {
    DEFAULT(null),
    LOW_LATENCY(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY),
}

/** Enough to keep playing through a tunnel, or while the phone switches from Wi-Fi to mobile data. */
private const val MIN_BUFFER_MS = 150_000
private const val MAX_BUFFER_MS = 2 * MIN_BUFFER_MS
private const val BACK_BUFFER_MS = 60_000
private const val BUFFER_TO_START_MS = 1_000
private const val BUFFER_TO_RESUME_MS = 2_000

private val MUSIC = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()

/**
 * Creates an ExoPlayer that doesn't handle the audio focus, because [AudioFocus] does it for both. [onTrack] receives each new
 * AudioTrack, on the playback thread.
 */
fun buildDeckPlayer(
    app: Application,
    mode: OutputMode,
    pausesWithoutHeadphones: Boolean,
    episodes: EpisodeSource,
    onTrack: (AudioTrack) -> Unit,
): ExoPlayer = ExoPlayer.Builder(app, ObservableRenderersFactory(app, mode, onTrack))
    .setMediaSourceFactory(DefaultMediaSourceFactory(downloadedOrRemote(app, episodes)))
    .setLoadControl(
        DefaultLoadControl.Builder()
            .setBufferDurationsMs(MIN_BUFFER_MS, MAX_BUFFER_MS, BUFFER_TO_START_MS, BUFFER_TO_RESUME_MS)
            .setBackBuffer(BACK_BUFFER_MS, true)
            .build(),
    )
    .setAudioAttributes(MUSIC, false)
    .setHandleAudioBecomingNoisy(pausesWithoutHeadphones)
    .setWakeMode(C.WAKE_MODE_NETWORK)
    .build()

private fun downloadedOrRemote(app: Application, episodes: EpisodeSource): DataSource.Factory {
    val remote = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent(Http.USER_AGENT)
    return ResolvingDataSource.Factory(DefaultDataSource.Factory(app, remote)) { spec ->
        val downloaded = spec.key?.toLongOrNull()?.let(episodes::localFile)
        if (downloaded != null) spec.withUri(File(downloaded).toUri()) else spec
    }
}

private class ObservableRenderersFactory(app: Application, private val mode: OutputMode, private val onTrack: (AudioTrack) -> Unit) :
    DefaultRenderersFactory(app) {
    override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink {
        val tracks = AudioTrackAudioOutputProvider.Builder(context)
            .setAudioTrackBuilderModifier { builder, _ -> mode.performanceMode?.let(builder::setPerformanceMode) }
            .build()
        val observable = object : ForwardingAudioOutputProvider(tracks) {
            override fun getAudioOutput(config: AudioOutputProvider.OutputConfig): AudioOutput =
                super.getAudioOutput(config).also { (it as? AudioTrackAudioOutput)?.audioTrack?.let(onTrack) }
        }
        return DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
            .setAudioOutputProvider(observable)
            .build()
    }
}
