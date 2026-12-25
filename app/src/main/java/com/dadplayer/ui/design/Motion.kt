@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.dadplayer.ui.design

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

/**
 * The app's animations. Each touch causes a single movement, without bounces. In transitions the old content disappears before
 * the new one is visible, so they never overlap, and the size doesn't animate, because that would move what's around.
 */
object Motion {
    private const val LEAVING_MS = 90
    private const val ARRIVING_MS = 210
    private const val COVERING_MS = 250
    private const val ICON_MS = 120
    private val PAGE_STEP = 30.dp
    private val quickThenGentle = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    private val stepping: FiniteAnimationSpec<IntOffset> = tween(LEAVING_MS + ARRIVING_MS, easing = quickThenGentle)
    private val wholeScreen: FiniteAnimationSpec<IntOffset> = spring(Spring.DampingRatioNoBouncy, stiffness = 420f)

    val settling: FiniteAnimationSpec<Float> = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMedium)

    /** For the pager and the indicator of its tabs, so they move together. */
    val sliding: FiniteAnimationSpec<Float> = spring(Spring.DampingRatioNoBouncy, stiffness = 420f)

    /** Pages enter from the right, or from the left when going back. */
    @Composable
    fun pageTransition(goingBack: Boolean): ContentTransform {
        val step = with(LocalDensity.current) { PAGE_STEP.roundToPx() } * if (goingBack) -1 else 1
        return ContentTransform(
            targetContentEnter = slideInHorizontally(stepping) { step } + arriving,
            initialContentExit = slideOutHorizontally(stepping) { -step } + leaving,
            sizeTransform = null,
        )
    }

    val fadeThrough = ContentTransform(arriving, leaving, sizeTransform = null)

    /** For small icons that replace each other. They overlap so that their button is never empty. */
    val crossfade = ContentTransform(fadeIn(tween(ICON_MS)), fadeOut(tween(ICON_MS)), sizeTransform = null)

    /** The new image fades in over the old one, which stays until it's covered. */
    val reveal = ContentTransform(
        targetContentEnter = fadeIn(tween(COVERING_MS)),
        initialContentExit = fadeOut(tween(durationMillis = 1, delayMillis = COVERING_MS)),
        sizeTransform = null,
    )

    val appearing = fadeIn(tween(ARRIVING_MS))

    fun up() = slideInVertically(wholeScreen) { height -> height }

    fun down() = slideOutVertically(wholeScreen) { height -> height }

    private val arriving get() = fadeIn(tween(ARRIVING_MS, delayMillis = LEAVING_MS, easing = LinearOutSlowInEasing))
    private val leaving get() = fadeOut(tween(LEAVING_MS, easing = LinearEasing))
}

/** Replaces the content in the same place. While [key] stays the same, the content updates without a transition. */
@Composable
fun <T> FadeThrough(now: T, modifier: Modifier = Modifier, key: (T) -> Any? = { it }, content: @Composable (T) -> Unit) =
    AnimatedContent(now, modifier, contentKey = key, transitionSpec = { Motion.fadeThrough }, label = "in place") { content(it) }

@Composable
fun <T> IconCrossfade(now: T, content: @Composable (T) -> Unit) =
    AnimatedContent(now, transitionSpec = { Motion.crossfade }, label = "into one another") { content(it) }

@Composable
fun <T> Reveal(now: T, modifier: Modifier = Modifier, key: (T) -> Any?, content: @Composable (T) -> Unit) =
    AnimatedContent(now, modifier, contentKey = key, transitionSpec = { Motion.reveal }, label = "reveal") { content(it) }

/** Material's motion for its own components, but without the bounce of the expressive scheme. */
object CalmMotion : MotionScheme {
    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> = settling(700f)

    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = settling(1400f)

    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = settling(300f)

    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = settling(1600f)

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = settling(3800f)

    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = settling(800f)

    private fun <T> settling(stiffness: Float): FiniteAnimationSpec<T> = spring(Spring.DampingRatioNoBouncy, stiffness)
}
