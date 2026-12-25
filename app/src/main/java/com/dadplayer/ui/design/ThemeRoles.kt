package com.dadplayer.ui.design

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

data class Roles(
    val background: Color,
    val lowest: Color,
    val low: Color,
    val container: Color,
    val high: Color,
    val highest: Color,
    val text: Color,
    val muted: Color,
    val outline: Color,
    val primary: Color,
    val secondary: Color,
    val error: Color,
    val speaker: DeckColors,
    val headphones: DeckColors,
)

/** Derives a player's colors from [base], readable on the surfaces of the theme. */
fun deckColors(base: Color, background: Color, high: Color, text: Color, dark: Boolean): DeckColors {
    val container = lerp(background, base, if (dark) 0.24f else 0.16f)
    val main = base.readable(dark, background to TEXT_CONTRAST, high to TEXT_CONTRAST, container to TEXT_CONTRAST)
    val onContainer = text.readable(dark, container to BODY_CONTRAST)
    val subtle = lerp(onContainer, container, 0.3f).readable(dark, container to TEXT_CONTRAST)
    return DeckColors(main, textOn(main), container, onContainer, subtle)
}

fun AppColors.roles(): Roles {
    val lowest = lerp(background, if (dark) Color.Black else Color.White, 0.35f)
    val low = lerp(background, surface, 0.35f)
    val container = lerp(background, surface, 0.65f)
    val high = surface
    val highest = lerp(surface, text, 0.08f)
    val body = text.readable(dark, background to BODY_CONTRAST, highest to TEXT_CONTRAST)
    val speaker = deckColors(speaker, background, high, body, dark)
    val headphones = deckColors(headphones, background, high, body, dark)
    val surfacesWithText = listOf(background, container, high, highest, speaker.container, headphones.container)
    fun readable(color: Color, ratio: Float) = color.readable(dark, *surfacesWithText.map { it to ratio }.toTypedArray())
    return Roles(
        background = background,
        lowest = lowest,
        low = low,
        container = container,
        high = high,
        highest = highest,
        text = readable(body, TEXT_CONTRAST),
        muted = readable(lerp(body, background, 0.3f), TEXT_CONTRAST),
        outline = readable(lerp(body, background, 0.5f), EDGE_CONTRAST),
        primary = readable(primary, TEXT_CONTRAST),
        secondary = readable(secondary, TEXT_CONTRAST),
        error = readable(error, TEXT_CONTRAST),
        speaker = speaker,
        headphones = headphones,
    )
}

internal fun Roles.scheme(dark: Boolean): ColorScheme {
    fun tint(color: Color) = lerp(background, color, 0.28f)
    fun onTint(color: Color) = text.readable(dark, tint(color) to BODY_CONTRAST)
    return (if (dark) darkColorScheme() else lightColorScheme()).copy(
        primary = primary, onPrimary = textOn(primary), primaryContainer = tint(primary), onPrimaryContainer = onTint(primary),
        inversePrimary = primary,
        secondary = secondary,
        onSecondary = textOn(secondary),
        secondaryContainer = tint(secondary), onSecondaryContainer = onTint(secondary),
        tertiary = speaker.main, onTertiary = speaker.onMain,
        tertiaryContainer = speaker.container, onTertiaryContainer = speaker.onContainer,
        background = background, onBackground = text, surface = background, onSurface = text,
        surfaceVariant = high, onSurfaceVariant = muted, surfaceTint = primary,
        inverseSurface = text, inverseOnSurface = background,
        error = error, onError = textOn(error), errorContainer = tint(error), onErrorContainer = onTint(error),
        outline = outline, outlineVariant = lerp(background, outline, 0.45f),
        surfaceBright = if (dark) high else lowest, surfaceDim = if (dark) lowest else high,
        surfaceContainerLowest = lowest, surfaceContainerLow = low, surfaceContainer = container,
        surfaceContainerHigh = high, surfaceContainerHighest = highest,
    )
}

private val ORANGE_ON_DARK = Color(0xFFFFB68F)
private val ORANGE_ON_LIGHT = Color(0xFFC75000)
private val BLUE_ON_DARK = Color(0xFFB6C4FF)
private val BLUE_ON_LIGHT = Color(0xFF3557C9)

/** The system's dynamic colors, plus an orange and a blue for the players that are readable on them. */
fun materialRoles(wallpaper: ColorScheme, dark: Boolean): Pair<ColorScheme, DeckPalette> {
    fun deckColors(base: Color) = deckColors(base, wallpaper.surface, wallpaper.surfaceContainerHigh, wallpaper.onSurface, dark)
    val speaker = deckColors(if (dark) ORANGE_ON_DARK else ORANGE_ON_LIGHT)
    val headphones = deckColors(if (dark) BLUE_ON_DARK else BLUE_ON_LIGHT)
    val surfacesWithText = wallpaper.run {
        listOf(surface, surfaceContainerHigh, surfaceContainerHighest, speaker.container, headphones.container)
    }
    fun readable(color: Color) = color.readable(dark, *surfacesWithText.map { it to TEXT_CONTRAST }.toTypedArray())
    val scheme = wallpaper.copy(onSurfaceVariant = readable(wallpaper.onSurfaceVariant), error = readable(wallpaper.error))
    return scheme to DeckPalette(speaker, headphones)
}
