package com.dadplayer.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.database.ContentObserver
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val MUSIC = AudioManager.STREAM_MUSIC

private const val LIMIT_KEY = "speakerLimit"
private const val MIN_LIMIT = 0.05f

/** Where Android stores the media volume of the speaker. No public API returns it while headphones are connected. */
private const val SPEAKER_SETTING = "volume_music_speaker"

/** Android's internal bit for the speaker in the broadcasts about the volume. */
private const val SPEAKER_DEVICE = 2

/** What Android needs to switch the media volume to another output. */
private const val SWITCH_MS = 700L

/** Android stores a new volume about half a second after it changes. */
private const val STORE_MS = 1_500L

/** The longest the headphones may be silent while raising the speaker's volume. It usually takes half a second. */
private const val MAX_SILENCE_MS = 1_200L

/** Raising the speaker's volume silences the headphones, so it waits until the slider stops moving. */
private const val RAISE_DELAY_MS = 400L

private const val POLL_MS = 20L

/**
 * The volume of both players, each on its own output's scale. The headphones' player uses the phone's volume, and the speaker's
 * uses [SpeakerLevel].
 *
 * Android only lets apps read and change one media volume: that of the output in use, which is the headphones unless only the
 * speaker's player is playing. That's why raising the speaker's volume while both play silences the headphones for half a second.
 */
