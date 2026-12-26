package com.dadplayer.playback

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.media.AudioManager
import android.media.VolumeProvider
import android.media.browse.MediaBrowser.MediaItem
import android.media.session.MediaSession
import android.media.session.MediaSessionManager.RemoteUserInfo
import android.media.session.PlaybackState
import android.os.Binder
import android.os.Bundle
import android.service.media.MediaBrowserService
import android.service.media.MediaBrowserService.BrowserRoot
import android.view.KeyEvent
import com.dadplayer.library.Track
import com.dadplayer.testing.FakeWeb
import com.dadplayer.testing.tagged
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter

private const val SPEAKER_CARD = 1
private const val HEADPHONES_CARD = 2
private const val TEN_MINUTES = 600_000L

class PlaybackServiceTest : PlaybackTest() {
    private val controller = Robolectric.buildService(PlaybackService::class.java)
    private val service: PlaybackService get() = controller.get()
    private val notifications = shadowOf(app.getSystemService(NotificationManager::class.java))

    private var isStarted = false

    private fun start(): ServiceController<PlaybackService> {
        decks
        isStarted = true
        return controller.create()
    }

    @After fun closeTheService() {
        if (isStarted) controller.destroy()
    }

    private fun card(id: Int): Notification? = notifications.getNotification(id)
    private val isInForeground get() = shadowOf(service).run { lastForegroundNotification != null && !isForegroundStopped }

    private fun session(deck: Deck): MediaSession = ReflectionHelpers.getField(ReflectionHelpers.getField<Map<Deck, DeckSession>>(service, "sessions").getValue(deck), "session")

    private fun state(deck: Deck): PlaybackState = ReflectionHelpers.getField(session(deck), "mPlaybackState")

    /** Does what Android does when the user touches a card. */
    private fun touch(deck: Deck, action: MediaSession.Callback.() -> Unit) {
        val handler = ReflectionHelpers.getField<Any>(session(deck), "mCallback")
        ReflectionHelpers.setField(handler, "mCurrentControllerInfo", RemoteUserInfo("com.android.systemui", 1, 1))
        ReflectionHelpers.getField<MediaSession.Callback>(handler, "mCallback").action()
        advance(50)
    }

    @Test fun showsACardForEachPlayerThatPlays() {
        connectHeadphones()
        start()
        assertNull(card(SPEAKER_CARD))
        speaker.play(songs(2, seconds = 60))
        speaker.waitToPlay()
        waitUntil("its card shows") { card(SPEAKER_CARD) != null }
        assertEquals("Song 1", card(SPEAKER_CARD)!!.extras.getString(Notification.EXTRA_TITLE))
        assertNull(card(HEADPHONES_CARD))
        assertFalse(isInForeground)
        headphones.play(songs(1, seconds = 60, first = 5))
        headphones.waitToPlay()
        waitUntil("its card shows") { card(HEADPHONES_CARD) != null && isInForeground }
        speaker.retain { false }
        waitUntil("its card goes") { card(SPEAKER_CARD) == null }
        waitForLog("Speaker: service out of the foreground")
    }

    @Test fun leavesTheForegroundTenMinutesAfterAPause() {
        connectHeadphones()
        start()
        headphones.play(songs(1, seconds = 60))
        headphones.waitToPlay()
        waitUntil("it's in the foreground") { isInForeground }
        headphones.pause()
        advance(TEN_MINUTES / 2)
        assertTrue(isInForeground)
        headphones.resume()
        headphones.waitToPlay()
        headphones.pause()
        advance(TEN_MINUTES - 10_000)
        assertTrue("the wait starts again", isInForeground)
        advance(20_000)
        assertFalse(isInForeground)
        assertNotNull("the card stays", card(HEADPHONES_CARD))
    }

