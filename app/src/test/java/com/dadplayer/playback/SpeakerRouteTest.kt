package com.dadplayer.playback

import android.media.MediaRoute2Info
import android.media.MediaRoute2ProviderService
import android.media.MediaRouter2
import android.media.MediaRouter2.RoutingController
import android.media.RoutingSessionInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

private const val FEATURE = "com.dadplayer.SPEAKER"

class SpeakerRouteTest : PlaybackTest() {
    private val router = MediaRouter2.getInstance(app)
    private var changes = 0
    private val route = SpeakerRoute(app) { changes++ }
    private val transfers: MediaRouter2.TransferCallback = ReflectionHelpers.getField(route, "transferCallback")
    private val discoveries: MediaRouter2.RouteCallback = ReflectionHelpers.getField(route, "routeCallback")

    /** Robolectric doesn't implement routes, so these do what Android does when it finds and grants them. */
    @Suppress("DEPRECATION")
    private fun androidFinds(id: String, feature: String) {
        val info = MediaRoute2Info.Builder(id, id).addFeature(feature).build()
        ReflectionHelpers.getField<MutableMap<String, MediaRoute2Info>>(router, "mRoutes")[info.id] = info
        ReflectionHelpers.setField(router, "mFilteredRoutes", listOf(info))
        discoveries.onRoutesAdded(listOf(info))
        advance(200)
    }

    private fun androidGrants(id: String): RoutingController {
        val session = RoutingSessionInfo.Builder("session of $id", app.packageName).addSelectedRoute(id).build()
        val controller = ReflectionHelpers.callConstructor(
            RoutingController::class.java,
            ClassParameter.from(MediaRouter2::class.java, router),
            ClassParameter.from(RoutingSessionInfo::class.java, session),
        )
        transfers.onTransfer(controller, controller)
        return controller
    }

    @Test fun bindsToTheRouteOnceGranted() {
        route.start()
        route.start()
        assertNull(route.routingId)
        androidFinds("speaker", FEATURE)
        val controller = androidGrants("speaker")
        assertEquals(controller.id, route.routingId)
        assertEquals(1, changes)
        androidFinds("other", "other")
        androidGrants("other")
        assertEquals(controller.id, route.routingId)
        transfers.onStop(androidGrants("other"))
        assertEquals(controller.id, route.routingId)
        transfers.onStop(controller)
        assertNull("it looks for it again", route.routingId)
        assertEquals(2, changes)
        route.stop()
        route.stop()
    }

    @Test fun releasesARouteThatIsNoLongerWanted() {
        route.start()
        androidFinds("speaker", FEATURE)
        route.stop()
        val controller = androidGrants("speaker")
        assertTrue(controller.isReleased)
        assertNull(route.routingId)
    }

    @Test fun givesUpAfterAWhile() {
        route.start()
        androidFinds("speaker", FEATURE)
        advance(30_000)
        assertEquals(0, ReflectionHelpers.getField<Int>(route, "triesLeft").coerceAtLeast(0))
        route.stop()
    }

    @Test fun theRouteChangesTheVolumeOfTheSpeaker() {
        decks
        val provider = Robolectric.buildService(SpeakerRouteService::class.java).create()
        val service = provider.get()
        service.onCreateSession(1, "another.app", "speaker", null)
        assertNull(service.getSessionInfo("speaker"))
        service.onCreateSession(MediaRoute2ProviderService.REQUEST_ID_NONE, app.packageName, "speaker", null)
        assertEquals(60, service.getSessionInfo("speaker")!!.volume)
        service.onSetRouteVolume(3, "speaker", 20)
        assertEquals(0.2f, speaker.volume, 0.01f)
        assertEquals(20, service.getSessionInfo("speaker")!!.volume)
        service.onSetSessionVolume(4, "speaker", 40)
        assertEquals(0.4f, speaker.volume, 0.01f)
        service.onSelectRoute(5, "speaker", "speaker")
        service.onDeselectRoute(6, "speaker", "speaker")
        service.onTransferToRoute(7, "speaker", "speaker")
        service.onReleaseSession(8, "speaker")
        assertNull(service.getSessionInfo("speaker"))
        provider.destroy()
        assertNull(decks.volumes.onSpeakerChange)
    }
}
