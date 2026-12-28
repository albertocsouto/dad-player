@file:OptIn(UnstableApi::class)

package com.dadplayer.playback

import android.app.Application
import android.media.AudioDeviceInfo
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import com.dadplayer.R
import com.dadplayer.library.DeckState
import com.dadplayer.library.Track
import com.dadplayer.podcasts.EpisodeSource
import com.dadplayer.podcasts.isEpisode
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlin.random.Random

/** An entry of the queue. [index] is its position in the player's playlist, which differs from the play order when shuffling. */
data class QueueItem(val index: Int, val track: Track) {
    val trackId get() = track.id
}

/** An error this soon after the last attempt means there's no connection, so it isn't worth retrying. */
private const val RETRY_MS = 30_000L

private const val RESUME_WINDOW_MS = 1_000L

const val BACK_MS = 10_000L
const val FORWARD_MS = 30_000L

/**
 * One of the two players: an ExoPlayer with its own queue, volume and output. Use it only on the main thread.
 *
 * @param isOutput whether a device is this player's output.
 * @param needsHeadphones whether it stays paused without that output, instead of playing elsewhere.
 * @param refusal why the player can't start now (no audio focus, a call), or null.
 */
class Deck(
    private val app: Application,
    val id: String,
    val title: String,
    isOutput: (AudioDeviceInfo) -> Boolean,
    val needsHeadphones: Boolean,
    mode: OutputMode,
    episodes: EpisodeSource,
    private val refusal: (Deck) -> String?,
    private val onChange: (deck: Deck, queueChanged: Boolean) -> Unit,
) : FocusPolicy.Pausable {
    private val main = Handler(Looper.getMainLooper())
    private val exo: ExoPlayer = buildDeckPlayer(app, mode, pausesWithoutHeadphones = needsHeadphones, episodes, onTrack = ::onAudioTrack)
    private val player: Player = GuardedPlayer(exo)
    private val output: DeckOutput = DeckOutput(exo, title, isOutput, isRequired = needsHeadphones)
    private val tracker = EpisodeTracker(episodes)

    var isPlaying by mutableStateOf(false)
        private set
    var current by mutableStateOf<Long?>(null)
        private set
    var currentIndex by mutableIntStateOf(C.INDEX_UNSET)
        private set

    /** The current track as it was when queued. The library may have newer tags. */
    var track by mutableStateOf<Track?>(null)
        private set

    /** Whether it wants to play but is still waiting for data. */
    var loading by mutableStateOf(false)
        private set

    val isPlayingOrLoading get() = isPlaying || loading

    /** Why an episode stopped, if it couldn't be loaded. */
    var problem by mutableStateOf<String?>(null)
        private set

    var timer by mutableStateOf<SleepTimer?>(null)
        private set

    /** Playback speed for episodes. Songs always play at normal speed. */
    var speed by mutableFloatStateOf(1f)
        private set
    var queue by mutableStateOf<List<QueueItem>>(emptyList())
        private set
    var shuffle by mutableStateOf(false)
        private set
    var repeat by mutableIntStateOf(Player.REPEAT_MODE_OFF)
        private set

    /** The volume shown to the user, from 0 to 1 on its output's scale. [Volumes] sets it, and applies it with [setGain]. */
    var volume by mutableFloatStateOf(1f)
        internal set

    val device get() = output.device
    val routed get() = output.routed

    /** Whether it can't play because its output isn't connected. */
    val blocked get() = output.isMissing

    override val wantsToPlay get() = exo.playWhenReady
    override val resumesByItself get() = needsHeadphones

    /** Playing or buffering, so its service must stay in the foreground. */
    val needsForeground get() = exo.playWhenReady && exo.playbackState.let { it == Player.STATE_READY || it == Player.STATE_BUFFERING }

    val positionMs get() = exo.currentPosition

    /** Increases when the position jumps, so the UI can refresh it immediately. */
    var seekCount by mutableIntStateOf(0)
        private set
    val durationMs get() = exo.duration.takeIf { it != C.TIME_UNSET } ?: 0L
    val isEmpty get() = exo.mediaItemCount == 0
    val isIdle get() = exo.playbackState == Player.STATE_IDLE
    val hasNext get() = exo.hasNextMediaItem()
    val metadata get() = exo.currentMediaItem?.mediaMetadata
    val isEpisode get() = track?.id?.let(::isEpisode) == true

    /** The last known duration of the current track, which ExoPlayer has already forgotten when it reports a transition. */
    private var lastDurationMs = 0L
    private var lastLoadAt = 0L

    init {
        exo.addListener(ExoListener())
    }

    private inner class ExoListener : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            updateState(queueChanged = events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED))
            onChange(this@Deck, events.contains(Player.EVENT_TIMELINE_CHANGED))
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) output.checkRouteSoon()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (playWhenReady) lastLoadAt = SystemClock.elapsedRealtime()
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) main.post { cancelTimer() }
            PlaybackLog.add("$title: ${if (playWhenReady) "▶ play" else "⏸ pause"} (${causeOf(reason, playWhenReady)})")
        }

        /** ExoPlayer still wants to play after the end, so a call would pause it and then play the queue again. */
        override fun onPlaybackStateChanged(state: Int) {
            if (state == Player.STATE_READY) problem = null
            if (state == Player.STATE_ENDED) exo.pause()
            if (state == Player.STATE_ENDED && !isEmpty) {
                tracker.reportFinished(track?.id, positionMs = 0, durationMs)
                main.post { cancelTimer() }
            }
        }

        /** Saves the progress of the episode it leaves, and resumes the one it enters. */
        override fun onPositionDiscontinuity(old: Player.PositionInfo, new: Player.PositionInfo, reason: Int) {
            seekCount++
            val from = old.mediaItem?.trackId
            val to = new.mediaItem?.trackId
            if (from == to) return
            when (reason) {
                Player.DISCONTINUITY_REASON_AUTO_TRANSITION -> tracker.reportFinished(from, old.positionMs, lastDurationMs)
                else -> tracker.report(from, old.positionMs, lastDurationMs)
            }
            if (to != null && new.positionMs < RESUME_WINDOW_MS) tracker.startPosition(to).takeIf { it > 0 }?.let(exo::seekTo)
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (mediaItem != null) PlaybackLog.add("$title: track \"${mediaItem.mediaMetadata.title}\"")
            problem = null
            applySpeed()
        }

        override fun onPlayerError(error: PlaybackException) {
            PlaybackLog.add("$title: ERROR ${error.errorCodeName}: ${error.message} ${error.cause?.message.orEmpty()}")
            val isLocalFile = track?.uri?.startsWith("content:") == true
            when {
                isEpisode && !isLocalFile -> retryOrGiveUp(error)
                isEpisode && !exo.hasNextMediaItem() -> giveUp(R.string.problem_file)
                else -> skipBroken()
            }
        }
    }

    private fun causeOf(reason: Int, playWhenReady: Boolean) = when (reason) {
        Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY -> "headphones disconnected"
        Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM -> "sleep timer: end of the track"
        else -> cause ?: ownCause(playWhenReady)
    }

    private fun ownCause(playWhenReady: Boolean) = when {
        !playWhenReady && problem != null -> "the episode can't be loaded"
        !playWhenReady && exo.playbackState == Player.STATE_ENDED -> "end of the queue"
        else -> "the app"
    }

    private fun updateState(queueChanged: Boolean) {
        isPlaying = exo.isPlaying
        loading = exo.playWhenReady && exo.playbackState == Player.STATE_BUFFERING
        current = exo.currentMediaItem?.trackId
        track = exo.currentMediaItem?.track
        lastDurationMs = durationMs.takeIf { it > 0 } ?: track?.durationMs ?: 0
        currentIndex = exo.currentMediaItemIndex
        shuffle = exo.shuffleModeEnabled
        repeat = exo.repeatMode
        if (queueChanged) queue = playOrder()
    }

    /** The connection may be back since the buffer ran out, so it tries once more before showing the problem. */
    private fun retryOrGiveUp(error: PlaybackException) {
        val now = SystemClock.elapsedRealtime()
        if (exo.playWhenReady && now - lastLoadAt > RETRY_MS) {
            lastLoadAt = now
            exo.prepare()
            return
        }
        val serverFails = error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        giveUp(if (serverFails) R.string.problem_server else R.string.problem_loading)
    }

    /** The episode stays in the queue, so pressing play tries again. */
    private fun giveUp(@StringRes why: Int) {
        problem = app.getString(why)
        exo.pause()
    }

    private fun skipBroken() {
        val wasPlaying = exo.playWhenReady
        if (exo.mediaItemCount > 0) exo.removeMediaItem(exo.currentMediaItemIndex)
        if (exo.mediaItemCount == 0) return
        exo.prepare()
        if (wasPlaying) resume()
    }

    /**
     * Replaces the queue with [tracks] and plays from [start], which also goes first when shuffling. An episode resumes where it
     * was left, and turns off the shuffle and repeat modes chosen for music.
     */
    fun play(tracks: List<Track>, start: Int = 0, shuffle: Boolean = this.shuffle && !isEpisode(tracks.getOrNull(start)?.id ?: 0)) {
        if (tracks.isEmpty()) return
        val first = start.coerceIn(tracks.indices)
        val firstId = tracks[first].id
        exo.setMediaItems(tracks.map(::mediaItem), first, tracker.startPosition(firstId))
        if (isEpisode(firstId)) exo.repeatMode = Player.REPEAT_MODE_OFF
        if (shuffle) exo.setShuffleOrder(shuffled(tracks.size, first))
        exo.shuffleModeEnabled = shuffle
        resume()
    }

    /** Plays an episode and keeps the ones that were waiting after it, unlike with music, where the queue is replaced. */
    fun playEpisode(episode: Track) {
        if (current == episode.id) return resume()
        val waiting = (exo.currentMediaItemIndex + 1 until exo.mediaItemCount).mapNotNull { exo.getMediaItemAt(it).track }
        play(listOf(episode) + waiting.filter { isEpisode(it.id) && it.id != episode.id })
    }

    fun shuffleAll(tracks: List<Track>) = play(tracks, start = Random.nextInt(tracks.size.coerceAtLeast(1)), shuffle = true)

    /** Inserts [tracks] after the current one, also in the shuffled order. */
    fun playNext(tracks: List<Track>) {
        if (isEmpty) return play(tracks)
        val at = exo.currentMediaItemIndex + 1
        exo.addMediaItems(at, tracks.map(::mediaItem))
        moveInShuffleOrder(at until at + tracks.size) { order -> order.indexOf(exo.currentMediaItemIndex) + 1 }
    }

    /** Adds [tracks] to the end, and plays them if the queue was empty. */
    fun enqueue(tracks: List<Track>) = if (isEmpty) play(tracks) else append(tracks)

    /** Adds [tracks] to the end without playing. */
    fun append(tracks: List<Track>) {
        val at = exo.mediaItemCount
        exo.addMediaItems(tracks.map(::mediaItem))
        if (at > 0) moveInShuffleOrder(at until at + tracks.size) { order -> order.size }
    }

    fun jumpTo(index: Int) {
        exo.seekToDefaultPosition(index)
        resume()
    }

    fun remove(index: Int) = exo.removeMediaItem(index)

    /** Removes from the queue every track whose id doesn't match [predicate]. */
    fun retain(predicate: (Long) -> Boolean) {
        for (index in exo.mediaItemCount - 1 downTo 0) {
            val id = exo.getMediaItemAt(index).trackId
            if (id == null || !predicate(id)) exo.removeMediaItem(index)
        }
    }

    /** Restores a saved queue without preparing it, so it doesn't play or show a notification until the user asks. */
    fun restore(tracks: List<Track>, index: Int, positionMs: Long, shuffle: Boolean, repeat: Int) {
        val isAlreadyInUse = !isEmpty
        if (isAlreadyInUse || tracks.isEmpty()) return
        val start = index.coerceIn(tracks.indices)
        exo.setMediaItems(tracks.map(::mediaItem), start, positionMs)
        tracker.restoredAt(tracks[start].id, positionMs)
        if (shuffle) exo.setShuffleOrder(shuffled(tracks.size, first = start))
        exo.shuffleModeEnabled = shuffle
        exo.repeatMode = repeat
    }

    /** What [restore] needs: the state, and the ids of the queue. */
    fun snapshot(): Pair<DeckState, List<Long>> {
        val state =
            DeckState(id, exo.currentMediaItemIndex.coerceAtLeast(0), exo.currentPosition, volume, exo.shuffleModeEnabled, exo.repeatMode)
        return state to (0 until exo.mediaItemCount).mapNotNull { exo.getMediaItemAt(it).trackId }
    }

    /** ExoPlayer inserts new items at random positions of the shuffled order. This moves them together to [position]. */
    private fun moveInShuffleOrder(added: IntRange, position: (List<Int>) -> Int) {
        if (!exo.shuffleModeEnabled) return
        val order = playOrder().map { it.index }.toMutableList()
        order.removeAll(added.toSet())
        order.addAll(position(order).coerceIn(0, order.size), added.toList())
        exo.setShuffleOrder(DefaultShuffleOrder(order.toIntArray(), Random.nextLong()))
    }

    private fun shuffled(size: Int, first: Int): DefaultShuffleOrder {
        val rest = (0 until size).filter { it != first }.shuffled()
        return DefaultShuffleOrder((listOf(first) + rest).toIntArray(), Random.nextLong())
    }

    private fun playOrder(): List<QueueItem> {
        val timeline = exo.currentTimeline
        val order = ArrayList<QueueItem>(timeline.windowCount)
        var index = timeline.getFirstWindowIndex(exo.shuffleModeEnabled)
        while (index != C.INDEX_UNSET && order.size < timeline.windowCount) {
            exo.getMediaItemAt(index).track?.let { order += QueueItem(index, it) }
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, exo.shuffleModeEnabled)
        }
        return order
    }

    private fun mediaItem(track: Track) =
        track.toMediaItem(artistLabel = "$title · ${track.artist.ifBlank { app.getString(R.string.unknown_artist) }}")

    fun toggle() = if (exo.playWhenReady) pause() else resume()

    /** Plays, preparing the player first if needed. Does nothing if [GuardedPlayer] refuses. */
    override fun resume() {
        Util.handlePlayButtonAction(player)
    }

    override fun pause() = player.pause()

    fun next() = exo.seekToNext()

    fun previous() = exo.seekToPrevious()

    /** Uses ExoPlayer directly because the wrapper ignores seeks until the queue is prepared, as after [restore]. */
    fun seekTo(ms: Long) = exo.seekTo(ms)

    fun back() = seekTo((exo.currentPosition - BACK_MS).coerceAtLeast(0))

    fun forward() {
        val to = exo.currentPosition + FORWARD_MS
        if (durationMs in 1..to) next() else seekTo(to)
    }

    /** The "next" button of the headphones, which skips forward in an episode. */
    fun onNextButton() = if (isEpisode) forward() else next()

    /** The "previous" button of the headphones, which skips back in an episode. */
    fun onPreviousButton() = if (isEpisode) back() else previous()

    fun saveProgress() = tracker.report(track?.id, positionMs, durationMs)

    fun changeSpeed(to: Float) {
        speed = to
        applySpeed()
    }

    /** The speed in use now, which is always 1 for songs. */
    val currentSpeed get() = exo.playbackParameters.speed

    private fun applySpeed() {
        val wanted = if (exo.currentMediaItem?.trackId?.let(::isEpisode) == true) speed else 1f
        if (currentSpeed != wanted) exo.setPlaybackSpeed(wanted)
    }

    private val countdown = SleepCountdown(
        onFade = { output.fade = it },
        onEnd = {
            withCause("sleep timer") { pause() }
            cancelTimer()
        },
    )

    /** Pauses in [minutes], or at the end of the current track if null. */
    fun startTimer(minutes: Int?) {
        cancelTimer()
        val end = minutes?.let { SystemClock.elapsedRealtime() + it * 60_000L }
        timer = SleepTimer(end)
        if (end == null) exo.pauseAtEndOfMediaItems = true else countdown.start(end)
        PlaybackLog.add("$title: sleep timer, " + if (minutes == null) "at the end of the track" else "$minutes min")
    }

    fun cancelTimer() {
        countdown.cancel()
        timer = null
        exo.pauseAtEndOfMediaItems = false
        output.fade = 1f
    }

    fun toggleShuffle() {
        if (!exo.shuffleModeEnabled && !isEmpty) exo.setShuffleOrder(shuffled(exo.mediaItemCount, first = exo.currentMediaItemIndex))
        exo.shuffleModeEnabled = !exo.shuffleModeEnabled
    }

    fun cycleRepeat() {
        exo.repeatMode = when (exo.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    /** Multiplies the sound by [gain], from 0 to 1. */
    fun setGain(gain: Float) {
        output.gain = gain
    }

    /** See [DeckOutput.setSilenced]. */
    fun setSilenced(silenced: Boolean) = output.setSilenced(silenced)

    fun updateOutputs(connected: List<AudioDeviceInfo>) = output.update(connected) {
        if (exo.playWhenReady) withCause("its output is missing") { exo.pause() }
    }

    private fun onAudioTrack(track: AudioTrack) = output.onAudioTrack(track)

    fun release() = exo.release()

    companion object {
        /** Why the current play or pause was requested, for the log. */
        private var cause: String? = null

        /** Runs [block] recording [why] as the cause of any play or pause in it. */
        fun <T> withCause(why: String, block: () -> T): T {
            val outerCause = cause
            cause = why
            try {
                return block()
            } finally {
                cause = outerCause
            }
        }
    }

    /** Refuses to play without the player's output or the audio focus, whoever asks: the UI, a notification or the headphones. */
    private inner class GuardedPlayer(player: ExoPlayer) : ForwardingSimpleBasePlayer(player) {
        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> {
            val refusal = if (playWhenReady) reasonNotToPlay() else null
            if (refusal == null) return super.handleSetPlayWhenReady(playWhenReady)
            PlaybackLog.add("$title: can't play: $refusal (${cause ?: "the app"}, ${PlaybackLog.importanceNow()})")
            return Futures.immediateVoidFuture()
        }

        private fun reasonNotToPlay() = if (blocked) "its output isn't connected" else refusal(this@Deck)
    }
}
