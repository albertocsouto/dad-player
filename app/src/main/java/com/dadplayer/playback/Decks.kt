package com.dadplayer.playback

import android.app.Application
import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import com.dadplayer.R
import com.dadplayer.library.Db
import com.dadplayer.library.DeckState
import com.dadplayer.library.ROWS_PER_QUERY
import com.dadplayer.library.Track
import com.dadplayer.podcasts.Podcasts
import com.dadplayer.podcasts.isEpisode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

/** The ids of the players, used to save their state. */
const val SPEAKER = "speaker"
const val HEADPHONES = "headphones"

internal const val TARGET_KEY = "target"
internal const val LAST_PLAYED_KEY = "last"

internal fun speedKey(deck: String) = "speed.$deck"

private const val SAVE_DELAY_MS = 1_000L
private const val SAVE_INTERVAL_MS = 15_000L

/**
 * The two players and what they share: the audio focus, the list of connected outputs and the saved state. It lives as long as
 * the process. At start it restores each player's queue, track, position and volume without playing.
 */
class Decks(app: Application, private val db: Db, private val scope: CoroutineScope, private val podcasts: Podcasts) {
    private val audio = app.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val prefs = app.getSharedPreferences("decks", Context.MODE_PRIVATE)

    private val focus: AudioFocus = AudioFocus(audio, { isInCall }) { all.filter(::sharesFocus) }

    /** Pauses and resumes for calls the players that don't take part in the audio focus, which would tell them otherwise. */
    private val callPolicy = FocusPolicy { all.filterNot(::sharesFocus) }
    private var isInCall = false

    val speaker: Deck = Deck(
        app,
        SPEAKER,
        app.getString(R.string.speaker),
        isOutput = ::isSpeaker,
        needsHeadphones = false,
        OutputMode.LOW_LATENCY,
        podcasts,
        ::refusalFor,
        ::onDeckChanged,
    )
    val headphones: Deck = Deck(
        app,
        HEADPHONES,
        app.getString(R.string.headphones),
        isOutput = ::isBluetooth,
        needsHeadphones = true,
        OutputMode.DEFAULT,
        podcasts,
        ::refusalFor,
        ::onDeckChanged,
    )
    val all: List<Deck> = listOf(speaker, headphones)

    fun byId(id: String) = if (id == SPEAKER) speaker else headphones

    /** Whether a player is paused by a call or similar, and will resume when it ends. */
    val isWaitingToResume get() = focus.isWaiting || callPolicy.isWaiting

    private fun sharesFocus(deck: Deck) = sharesFocus(isSpeakerPlayer = deck === speaker, headphonesConnected = headphones.device != null)

    private fun refusalFor(deck: Deck): String? = when {
        sharesFocus(deck) -> if (focus.request()) null else "Android denies the audio focus"
        isInCall -> "there is a call"
        else -> null
    }

    /** The active player: the one that plays what the user taps in the library. */
    var target by mutableStateOf(byId(prefs.getString(TARGET_KEY, SPEAKER)!!))
        private set

    /** The last player that played, which Android's media card resumes when the app isn't running. */
    var lastPlayed = byId(prefs.getString(LAST_PLAYED_KEY, HEADPHONES)!!)
        private set

    fun choose(deck: Deck) {
        target = deck
        prefs.edit { putString(TARGET_KEY, deck.id) }
    }

    fun changeSpeed(deck: Deck, speed: Float) {
        deck.changeSpeed(speed)
        prefs.edit { putFloat(speedKey(deck.id), speed) }
    }

    val volumes = Volumes(app, audio, prefs, scope, speaker, headphones)

    private val otherApps = OtherAppsRouter(audio, scope, speaker, headphones)

    var onChange: ((Deck) -> Unit)? = null
    var onOutputsChange: (() -> Unit)? = null

    private var isRestored = false
    private val changedQueues = mutableSetOf<String>()
    private var pendingSave: Job? = null

    private class SavedDeck(val deck: Deck, val state: DeckState, val tracks: List<Track>, val index: Int)

    private val savedDecks = scope.async(Dispatchers.IO) { all.mapNotNull { load(it) } }

    private suspend fun load(deck: Deck): SavedDeck? {
        val state = db.decks().state(deck.id) ?: return null
        val ids = db.decks().queue(deck.id)
        val (episodeIds, songIds) = ids.partition(::isEpisode)
        val songs = songIds.chunked(ROWS_PER_QUERY).flatMap { db.tracks().byIds(it) }
        val found = (songs + podcasts.tracks(episodeIds)).associateBy { it.id }
        val tracks = ids.mapNotNull(found::get)
        return SavedDeck(deck, state, tracks, index = tracks.indexOfFirst { it.id == ids.getOrNull(state.index) })
    }

