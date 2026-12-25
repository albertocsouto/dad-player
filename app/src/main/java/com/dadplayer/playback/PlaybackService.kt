package com.dadplayer.playback

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaDescription
import android.media.browse.MediaBrowser.MediaItem
import android.os.Binder
import android.os.Bundle
import android.os.IBinder
import android.service.media.MediaBrowserService
import androidx.core.os.bundleOf
import com.dadplayer.MainActivity
import com.dadplayer.R
import com.dadplayer.app
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

private const val HEADPHONES_NOTIFICATION = 2
private const val LEAVE_FOREGROUND_AFTER_MS = 10 * 60_000L
private const val RESUME_CHECK_MS = 5_000L
private const val REPEAT_NOTIFICATION_MS = 500L
private const val WAIT_FOR_HEADPHONES_MS = 5_000L
private const val WAIT_FOR_PLAYBACK_MS = 1_000L
private const val POLL_MS = 100L

/**
 * Keeps both players going in the background, with a media session ([DeckSession]) and a notification each. The players live in
 * [Decks], so they outlive this service.
 *
 * Android silences background audio unless a foreground service is running. Each player has its own, tied to its own
 * notification: this one for the headphones, and [SpeakerForegroundService] for the speaker. A single service would have to
 * change its notification whenever only the other player goes on. That leaves dead media cards behind, and if it doesn't change
 * it, Android removes the service from the foreground when the player it's tied to has been paused for a while.
 *
 * Some minutes after a pause Android closes this service. A headphone button starts it again through [MediaButtonReceiver] and
 * [onStartCommand]. Android's media card also does, by connecting to it as a media browser and pressing play on its
 * [getSessionToken].
 */
class PlaybackService : MediaBrowserService() {
    private val scope = MainScope()
    private val decks get() = app.decks
    private val notifications get() = getSystemService(NotificationManager::class.java)
    private lateinit var sessions: Map<Deck, DeckSession>
    private lateinit var speakerRoute: SpeakerRoute
    private var isClosing = false

    override fun onCreate() {
        super.onCreate()
        running = this
        PlaybackLog.add("Playback service created")
        val channel = NotificationChannel(CHANNEL, getString(R.string.playback_channel), NotificationManager.IMPORTANCE_LOW)
        notifications.createNotificationChannel(channel)
        decks.restoreNow()
        sessions = decks.all.associateWith { DeckSession(this, it, scope, isActive = it == decks.headphones, openApp()) }
        sessionToken = sessions.getValue(decks.lastPlayed).token
        speakerRoute = SpeakerRoute(this, onChange = ::updateSpeakerRoute)
        decks.onOutputsChange = ::updateSpeakerRoute
        decks.onChange = ::onDeckChanged
        decks.all.forEach(::onDeckChanged)
    }

    /** [MainActivity] binds only to keep the service alive. Any other client is Android's media card. */
    override fun onBind(intent: Intent): IBinder? = if (intent.action == ACTION_KEEP_ALIVE) Binder() else super.onBind(intent)

    /** Only serves the media card, which asks for the last thing played. There is no library to browse. */
    override fun onGetRoot(client: String, uid: Int, hints: Bundle?): BrowserRoot? {
        val asksForRecent = hints?.getBoolean(BrowserRoot.EXTRA_RECENT) == true
        return if (asksForRecent) BrowserRoot("last", bundleOf(BrowserRoot.EXTRA_RECENT to true)) else null
    }

    override fun onLoadChildren(parentId: String, result: Result<List<MediaItem>>) = result.sendResult(recentItems())

    internal fun recentItems(): List<MediaItem> {
        val deck = decks.lastPlayed
        val metadata = deck.metadata ?: return emptyList()
        val description = MediaDescription.Builder()
            .setMediaId(deck.current?.toString().orEmpty())
            .setTitle(metadata.title)
            .setSubtitle(metadata.artist)
            .build()
        return listOf(MediaItem(description, MediaItem.FLAG_PLAYABLE))
    }

    /** With headphones connected, Android would name them in the speaker's card too, so it's bound to the speaker's route. */
    private fun updateSpeakerRoute() {
        if (isClosing) return
        if (hasCard(decks.speaker)) speakerRoute.start()
        sessions.getValue(decks.speaker).bindToRoute(speakerRoute.routingId.takeIf { decks.headphones.device != null })
    }

    /** A queue restored at start gets no card until it's played. An episode that failed to load keeps it, to try again. */
    private fun hasCard(deck: Deck) = !deck.isEmpty && (!deck.isIdle || deck.problem != null)

    private data class CardState(val isShown: Boolean, val track: Long?, val needsForeground: Boolean, val isWaitingToResume: Boolean)

    private val cards = mutableMapOf<Deck, CardState>()
    private val repeatedNotifications = mutableMapOf<Deck, Job>()

