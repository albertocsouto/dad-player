package com.dadplayer.playback

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.MediaMetadata
import android.media.VolumeProvider
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.SystemClock
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.library.coverBitmap
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val COVER_PX = 512
private const val POSITION_TOLERANCE_MS = 500

/**
 * What Android shows of a player, and the buttons it offers: the media card, the lock screen and the headphones.
 *
 * Bluetooth follows a single player per app, and headphones send "play" or "pause" depending on what it reports. That's why only
 * the session of the headphones' player is [isActive]. The other one's card works the same without it. Making it active while
 * it's bound to the speaker (see [SpeakerRoute]) would make Android treat the app as if it were casting: it would hide the other
 * card, and the volume keys would no longer control the headphones.
 */
class DeckSession(
    private val context: Context,
    private val deck: Deck,
    private val scope: CoroutineScope,
    isActive: Boolean,
    openApp: PendingIntent,
) {
    private data class ShownTrack(val id: Long?, val durationMs: Long, val cover: Bitmap?)

    private val session = MediaSession(context, deck.id)
    val token: MediaSession.Token get() = session.sessionToken

    private var shownTrack: ShownTrack? = null
    private var shownState: PlaybackState? = null
    private var loadingCover: Job? = null
    private var routingId: String? = null

    init {
        session.setSessionActivity(openApp)
        session.setMediaButtonBroadcastReceiver(ComponentName(context, MediaButtonReceiver::class.java))
        session.setCallback(Callback())
        update()
        session.isActive = isActive
    }

    private inner class Callback : MediaSession.Callback() {
        override fun onPlay() = perform(deck::resume)

        override fun onPause() = perform(deck::pause)

        override fun onStop() = perform(deck::pause)

        override fun onSkipToNext() = perform(deck::onNextButton)

        override fun onSkipToPrevious() = perform(deck::onPreviousButton)

        override fun onFastForward() = perform(deck::forward)

        override fun onRewind() = perform(deck::back)

        override fun onSeekTo(pos: Long) = perform { deck.seekTo(pos) }

        override fun onCustomAction(action: String, extras: Bundle?) = perform {
            if (action ==
                ACTION_FORWARD
            ) {
                deck.forward()
            } else {
                deck.back()
            }
        }

        /** Android may send the headphones' buttons to either session, but they always control the headphones' player. */
        override fun onMediaButtonEvent(intent: Intent) = handleMediaButton(context.app.decks.headphones, intent)

        private fun perform(action: () -> Unit) = Deck.withCause("requested by ${session.currentControllerInfo.packageName}", action)
    }

    /** Shows the player's current track and state. */
    fun update() {
        updateTrack()
        val state = playbackState()
        if (isAlreadyShown(state)) return
        shownState = state
        session.setPlaybackState(state)
    }

    private fun updateTrack() {
        val shown = shownTrack
        val id = deck.current
        when {
            shown == null || shown.id != id -> {
                show(ShownTrack(id, deck.durationMs, cover = null))
                loadingCover?.cancel()
                loadingCover = scope.launch { loadCover()?.let { show(ShownTrack(id, deck.durationMs, it)) } }
            }

            deck.durationMs > 0 && shown.durationMs != deck.durationMs -> show(shown.copy(durationMs = deck.durationMs))
        }
    }

    private suspend fun loadCover(): Bitmap? {
        val track = deck.track ?: return null
        return withContext(Dispatchers.IO) { coverBitmap(context, track, COVER_PX) }
    }

    private fun show(track: ShownTrack) {
        shownTrack = track
        val metadata = deck.metadata
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, track.id?.toString())
                .putString(MediaMetadata.METADATA_KEY_TITLE, metadata?.title?.toString())
                .putString(MediaMetadata.METADATA_KEY_ARTIST, metadata?.artist?.toString())
                .putString(MediaMetadata.METADATA_KEY_ALBUM, metadata?.albumTitle?.toString())
                .putString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST, metadata?.albumArtist?.toString())
                .putLong(MediaMetadata.METADATA_KEY_DURATION, track.durationMs.takeIf { it > 0 } ?: -1L)
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, track.cover)
                .build(),
        )
    }

    private fun playbackState(): PlaybackState {
        val state = when {
            deck.isEmpty -> PlaybackState.STATE_NONE
            deck.needsForeground -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_PAUSED
        }
        val builder = PlaybackState.Builder()
            .setActions(availableActions())
            .setState(state, deck.positionMs, if (deck.isPlaying) deck.currentSpeed else 0f)
        if (deck.isEpisode) {
            builder.addCustomAction(ACTION_BACK, context.getString(R.string.back_10), R.drawable.ic_back)
            builder.addCustomAction(ACTION_FORWARD, context.getString(R.string.forward_30), R.drawable.ic_forward)
        }
        return builder.build()
    }

    /**
     * Offers either play or pause, never both, because Android's card only updates its button when the available actions change.
     * Episodes have custom actions instead of previous and next.
     */
    private fun availableActions(): Long {
        val playOrPause = if (deck.needsForeground) PlaybackState.ACTION_PAUSE else PlaybackState.ACTION_PLAY
        val always = PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_STOP or PlaybackState.ACTION_SEEK_TO
        val previous = if (deck.isEpisode) 0 else PlaybackState.ACTION_SKIP_TO_PREVIOUS
        val next = if (deck.isEpisode || !deck.hasNext) 0 else PlaybackState.ACTION_SKIP_TO_NEXT
        return playOrPause or always or previous or next
    }

    /** Whether Android already shows [state], including the position it extrapolates by itself. */
    private fun isAlreadyShown(state: PlaybackState): Boolean {
        val shown = shownState ?: return false
        val elapsedMs = SystemClock.elapsedRealtime() - shown.lastPositionUpdateTime
        val expectedPosition = shown.position + (elapsedMs * shown.playbackSpeed).toLong()
        return shown.state == state.state &&
            shown.actions == state.actions &&
            shown.playbackSpeed == state.playbackSpeed &&
            shown.customActions.size == state.customActions.size &&
            abs(expectedPosition - state.position) < POSITION_TOLERANCE_MS
    }

    /** Makes the card name the output of the [id] routing session, or the phone's current one if null. */
    fun bindToRoute(id: String?) {
        if (id == routingId) return
        routingId = id
        if (id != null) {
            session.setPlaybackToRemote(object : VolumeProvider(VOLUME_CONTROL_FIXED, 0, 0, id) {})
        } else {
            session.setPlaybackToLocal(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(),
            )
        }
    }

    fun release() {
        loadingCover?.cancel()
        session.release()
    }

    private companion object {
        const val ACTION_BACK = "back"
        const val ACTION_FORWARD = "forward"
    }
}
