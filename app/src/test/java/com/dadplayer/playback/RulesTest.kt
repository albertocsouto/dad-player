package com.dadplayer.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RulesTest {
    private val isSpeaker = { output: String -> output == SPEAKER }
    private val isHeadphones = { output: String -> output == HEADPHONES }

    @Test fun eachPlayerUsesItsOwnOutput() {
        val outputs = listOf(HEADPHONES, SPEAKER)
        assertEquals(Route(SPEAKER, blocked = false), route(outputs, isSpeaker, isRequired = false))
        assertEquals(Route(HEADPHONES, blocked = false), route(outputs, isHeadphones, isRequired = true))
    }

    @Test fun disconnectingTheHeadphonesOnlyBlocksTheirPlayer() {
        val outputs = listOf(SPEAKER)
        assertEquals(Route(SPEAKER, blocked = false), route(outputs, isSpeaker, isRequired = false))
        assertEquals(Route<String>(null, blocked = true), route(outputs, isHeadphones, isRequired = true))
    }

    @Test fun theSpeakerOnlyLeavesTheFocusWithHeadphones() {
        assertTrue(sharesFocus(isSpeakerPlayer = true, headphonesConnected = false))
        assertFalse(sharesFocus(isSpeakerPlayer = true, headphonesConnected = true))
        assertTrue(sharesFocus(isSpeakerPlayer = false, headphonesConnected = true))
        assertTrue(sharesFocus(isSpeakerPlayer = false, headphonesConnected = false))
    }

    private class FakePlayer(var isPlaying: Boolean) : FocusPolicy.Pausable {
        override val wantsToPlay get() = isPlaying

        override fun pause() {
            isPlaying = false
        }

        override fun resume() {
            isPlaying = true
        }
    }

    @Test fun aTransientLossResumesOnlyWhatWasPlaying() {
        val isPlaying = FakePlayer(true)
        val paused = FakePlayer(false)
        val policy = FocusPolicy { listOf(isPlaying, paused) }
        policy.onLoss(transient = true)
        assertFalse(isPlaying.isPlaying)
        assertTrue(policy.isWaiting)
        policy.onGain()
        assertTrue(isPlaying.isPlaying)
        assertFalse(paused.isPlaying)
        assertFalse(policy.isWaiting)
    }

    @Test fun aPermanentLossDoesNotResume() {
        val players = listOf(FakePlayer(true), FakePlayer(true))
        val policy = FocusPolicy { players }
        policy.onLoss(transient = false)
        policy.onGain()
        assertTrue(players.none { it.isPlaying })
    }

    @Test fun withHeadphonesAnotherAppPausesOneAndACallPausesBoth() {
        val speaker = FakePlayer(true)
        val headphones = FakePlayer(true)
        val (inFocus, outOfFocus) = listOf(speaker, headphones).partition { sharesFocus(it == speaker, headphonesConnected = true) }
        val focusPolicy = FocusPolicy { inFocus }
        val callPolicy = FocusPolicy { outOfFocus }

        focusPolicy.onLoss(transient = false)
        assertTrue(speaker.isPlaying)
        assertFalse(headphones.isPlaying)

        callPolicy.onLoss(transient = true)
        assertFalse(speaker.isPlaying)
        callPolicy.onGain()
        assertTrue(speaker.isPlaying)
    }
}