class Volumes(
    context: Context,
    private val audio: AudioManager,
    private val prefs: SharedPreferences,
    private val scope: CoroutineScope,
    private val speaker: Deck,
    private val headphones: Deck,
) {
    private val resolver = context.contentResolver
    private val scale = Scale(audio.getStreamMaxVolume(MUSIC)) { step ->
        audio.getStreamVolumeDb(MUSIC, step, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER).takeIf { audio.mode == AudioManager.MODE_NORMAL }
    }

    var limit by mutableFloatStateOf(prefs.getFloat(LIMIT_KEY, 1f))
        private set

    /** Whether each player has its own volume. Without headphones, both use the phone's. */
    var areSeparate by mutableStateOf(false)
        private set

    private val speakerLevel = isSpeakerOnlyOutput().let { isOnlyOutput ->
        val phoneStep = if (isOnlyOutput) currentStep() else storedSpeakerStep()
        SpeakerLevel(scale, scale.level(phoneStep ?: scale.steps), phoneStep, limit, isOnlyOutput)
    }

    private var headphonesStep = 0

    /** The step chosen for the headphones while Android's volume was the speaker's, to apply it later. */
    private var pendingHeadphonesStep: Int? = null

    /** Whether Android's media volume is now the speaker's. Null until Android says it. */
    private var isSpeakerVolumeActive: Boolean? = null

    private var switching: Job? = null
    private var raising: Job? = null
    private var ignoreStoredUntil = 0L

    var onSpeakerChange: (() -> Unit)? = null

    init {
        watchVolumeChanges(context)
        refresh()
    }

    private fun watchVolumeChanges(context: Context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", MUSIC) != MUSIC) return
                val devices = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_DEVICES", 0)
                if (devices != 0) isSpeakerVolumeActive = devices == SPEAKER_DEVICE
                refresh()
            }
        }
        val filter = IntentFilter().apply {
            addAction("android.media.VOLUME_CHANGED_ACTION")
            addAction("android.media.STREAM_DEVICES_CHANGED_ACTION")
            addAction("android.media.STREAM_MUTE_CHANGED_ACTION")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = refresh()
        }
        resolver.registerContentObserver(Settings.System.getUriFor(SPEAKER_SETTING), false, observer)
    }

    /** The media volume of the output in use. */
    private fun currentStep() = if (audio.isStreamMute(MUSIC)) 0 else audio.getStreamVolume(MUSIC)

    private fun storedSpeakerStep(): Int? =
        runCatching { Settings.System.getInt(resolver, SPEAKER_SETTING) }.getOrNull()?.coerceIn(0, scale.steps)

    private fun isSpeakerOnlyOutput() = audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).all { it.type in PHONE_OUTPUTS }

    private val isHeadphonesVolumeActive
        get() = headphones.device != null && !(isSpeakerVolumeActive ?: (speaker.isPlaying && !headphones.isPlaying))

    fun refresh() {
        if (switching?.isActive == true || raising?.isActive == true) return
        if (speakerLevel.isOnlyOutput) {
            val headphonesJustConnected = !isSpeakerOnlyOutput()
            if (headphonesJustConnected) return
            speakerLevel.onPhoneStep(currentStep())
        } else {
            if (SystemClock.uptimeMillis() > ignoreStoredUntil) storedSpeakerStep()?.let(speakerLevel::onPhoneStep)
            if (isHeadphonesVolumeActive && pendingHeadphonesStep == null) {
                headphonesStep = currentStep()
                headphones.volume = scale.level(headphonesStep)
            }
        }
        applySpeakerLevel()
    }

    private fun applySpeakerLevel() {
        areSeparate = !speakerLevel.isOnlyOutput
        speaker.volume = speakerLevel.level
        speaker.setGain(speakerLevel.gain)
        onSpeakerChange?.invoke()
    }

    fun change(deck: Deck, level: Float) {
        if (deck == speaker) changeSpeaker(level) else changeHeadphones(level)
    }

    private fun changeSpeaker(level: Float) {
        if (speakerLevel.isOnlyOutput) return setPhoneStep(scale.step(level.coerceAtMost(limit)))
        speakerLevel.choose(level)
        applySpeakerLevel()
        raiseSpeakerIfNeeded(delayMs = RAISE_DELAY_MS)
    }

    private fun changeHeadphones(level: Float) {
        if (headphones.device == null) return
        val step = scale.step(level)
        headphones.volume = scale.level(step)
        if (isHeadphonesVolumeActive) return setPhoneStep(step)
        pendingHeadphonesStep = step
        headphones.setGain(scale.gain(scale.level(step), headphonesStep))
    }

    /** Moves a player's volume one step, as the volume keys do. */
    fun step(deck: Deck, up: Boolean) = change(deck, scale.level((scale.step(deck.volume) + if (up) 1 else -1).coerceIn(0, scale.steps)))

    /**
     * With headphones connected, raises the phone's speaker if the player's level needs it. It must wait until Android confirms
     * that its media volume is the speaker's, which requires that only that player sounds. Otherwise the headphones would get
     * louder.
     */
    private fun raiseSpeakerIfNeeded(delayMs: Long) {
        raising?.cancel()
        raising = null
        if (speakerLevel.isOnlyOutput || speakerLevel.requiredStep == null || !speaker.isPlaying) return
        raising = scope.launch {
            delay(delayMs)
            val mustSilence = headphones.isPlaying
            try {
                if (mustSilence) {
                    isSpeakerVolumeActive = null
                    headphones.setSilenced(true)
                }
                waitForSpeakerVolume()
                raiseSpeaker()
            } finally {
                if (mustSilence) headphones.setSilenced(false)
            }
            applySpeakerLevel()
            delay(STORE_MS)
            raising = null
            refresh()
        }
    }

    private suspend fun waitForSpeakerVolume() {
        val deadline = SystemClock.uptimeMillis() + MAX_SILENCE_MS
        while (isSpeakerVolumeActive != true && SystemClock.uptimeMillis() < deadline) delay(POLL_MS)
    }

    private fun raiseSpeaker() {
        val step = speakerLevel.requiredStep ?: return
        if (isSpeakerVolumeActive == true && speaker.isPlaying) {
            setPhoneStep(step)
            speakerLevel.onRaised(step)
            ignoreStoredUntil = SystemClock.uptimeMillis() + STORE_MS
            PlaybackLog.add("${speaker.title}: raised to step $step of ${scale.steps}")
        } else {
            val audibleLevel = scale.level(speakerLevel.phoneStep)
            speakerLevel.choose(audibleLevel)
            PlaybackLog.add("${speaker.title}: its volume can't be raised now")
        }
    }

    fun changeLimit(to: Float) {
        limit = to.coerceIn(MIN_LIMIT, 1f)
        prefs.edit { putFloat(LIMIT_KEY, limit) }
        speakerLevel.limit = limit
        applySpeakerLevel()
    }

    /** Restores the level saved with headphones connected. Without them, the phone's volume wins. */
    fun restoreSpeaker(level: Float) {
        if (!speakerLevel.isOnlyOutput) speakerLevel.choose(level)
        applySpeakerLevel()
    }

    fun onOutputsChanged() {
        val isOnlyOutput = isSpeakerOnlyOutput()
        if (isOnlyOutput == speakerLevel.isOnlyOutput && switching?.isActive != true) return refresh()
        switching?.cancel()
        raising?.cancel()
        raising = null
        isSpeakerVolumeActive = null
        if (isOnlyOutput) {
            pendingHeadphonesStep = null
            headphones.setGain(1f)
        } else {
            speakerLevel.onHeadphonesConnected()
        }
        switching = scope.launch {
            delay(SWITCH_MS)
            switching = null
            if (isOnlyOutput) speakerLevel.onHeadphonesDisconnected(currentStep(), speaker.isPlaying)?.let(::setPhoneStep)
            refresh()
        }
    }

    /** When a player starts or stops, Android may switch its media volume to another output. */
    fun onPlayingChanged() {
        scope.launch {
            delay(SWITCH_MS)
            applyPendingHeadphonesStep()
            refresh()
            if (raising?.isActive != true) raiseSpeakerIfNeeded(delayMs = 0)
        }
    }

    private fun applyPendingHeadphonesStep() {
        val step = pendingHeadphonesStep ?: return
        if (!headphones.isPlaying || !isHeadphonesVolumeActive) return
        setPhoneStep(step)
        headphones.setGain(1f)
        pendingHeadphonesStep = null
    }

    private fun setPhoneStep(step: Int) {
        runCatching { audio.setStreamVolume(MUSIC, step, 0) }.onFailure { PlaybackLog.add("Can't change the volume: ${it.message}") }
        if (speakerLevel.isOnlyOutput) refresh()
    }

    private companion object {
        /** Outputs that don't count as headphones or similar. */
        val PHONE_OUTPUTS = setOf(
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER,
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE,
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE,
            AudioDeviceInfo.TYPE_TELEPHONY,
            AudioDeviceInfo.TYPE_REMOTE_SUBMIX,
        )
    }
}
