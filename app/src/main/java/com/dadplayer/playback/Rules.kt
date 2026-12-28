package com.dadplayer.playback

/** The output a player should use. [blocked] means it must stay paused because the one it requires isn't connected. */
data class Route<D>(val device: D?, val blocked: Boolean)

/** Chooses a player's output. When a missing output comes back, playback doesn't resume by itself. */
fun <D> route(outputs: List<D>, accepts: (D) -> Boolean, isRequired: Boolean): Route<D> {
    val device = outputs.firstOrNull(accepts)
    return Route(device, blocked = isRequired && device == null)
}

/**
 * Whether a player takes part in the audio focus, which makes it pause other apps and be paused by them. With headphones
 * connected, other apps play there, so the speaker's player can go on beside them without it.
 */
fun sharesFocus(isSpeakerPlayer: Boolean, headphonesConnected: Boolean) = !(isSpeakerPlayer && headphonesConnected)

/**
 * Handles a single audio focus for the whole app, so the two players never pause each other. After a transient loss, such as a
 * call, it resumes the players it paused, if they [Pausable.resumesByItself]. After a permanent one, such as another music app, it
 * doesn't.
 */
class FocusPolicy(private val players: () -> List<Pausable>) {
    interface Pausable {
        val wantsToPlay: Boolean

        /** The speaker doesn't: a sound that everybody hears only starts when the user asks. */
        val resumesByItself: Boolean

        fun pause()

        fun resume()
    }

    private var toResume: List<Pausable> = emptyList()

    /** Whether there are paused players that will resume when the focus comes back. The focus must be kept meanwhile. */
    val isWaiting get() = toResume.isNotEmpty()

    val anyWantsToPlay get() = players().any { it.wantsToPlay }

    /** Something else may interrupt before the players resume, such as a second call, so the ones that were waiting still wait. */
    fun onLoss(transient: Boolean) {
        toResume = if (transient) players().filter { it in toResume || (it.wantsToPlay && it.resumesByItself) } else emptyList()
        players().forEach { it.pause() }
    }

    fun onGain() {
        val resuming = toResume
        forget()
        resuming.forEach { it.resume() }
    }

    /** Leaves paused the players that were going to resume. */
    fun forget() {
        toResume = emptyList()
    }
}
