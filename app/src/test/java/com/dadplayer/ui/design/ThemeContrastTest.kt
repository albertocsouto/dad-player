package com.dadplayer.ui.design

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks the contrast of every theme on every surface: 4.5:1 for text, 7:1 for body text and 3:1 for borders. */
class ThemeContrastTest {
    private val failures = mutableListOf<String>()

    private fun need(theme: String, what: String, fg: Color, bg: Color, ratio: Float) {
        val c = contrast(fg, bg)
        if (c < ratio) failures += "%-18s %-38s %.2f < %.1f".format(theme, what, c, ratio)
    }

    private fun decks(name: String, speaker: DeckColors, headphones: DeckColors, background: Color, high: Color) {
        for ((who, d) in listOf("Speaker" to speaker, "Headphones" to headphones)) {
            need(name, "$who: color on background", d.main, background, 4.5f)
            need(name, "$who: color on raised surface", d.main, high, 4.5f)
            need(name, "$who: color on its container", d.main, d.container, 4.5f)
            for (under in listOf(d.container, high)) {
                need(name, "$who: icon of an empty player on its tint", d.main, lerp(under, d.main, 0.18f), 3f)
            }
            need(name, "$who: text on its color", d.onMain, d.main, 4.5f)
            need(name, "$who: text on its container", d.onContainer, d.container, 4.5f)
            need(name, "$who: second line on its container", d.subtle, d.container, 4.5f)
        }
    }

    private fun scheme(name: String, s: ColorScheme, speaker: DeckColors, headphones: DeckColors) {
        val grounds = listOf(
            "background" to s.surface,
            "container" to s.surfaceContainer,
            "raised" to s.surfaceContainerHigh,
            "highest" to s.surfaceContainerHighest,
            "Speaker container" to speaker.container,
            "Headphones container" to headphones.container,
        )
        for ((where, bg) in grounds) {
            need(name, "text on $where", s.onSurface, bg, 4.5f)
            need(name, "grey text on $where", s.onSurfaceVariant, bg, 4.5f)
            need(name, "error on $where", s.error, bg, 4.5f)
        }
        need(name, "body text on background", s.onSurface, s.surface, 7f)
        need(name, "primary on background", s.primary, s.surface, 4.5f)
        need(name, "primary on raised", s.primary, s.surfaceContainerHigh, 4.5f)
        need(name, "text on primary", s.onPrimary, s.primary, 4.5f)
        need(name, "text on primary container", s.onPrimaryContainer, s.primaryContainer, 4.5f)
        need(name, "text on secondary container", s.onSecondaryContainer, s.secondaryContainer, 4.5f)
        need(name, "border on background", s.outline, s.surface, 3f)
        need(name, "border on raised", s.outline, s.surfaceContainerHigh, 3f)
        decks(name, speaker, headphones, s.surface, s.surfaceContainerHigh)
    }

    @Test fun contrastMatchesWcag() {
        assertTrue(contrast(Color.White, Color.Black) in 20.9f..21.1f)
        assertTrue(contrast(Color.White, Color.White) in 0.99f..1.01f)
    }

    @Test fun aColorMadeReadableKeepsItsHue() {
        val background = Color(0xFF2B2B2B)
        val surface = Color(0xFF3C3F41)
        val orange = Color(0xFFCC7832)
        assertTrue("raw, it isn't readable", contrast(orange, lerp(background, orange, 0.3f)) < 4.5f)
        val fixed = orange.readable(true, background to 4.5f, surface to 4.5f)
        assertTrue(contrast(fixed, surface) >= 4.5f)
        assertTrue("still orange", fixed.red > fixed.green && fixed.green > fixed.blue)
    }

    @Test fun everyThemeIsReadable() {
        for (theme in DARK_THEMES + LIGHT_THEMES) {
            if (theme.material) {
                val inPlaceOfAWallpapers = if (theme.dark) darkColorScheme() else lightColorScheme()
                val (s, d) = materialRoles(inPlaceOfAWallpapers, theme.dark)
                scheme(theme.name + (if (theme.dark) " dark" else " light"), s, d.speaker, d.headphones)
            } else {
                val roles = theme.roles()
                scheme(theme.name, roles.scheme(theme.dark), roles.speaker, roles.headphones)
            }
        }
        assertTrue("Unreadable pairs:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