    /**
     * Updates the session before the notification, because Android draws the card from the session when the notification arrives.
     * The notification is sent twice because Android loads the card in the background, and when two changes come close together
     * the older one may win.
     */
    private fun onDeckChanged(deck: Deck) {
        if (isClosing) return
        sessions.getValue(deck).update()
        val card = CardState(hasCard(deck), deck.current, deck.needsForeground, decks.isWaitingToResume)
        if (cards.put(deck, card) == card) return
        updateNotification(deck)
        repeatedNotifications.remove(deck)?.cancel()
        repeatedNotifications[deck] = scope.launch {
            delay(REPEAT_NOTIFICATION_MS)
            updateNotification(deck)
        }
    }

    private val inForeground = mutableSetOf<Deck>()
    private val leavingForeground = mutableMapOf<Deck, Job>()

    @SuppressLint("NotificationPermission")
    private fun updateNotification(deck: Deck) {
        updateSpeakerRoute()
        val hasCard = hasCard(deck)
        if (hasCard) notifications.notify(notificationId(deck), notification(deck)) else notifications.cancel(notificationId(deck))
        when {
            deck.needsForeground -> {
                leavingForeground.remove(deck)?.cancel()
                enterForeground(deck)
            }

            deck !in inForeground -> Unit

            !hasCard -> leaveForeground(deck)

            deck !in leavingForeground -> leavingForeground[deck] = scope.launch { leaveForegroundLater(deck) }
        }
    }

    /** During a call it stays, because Android doesn't let a service return to the foreground from the background. */
    private suspend fun leaveForegroundLater(deck: Deck) {
        delay(LEAVE_FOREGROUND_AFTER_MS)
        while (decks.isWaitingToResume) delay(RESUME_CHECK_MS)
        leaveForeground(deck)
    }

    private fun enterForeground(deck: Deck) {
        if (deck in inForeground) return
        try {
            if (deck == decks.headphones) {
                startForegroundService(Intent(this, PlaybackService::class.java))
                startForeground(notificationId(deck), notification(deck), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForegroundService(Intent(this, SpeakerForegroundService::class.java))
            }
            inForeground += deck
            PlaybackLog.add("${deck.title}: service in the foreground (${PlaybackLog.importanceNow()})")
        } catch (e: IllegalStateException) {
            PlaybackLog.add("${deck.title}: Android does NOT allow the foreground service: ${e.javaClass.simpleName} ${e.message}")
        }
    }

    private fun leaveForeground(deck: Deck) {
        leavingForeground.remove(deck)?.cancel()
        if (!inForeground.remove(deck)) return
        if (deck == decks.headphones) stopForeground(STOP_FOREGROUND_DETACH) else SpeakerForegroundService.stop()
        PlaybackLog.add("${deck.title}: service out of the foreground after a long pause")
    }

    /** The user swiped the app away from the recents. What is playing goes on. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        PlaybackLog.add("App removed from the recents")
        decks.save()
        if (decks.all.none { it.wantsToPlay }) stopSelf()
    }

    private fun notificationId(deck: Deck) = if (deck == decks.speaker) SPEAKER_NOTIFICATION else HEADPHONES_NOTIFICATION

    fun notification(deck: Deck): Notification {
        val metadata = deck.metadata
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(if (deck == decks.speaker) R.drawable.ic_speaker else R.drawable.ic_headphones)
            .setContentTitle(metadata?.title)
            .setContentText(metadata?.artist)
            .setSubText(deck.title)
            .setContentIntent(openApp())
            .setStyle(Notification.MediaStyle().setMediaSession(sessions.getValue(deck).token))
            .setCategory(Notification.CATEGORY_TRANSPORT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun openApp() = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * Handles a headphone button pressed while the service wasn't running. It enters the foreground first, because Android closes
     * the app if a service started this way doesn't do it immediately.
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action != Intent.ACTION_MEDIA_BUTTON) return START_NOT_STICKY
        PlaybackLog.add("Started by a headphone button")
        enterForeground(decks.headphones)
        scope.launch { playFromHeadphoneButton(intent) }
        return START_NOT_STICKY
    }

    private suspend fun playFromHeadphoneButton(button: Intent) {
        val deck = decks.headphones
        withTimeoutOrNull(WAIT_FOR_HEADPHONES_MS) { while (deck.blocked) delay(POLL_MS) }
        handleMediaButton(deck, button)
        delay(WAIT_FOR_PLAYBACK_MS)
        if (deck.wantsToPlay) return
        leaveForeground(deck)
        if (decks.all.none { it.wantsToPlay }) stopSelf()
    }

    override fun onDestroy() {
        PlaybackLog.add("Playback service destroyed")
        isClosing = true
        running = null
        SpeakerForegroundService.stop()
        decks.onOutputsChange = null
        decks.onChange = null
        speakerRoute.stop()
        sessions.values.forEach { it.release() }
        scope.cancel()
        cancelNotifications()
        super.onDestroy()
    }

    /** Android keeps the last card removed as the one that resumes the app, so the last player used goes last. */
    private fun cancelNotifications() = decks.all.sortedBy { it == decks.lastPlayed }.forEach { notifications.cancel(notificationId(it)) }

    companion object {
        const val ACTION_KEEP_ALIVE = "com.dadplayer.KEEP_ALIVE"
        const val CHANNEL = "playback"
        const val SPEAKER_NOTIFICATION = 1

        var running: PlaybackService? = null
            private set
    }
}
