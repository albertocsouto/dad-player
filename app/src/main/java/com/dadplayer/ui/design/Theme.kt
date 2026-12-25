package com.dadplayer.ui.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.dadplayer.playback.Deck
import com.dadplayer.playback.SPEAKER

/**
 * The colors that identify a player. [main] is readable as text on the background, on raised surfaces and on [container].
 * [subtle] is for secondary text on [container].
 */
@Immutable
data class DeckColors(val main: Color, val onMain: Color, val container: Color, val onContainer: Color, val subtle: Color)

@Immutable
data class DeckPalette(val speaker: DeckColors, val headphones: DeckColors)

val LocalDeckPalette = staticCompositionLocalOf<DeckPalette> { error("no deck palette: use AppTheme") }

/** Whether the app is in dark mode, which may differ from the system. */
val LocalDark = staticCompositionLocalOf { false }

@Composable
fun colorsOf(deck: Deck): DeckColors = LocalDeckPalette.current.let { if (deck.id == SPEAKER) it.speaker else it.headphones }

@Composable
fun AppTheme(settings: ThemeSettings, content: @Composable () -> Unit) {
    val dark = when (settings.appearance) {
        Appearance.SYSTEM -> isSystemInDarkTheme()
        Appearance.LIGHT -> false
        Appearance.DARK -> true
    }
    val theme = if (dark) settings.dark else settings.light
    val context = LocalContext.current
    val (scheme, decks) = if (theme.material) {
        val dynamic = if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        materialRoles(dynamic, dark)
    } else {
        val roles = theme.roles()
        roles.scheme(dark) to DeckPalette(roles.speaker, roles.headphones)
    }
    MaterialExpressiveTheme(colorScheme = scheme, motionScheme = CalmMotion, shapes = AppShapes) {
        CompositionLocalProvider(LocalDeckPalette provides decks, LocalDark provides dark, content = content)
    }
}
