package com.dadplayer.playback

import kotlin.math.ceil
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

private const val DEFAULT_RANGE_DB = 50f

/**
 * Android's volume scale for an output: [steps] steps, each with a loudness in decibels, where 0 is the loudest.
 *
 * The table is read once, because during a call Android reports other values, down to silence. If [read] fails, it uses a scale
 * similar to Android's default one.
 */
class Scale(val steps: Int, read: (step: Int) -> Float?) {
    private val decibels = (1..steps).map(read).let { values ->
        val valid = values.filterNotNull().filter { it.isFinite() && it <= 0f }
        if (valid.size == steps && valid == valid.sorted()) valid else (1..steps).map { (it - steps) * DEFAULT_RANGE_DB / steps }
    }

    private fun decibels(step: Int) = decibels[step - 1]

    /** The step closest to [level], but never silence unless [level] is 0. */
    fun step(level: Float) = (level * steps).roundToInt().coerceIn(if (level > 0f) 1 else 0, steps)

    /** The first step at least as loud as [level]. */
    fun stepFor(level: Float) = ceil(level * steps - 0.001f).toInt().coerceIn(0, steps)

    fun level(step: Int) = step.toFloat() / steps

    /** The loudness in decibels of a level from 0 to 1, interpolated between steps. */
    private fun loudness(level: Float): Float {
        val position = level.coerceIn(0f, 1f) * steps
        val below = position.toInt()
        return when (below) {
            steps -> decibels(steps)
            0 -> decibels(1) + 20 * log10(position)
            else -> decibels(below) + (decibels(below + 1) - decibels(below)) * (position - below)
        }
    }

    /**
     * The factor that makes the sound as loud as [level] while the phone is at [step]. It's never above 1, because Android clips
     * what goes over full scale and distorts.
     */
    fun gain(level: Float, step: Int): Float = when {
        level <= 0f || step <= 0 -> 0f
        level >= level(step) -> 1f
        else -> 10f.pow((loudness(level) - decibels(step)) / 20).coerceAtMost(1f)
    }
}

/**
 * The volume of the speaker's player: a [level] from 0 to 1 on the speaker's scale, never above [limit].
 *
 * When the speaker is the [isOnlyOutput], the level is the phone's volume, which the volume keys change. With headphones
 * connected the keys change theirs, and the speaker stays at its [phoneStep]. Then [gain] makes the player quieter than that
 * step, and to make it louder the phone has to go up to the [requiredStep].
 *
 * @param phoneStep null if Android hasn't stored it yet. It's assumed to be the loudest, so nothing gets louder than expected.
 */
class SpeakerLevel(private val scale: Scale, level: Float, phoneStep: Int?, limit: Float, isOnlyOutput: Boolean) {
    var level = level.coerceIn(0f, limit)
        private set

    var phoneStep = phoneStep ?: scale.steps
        private set

    private var isPhoneStepAssumed = phoneStep == null

    var isOnlyOutput = isOnlyOutput
        private set

    var limit = limit
        set(value) {
            field = value
            level = if (isOnlyOutput) scale.level(phoneStep).coerceAtMost(value) else level.coerceAtMost(value)
        }

    val gain get() = scale.gain(level, phoneStep)

    /** The step the phone's speaker has to go up to for this level, or null if it's loud enough. */
    val requiredStep get() = scale.stepFor(level).takeIf { it > phoneStep }

    fun choose(wanted: Float) {
        level = wanted.coerceIn(0f, limit)
    }

    /** The volume of the speaker changed outside the player: with the keys, or in another app. */
    fun onPhoneStep(step: Int) {
        if (isPhoneStepAssumed && !isOnlyOutput) return onRaised(step)
        if (step == phoneStep && !isOnlyOutput) return
        val audible = level.coerceAtMost(scale.level(phoneStep))
        val change = scale.level(step) - scale.level(phoneStep)
        val isSilent = phoneStep == 0 || step == 0
        phoneStep = step
        level = (if (isOnlyOutput || isSilent) scale.level(step) else audible + change).coerceIn(0f, limit)
    }

    /** The phone moved to [step] to reach this level, which doesn't change. */
    fun onRaised(step: Int) {
        phoneStep = step
        isPhoneStepAssumed = false
    }

    /** From now on, the level is independent of the volume keys. */
    fun onHeadphonesConnected() {
        isOnlyOutput = false
    }

    /**
     * The phone's volume, now at [phoneStep], and the level are the same again. Returns the step to set the phone to, or null to
     * take the phone's. It never gets louder, except to keep the same loudness while [isPlaying].
     */
    fun onHeadphonesDisconnected(phoneStep: Int, isPlaying: Boolean): Int? {
        onRaised(phoneStep)
        isOnlyOutput = true
        val step = scale.step(level)
        val isHeldByLimit = step < phoneStep && level >= limit
        val canChange = step < phoneStep || (step > phoneStep && isPlaying)
        if (canChange && !isHeldByLimit) return step
        level = scale.level(phoneStep).coerceAtMost(limit)
        return null
    }
}