    @Test fun duringACallItStaysInTheForegroundToResumeTheHeadphones() {
        connectHeadphones()
        start()
        headphones.play(songs(1, seconds = 60))
        headphones.waitToPlay()
        waitUntil("it's in the foreground") { isInForeground }
        phone.changeFocus(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        phone.startCall()
        headphones.waitToStop()
        advance(2 * TEN_MINUTES)
        assertTrue(isInForeground)
        phone.endCall()
        phone.changeFocus(AudioManager.AUDIOFOCUS_GAIN)
        headphones.waitToPlay()
    }

    @Test fun saysWhenAndroidForbidsTheForeground() {
        connectHeadphones()
        start()
        shadowOf(service).setThrowInStartForeground(IllegalStateException("not allowed"))
        headphones.play(songs(1, seconds = 60))
        waitForLog("Headphones: Android does NOT allow the foreground service: IllegalStateException not allowed")
    }

    @Test fun theCardsFollowThePlayers() {
        connectHeadphones()
        start()
        assertEquals(PlaybackState.STATE_NONE, state(speaker).state)
        speaker.play(songs(2, seconds = 60))
        speaker.waitToPlay()
        assertEquals(PlaybackState.STATE_PLAYING, state(speaker).state)
        assertTrue(state(speaker).actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L)
        assertTrue(session(headphones).isActive)
        assertFalse(session(speaker).isActive)
        touch(speaker) { onPause() }
        speaker.waitToStop()
        assertEquals(PlaybackState.STATE_PAUSED, state(speaker).state)
        waitForLog("Speaker: ⏸ pause (requested by com.android.systemui)")
        touch(speaker) { onPlay() }
        speaker.waitToPlay()
        touch(speaker) { onSkipToNext() }
        speaker.waitToPlay(2)
        touch(speaker) { onSkipToPrevious() }
        speaker.waitToPlay(1)
        touch(speaker) { onStop() }
        assertFalse(speaker.wantsToPlay)
    }

    @Test fun theCardOfAnEpisodeSkipsSeconds() {
        FakeWeb.publish("https://show.example/cover.png", tagged("cover.png"))
        start()
        speaker.play(listOf(episode(-1, seconds = 300).copy(cover = "https://show.example/cover.png")))
        speaker.waitToPlay()
        assertEquals(listOf("Back 10 seconds", "Forward 30 seconds"), state(speaker).customActions.map { "${it.name}" })
        touch(speaker) { onSeekTo(100_000) }
        assertTrue(speaker.positionMs >= 100_000)
        touch(speaker) { onCustomAction("forward", null) }
        touch(speaker) { onFastForward() }
        assertTrue(speaker.positionMs >= 160_000)
        touch(speaker) { onCustomAction("back", null) }
        touch(speaker) { onRewind() }
        assertTrue(speaker.positionMs in 140_000 until 150_000)
        waitUntil("the cover loads") { FakeWeb.requestsTo("https://show.example/cover.png").isNotEmpty() }
    }

    private fun button(code: Int) = Intent(Intent.ACTION_MEDIA_BUTTON).putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, code))

    @Test fun theHeadphoneButtonsAlwaysControlTheHeadphones() {
        connectHeadphones()
        start()
        val songs = songs(2, seconds = 60)
        speaker.play(songs.take(1))
        headphones.play(songs.drop(1))
        headphones.waitToPlay()
        touch(speaker) { onMediaButtonEvent(button(KeyEvent.KEYCODE_MEDIA_PAUSE)) }
        assertFalse(headphones.wantsToPlay)
        assertTrue(speaker.wantsToPlay)
    }

    @Test fun theSpeakersCardIsBoundToItsRoute() {
        start()
        val card = ReflectionHelpers.getField<Map<Deck, DeckSession>>(service, "sessions").getValue(speaker)
        fun volume() = ReflectionHelpers.getField<VolumeProvider?>(session(speaker), "mVolumeProvider")
        card.bindToRoute("route")
        assertEquals("route", volume()!!.volumeControlId)
        card.bindToRoute(null)
        assertNull(ReflectionHelpers.getField<String?>(card, "routingId"))
    }

    private fun restoreInHeadphones(songs: List<Track>) = headphones.restore(songs, 0, 0, shuffle = false, repeat = 0)

    @Test fun aButtonResumesWithTheServiceClosed() {
        connectHeadphones()
        restoreInHeadphones(songs(1, seconds = 60))
        start().withIntent(button(KeyEvent.KEYCODE_MEDIA_PLAY)).startCommand(0, 1)
        headphones.waitToPlay()
        advance(1_500)
        assertTrue(isInForeground)
        assertFalse(shadowOf(service).isStoppedBySelf)
    }

    @Test fun aButtonWithoutHeadphonesGivesUp() {
        decks
        restoreInHeadphones(songs(1))
        start().withIntent(button(KeyEvent.KEYCODE_MEDIA_PLAY)).startCommand(0, 1)
        advance(7_000)
        assertTrue(shadowOf(service).isStoppedBySelf)
        assertFalse(isInForeground)
        assertEquals(Service.START_NOT_STICKY, service.onStartCommand(null, 0, 2))
    }

    private fun androidAsksForTheLastThingPlayed() {
        val result = ReflectionHelpers.callConstructor(
            MediaBrowserService.Result::class.java,
            ClassParameter.from(MediaBrowserService::class.java, service),
            ClassParameter.from(Any::class.java, "last"),
        )
        @Suppress("UNCHECKED_CAST")
        service.onLoadChildren("last", result as MediaBrowserService.Result<List<MediaItem>>)
    }

    @Test fun offersTheLastThingPlayedToTheMediaCard() {
        connectHeadphones()
        start()
        assertNull(service.onGetRoot("systemui", 1, null))
        assertNotNull(service.onGetRoot("systemui", 1, Bundle().apply { putBoolean(BrowserRoot.EXTRA_RECENT, true) }))
        assertEquals(emptyList<MediaItem>(), service.recentItems())
        restoreInHeadphones(songs(1))
        advance(50)
        assertEquals(listOf("Song 1"), service.recentItems().map { "${it.description.title}" })
        androidAsksForTheLastThingPlayed()
        assertNotNull(service.onBind(Intent(PlaybackService.ACTION_KEEP_ALIVE)))
        assertNotNull(service.onBind(Intent(MediaBrowserService.SERVICE_INTERFACE)))
    }

    @Test fun swipingTheAppAwayStopsItOnlyIfNothingPlays() {
        start()
        speaker.play(songs(1, seconds = 60))
        speaker.waitToPlay()
        service.onTaskRemoved(null)
        assertFalse(shadowOf(service).isStoppedBySelf)
        speaker.pause()
        service.onTaskRemoved(null)
        assertTrue(shadowOf(service).isStoppedBySelf)
    }

    @Test fun closingTakesTheCardsAway() {
        start()
        speaker.play(songs(1, seconds = 60))
        speaker.waitToPlay()
        waitUntil("its card shows") { card(SPEAKER_CARD) != null }
        controller.destroy()
        isStarted = false
        assertNull(card(SPEAKER_CARD))
        assertNull(PlaybackService.running)
        speaker.pause()
        advance(100)
        assertNull(card(SPEAKER_CARD))
    }

    @Test fun theSpeakerHasItsOwnForegroundService() {
        shadowOf(app).setComponentNameAndServiceForBindService(ComponentName(app, PlaybackService::class.java), Binder())
        val alone = Robolectric.buildService(SpeakerForegroundService::class.java).create().startCommand(0, 1)
        assertNotNull("Android demands a notification", shadowOf(alone.get()).lastForegroundNotification)
        assertNull(alone.get().onBind(Intent()))
        advance(0)
        SpeakerForegroundService.stop()
        assertTrue(shadowOf(alone.get()).isStoppedBySelf)
        alone.destroy()
        advance(0)
        start()
        speaker.play(songs(1, seconds = 60))
        speaker.waitToPlay()
        val withPlayer = Robolectric.buildService(SpeakerForegroundService::class.java).create().startCommand(0, 1)
        assertEquals("Song 1", shadowOf(withPlayer.get()).lastForegroundNotification.extras.getString(Notification.EXTRA_TITLE))
        withPlayer.destroy()
    }
}