    private fun restore(saved: List<SavedDeck>) {
        if (isRestored) return
        for (item in saved) {
            val isTrackMissing = item.index < 0
            val positionMs = if (isTrackMissing) 0 else item.state.positionMs
            if (item.deck == speaker) volumes.restoreSpeaker(item.state.volume)
            item.deck.restore(item.tracks, item.index.coerceAtLeast(0), positionMs, item.state.shuffle, item.state.repeat)
        }
        isRestored = true
    }

    /** Restores the saved queues now, blocking, because something is about to press play. */
    fun restoreNow() {
        if (!isRestored) restore(runBlocking { savedDecks.await() })
    }

    /** Saves both players. Until the previous state has been restored it does nothing, not to overwrite it. */
    fun save() {
        if (!isRestored) return
        pendingSave?.cancel()
        all.forEach(Deck::saveProgress)
        val snapshots = all.map { it.snapshot() }
        val queuesToSave = changedQueues.toSet()
        changedQueues.clear()
        scope.launch(Dispatchers.IO) {
            for ((state, queue) in snapshots) {
                db.decks().putState(state)
                if (state.deck in queuesToSave) db.decks().replaceQueue(state.deck, queue)
            }
        }
    }

    private var playing: Set<Deck> = emptySet()

    private fun onDeckChanged(deck: Deck, queueChanged: Boolean) {
        focus.abandonIfIdle()
        val nowPlaying = all.filterTo(mutableSetOf()) { it.isPlaying }
        if (nowPlaying != playing) {
            playing = nowPlaying
            if (deck.isPlaying) rememberLastPlayed(deck)
            volumes.onPlayingChanged()
        }
        onChange?.invoke(deck)
        if (isRestored) saveSoon(deck, queueChanged)
    }

    private fun rememberLastPlayed(deck: Deck) {
        if (deck == lastPlayed) return
        lastPlayed = deck
        prefs.edit { putString(LAST_PLAYED_KEY, deck.id) }
    }

    private fun saveSoon(deck: Deck, queueChanged: Boolean) {
        if (queueChanged) changedQueues += deck.id
        pendingSave?.cancel()
        pendingSave = scope.launch {
            delay(SAVE_DELAY_MS)
            save()
        }
    }

    private fun updateOutputs() {
        val outputs = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
        val sharedFocus = sharesFocus(speaker)
        all.forEach { it.updateOutputs(outputs) }
        if (sharesFocus(speaker) != sharedFocus) {
            PlaybackLog.add("${speaker.title}: " + if (sharedFocus) "plays beside other apps" else "pauses when another app plays")
            focus.update()
        }
        volumes.onOutputsChanged()
        onOutputsChange?.invoke()
    }

    private fun watchOutputs() = audio.registerAudioDeviceCallback(
        object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
                logOutputs("connected", added)
                updateOutputs()
            }

            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
                logOutputs("disconnected", removed)
                updateOutputs()
            }
        },
        main,
    )

    private fun logOutputs(what: String, devices: Array<out AudioDeviceInfo>) {
        val irrelevant = setOf(AudioDeviceInfo.TYPE_TELEPHONY, AudioDeviceInfo.TYPE_REMOTE_SUBMIX)
        val outputs = devices.filter { it.isSink && it.type !in irrelevant }
        if (outputs.isNotEmpty()) PlaybackLog.add("Outputs $what: " + outputs.joinToString(", ") { PlaybackLog.describe(it) })
    }

    private fun watchCalls(app: Application) = audio.addOnModeChangedListener(app.mainExecutor) { mode ->
        val wasInCall = isInCall
        isInCall = mode > AudioManager.MODE_NORMAL
        when {
            isInCall == wasInCall -> Unit
            isInCall -> onCallStarted()
            else -> onCallEnded()
        }
    }

    private fun onCallStarted() {
        PlaybackLog.add("Call started")
        Deck.withCause("call") { callPolicy.onLoss(transient = true) }
    }

    private fun onCallEnded() {
        PlaybackLog.add("Call ended")
        Deck.withCause("end of the call") {
            callPolicy.onGain()
            focus.onCallEnded()
        }
    }

    init {
        watchOutputs()
        updateOutputs()
        all.forEach { it.changeSpeed(prefs.getFloat(speedKey(it.id), 1f)) }
        PhoneStateLogger.start(app)
        watchCalls(app)
        scope.launch {
            restore(savedDecks.await())
            saveWhilePlaying()
        }
    }

    /** Saves the position regularly, in case the process dies. Also logs how Android ranks the app, which decides if it may play. */
    private suspend fun saveWhilePlaying() {
        var loggedImportance = ""
        while (true) {
            delay(SAVE_INTERVAL_MS)
            if (all.none { it.isPlaying }) {
                loggedImportance = ""
                continue
            }
            save()
            val importance = PlaybackLog.importanceNow()
            if (importance != loggedImportance) PlaybackLog.add("While playing, the app is $importance")
            loggedImportance = importance
        }
    }
}
