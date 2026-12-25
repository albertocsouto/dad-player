package com.dadplayer.playback

import android.content.Context
import android.media.MediaRoute2Info
import android.media.MediaRoute2ProviderService
import android.media.MediaRouter2
import android.media.RouteDiscoveryPreference
import android.media.RoutingSessionInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.dadplayer.R
import com.dadplayer.app
import kotlin.math.roundToInt

private const val ROUTE = "speaker"
private const val FEATURE = "com.dadplayer.SPEAKER"
private const val SESSION = "speaker"
private const val MAX_TRIES = 10
private const val FIRST_TRY_MS = 100L
private const val RETRY_MS = 2_000L

/**
 * Makes Android's media card for the speaker's player name the speaker while headphones are connected.
 *
 * Android names the phone's current output in the card of every local session, so the speaker's card would name the headphones,
 * and its volume bar would move theirs. Apps that play elsewhere, such as those that cast, publish their own route and bind
 * their session to it. This does the same with the speaker, through [SpeakerRouteService]. It doesn't move any audio.
 *
 * Android only discovers routes while the app is on screen. That's why the route is requested when the player first plays and
 * kept from then on, instead of when headphones connect.
 */
class SpeakerRoute(context: Context, private val onChange: () -> Unit) {
    private val router = MediaRouter2.getInstance(context)
    private val executor = context.mainExecutor
    private val handler = Handler(Looper.getMainLooper())
    private var isWanted = false
    private var isSearching = false
    private var triesLeft = 0
    private var current: MediaRouter2.RoutingController? = null

    /** The id to bind a session to, once Android has granted the route. */
    val routingId get() = current?.id

    private val routeCallback = object : MediaRouter2.RouteCallback() {
        @Deprecated("The replacement needs Android 14")
        override fun onRoutesAdded(routes: List<MediaRoute2Info>) = requestRoute()
    }
    private val transferCallback = object : MediaRouter2.TransferCallback() {
        override fun onTransfer(old: MediaRouter2.RoutingController, new: MediaRouter2.RoutingController) {
            if (new.selectedRoutes.none(::isSpeakerRoute)) return
            if (!isWanted) return new.release()
            stopSearching()
            current = new
            onChange()
        }

        override fun onStop(controller: MediaRouter2.RoutingController) {
            if (controller.id != current?.id) return
            current = null
            onChange()
            if (isWanted) search()
        }
    }

    fun start() {
        if (isWanted) return
        isWanted = true
        router.registerTransferCallback(executor, transferCallback)
        search()
    }

    fun stop() {
        if (!isWanted) return
        isWanted = false
        stopSearching()
        router.unregisterTransferCallback(transferCallback)
        current?.release()
        current = null
    }

    private fun search() {
        isSearching = true
        val activeScan = true
        router.registerRouteCallback(executor, routeCallback, RouteDiscoveryPreference.Builder(listOf(FEATURE), activeScan).build())
        requestRoute()
    }

    private fun stopSearching() {
        handler.removeCallbacks(transfer)
        if (isSearching) router.unregisterRouteCallback(routeCallback)
        isSearching = false
    }

    /**
     * Requests the route until Android grants it. Android may still list the route of a service it has already unbound, and
     * requesting that one fails silently.
     */
    private fun requestRoute() {
        triesLeft = MAX_TRIES
        handler.removeCallbacks(transfer)
        handler.postDelayed(transfer, FIRST_TRY_MS)
    }

    private val transfer = object : Runnable {
        override fun run() {
            if (!isSearching || triesLeft-- == 0) return
            router.routes.firstOrNull(::isSpeakerRoute)?.let(router::transferTo)
            handler.postDelayed(this, RETRY_MS)
        }
    }

    private fun isSpeakerRoute(route: MediaRoute2Info) = FEATURE in route.features
}

/**
 * Publishes the speaker as a route for [SpeakerRoute], with the volume of the speaker's player, which can be changed from
 * Android's output switcher. Android binds to it only while the app requests the route.
 */
class SpeakerRouteService : MediaRoute2ProviderService() {
    private val volumes get() = app.decks.volumes

    override fun onCreate() {
        super.onCreate()
        publish()
        volumes.onSpeakerChange = ::publish
    }

    override fun onDestroy() {
        volumes.onSpeakerChange = null
        super.onDestroy()
    }

    private var published: Pair<Int, Int>? = null

    private fun publish() {
        val volume = percent(app.decks.speaker.volume) to percent(volumes.limit)
        if (volume == published) return
        published = volume
        notifyRoutes(
            listOf(
                MediaRoute2Info.Builder(ROUTE, getString(R.string.speaker))
                    .addFeature(FEATURE)
                    .setVolumeHandling(MediaRoute2Info.PLAYBACK_VOLUME_VARIABLE)
                    .setVolume(volume.first)
                    .setVolumeMax(volume.second)
                    .apply {
                        if (Build.VERSION.SDK_INT >= 34) {
                            setType(MediaRoute2Info.TYPE_BUILTIN_SPEAKER)
                            setVisibilityRestricted(setOf(packageName))
                        }
                    }
                    .build(),
            ),
        )
        getSessionInfo(SESSION)?.let {
            notifySessionUpdated(RoutingSessionInfo.Builder(it).setVolume(volume.first).setVolumeMax(volume.second).build())
        }
    }

    override fun onCreateSession(requestId: Long, packageName: String, routeId: String, sessionHints: Bundle?) {
        if (packageName != this.packageName || routeId != ROUTE) return notifyRequestFailed(requestId, REASON_REJECTED)
        notifySessionCreated(
            requestId,
            RoutingSessionInfo.Builder(SESSION, packageName)
                .setName(getString(R.string.speaker))
                .addSelectedRoute(ROUTE)
                .setVolumeHandling(MediaRoute2Info.PLAYBACK_VOLUME_VARIABLE)
                .setVolume(percent(app.decks.speaker.volume))
                .setVolumeMax(percent(volumes.limit))
                .build(),
        )
    }

    override fun onReleaseSession(requestId: Long, sessionId: String) = notifySessionReleased(sessionId)
    override fun onSetSessionVolume(requestId: Long, sessionId: String, volume: Int) = change(volume)
    override fun onSetRouteVolume(requestId: Long, routeId: String, volume: Int) = change(volume)

    private fun change(volume: Int) = volumes.change(app.decks.speaker, volume / 100f)
    private fun percent(level: Float) = (level * 100).roundToInt()

    override fun onSelectRoute(requestId: Long, sessionId: String, routeId: String) = notifyRequestFailed(requestId, REASON_REJECTED)
    override fun onDeselectRoute(requestId: Long, sessionId: String, routeId: String) = notifyRequestFailed(requestId, REASON_REJECTED)
    override fun onTransferToRoute(requestId: Long, sessionId: String, routeId: String) = notifyRequestFailed(requestId, REASON_REJECTED)
}
