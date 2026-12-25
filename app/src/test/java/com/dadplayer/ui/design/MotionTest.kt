@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.dadplayer.ui.design

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Animations must not bounce. */
class MotionTest {
    @Test fun calmMotionDoesNotBounce() {
        val specs: List<FiniteAnimationSpec<Float>> = with(CalmMotion) {
            listOf(
                defaultSpatialSpec(),
                fastSpatialSpec(),
                slowSpatialSpec(),
                defaultEffectsSpec(),
                fastEffectsSpec(),
                slowEffectsSpec(),
            )
        }
        specs.forEach { assertEquals(Spring.DampingRatioNoBouncy, (it as SpringSpec).dampingRatio) }
    }

    @Test fun transitionsDoNotAnimateTheSize() {
        listOf(Motion.fadeThrough, Motion.reveal, Motion.crossfade).forEach { assertNull(it.sizeTransform) }
    }

    @Test fun noCodeUsesABouncySpring() {
        val bouncy = File("src/main/java").walk().filter { it.extension == "kt" && "Bouncy" in it.readText().replace("NoBouncy", "") }
        assertEquals(emptyList<String>(), bouncy.map { it.name }.toList())
    }
}
