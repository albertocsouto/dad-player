package com.dadplayer.ui.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance

/** Minimum WCAG contrast ratios, which go from 1 to 21. */
const val TEXT_CONTRAST = 4.5f
const val BODY_CONTRAST = 7f
const val EDGE_CONTRAST = 3f

private const val STEPS = 50
private val NEAR_BLACK = Color(0xFF111114)

fun contrast(a: Color, b: Color): Float {
    val (lighter, darker) = listOf(a.luminance(), b.luminance()).sortedDescending()
    return (lighter + 0.05f) / (darker + 0.05f)
}

/**
 * Lightens this color on dark themes, or darkens it on light ones, just enough to reach each contrast against its background. It
 * keeps the hue.
 */
fun Color.readable(dark: Boolean, vararg needs: Pair<Color, Float>): Color {
    val extreme = if (dark) Color.White else Color.Black
    return (0..STEPS).asSequence()
        .map { step -> lerp(this, extreme, step / STEPS.toFloat()) }
        .firstOrNull { candidate -> needs.all { (background, ratio) -> contrast(candidate, background) >= ratio } }
        ?: extreme
}

/** White or near black, whichever is more readable on [background]. */
fun textOn(background: Color): Color = listOf(Color.White, NEAR_BLACK).maxBy { contrast(it, background) }
