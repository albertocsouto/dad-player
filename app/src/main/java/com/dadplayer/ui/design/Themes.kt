package com.dadplayer.ui.design

import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.core.content.edit
import com.dadplayer.R

/**
 * A color theme. [material] uses the system's dynamic colors, and the rest are popular code editor palettes. Each player has its
 * own color: a warm one for the [speaker] and a cool one for the [headphones].
 */
@Immutable
data class AppColors(
    val id: String,
    val name: String,
    val dark: Boolean,
    val background: Color = Color.Unspecified,
    val surface: Color = Color.Unspecified,
    val text: Color = Color.Unspecified,
    val primary: Color = Color.Unspecified,
    val secondary: Color = Color.Unspecified,
    val speaker: Color = Color.Unspecified,
    val headphones: Color = Color.Unspecified,
    val error: Color = Color.Unspecified,
) {
    val material get() = id == "material"
}

private const val OPAQUE = 0xFF000000

private fun c(rgb: Long) = Color(OPAQUE or rgb)

val DARK_THEMES = listOf(
    AppColors("material", "Material You", dark = true),
    AppColors(
        "darcula", "Darcula", dark = true, background = c(0x2B2B2B), surface = c(0x3C3F41), text = c(0xA9B7C6),
        primary = c(0xFFC66D), secondary = c(0x6A8759), speaker = c(0xCC7832), headphones = c(0x6897BB), error = c(0xBC3F3C),
    ),
    AppColors(
        "dracula", "Dracula", dark = true, background = c(0x282A36), surface = c(0x44475A), text = c(0xF8F8F2),
        primary = c(0xBD93F9), secondary = c(0xFF79C6), speaker = c(0xFFB86C), headphones = c(0x8BE9FD), error = c(0xFF5555),
    ),
    AppColors(
        "onedark", "One Dark", dark = true, background = c(0x282C34), surface = c(0x3A3F4B), text = c(0xABB2BF),
        primary = c(0xC678DD), secondary = c(0x98C379), speaker = c(0xD19A66), headphones = c(0x61AFEF), error = c(0xE06C75),
    ),
    AppColors(
        "monokai", "Monokai", dark = true, background = c(0x272822), surface = c(0x3E3D32), text = c(0xF8F8F2),
        primary = c(0xA6E22E), secondary = c(0xE6DB74), speaker = c(0xFD971F), headphones = c(0x66D9EF), error = c(0xF92672),
    ),
    AppColors(
        "nord", "Nord", dark = true, background = c(0x2E3440), surface = c(0x3B4252), text = c(0xECEFF4),
        primary = c(0x88C0D0), secondary = c(0xA3BE8C), speaker = c(0xD08770), headphones = c(0x81A1C1), error = c(0xBF616A),
    ),
    AppColors(
        "solarized-dark", "Solarized Dark", dark = true, background = c(0x002B36), surface = c(0x073642), text = c(0x93A1A1),
        primary = c(0x2AA198), secondary = c(0x859900), speaker = c(0xCB4B16), headphones = c(0x268BD2), error = c(0xDC322F),
    ),
    AppColors(
        "gruvbox-dark", "Gruvbox Dark", dark = true, background = c(0x282828), surface = c(0x3C3836), text = c(0xEBDBB2),
        primary = c(0xFABD2F), secondary = c(0xB8BB26), speaker = c(0xFE8019), headphones = c(0x83A598), error = c(0xFB4934),
    ),
    AppColors(
        "mocha", "Catppuccin Mocha", dark = true, background = c(0x1E1E2E), surface = c(0x313244), text = c(0xCDD6F4),
        primary = c(0xCBA6F7), secondary = c(0xA6E3A1), speaker = c(0xFAB387), headphones = c(0x89B4FA), error = c(0xF38BA8),
    ),
)

val LIGHT_THEMES = listOf(
    AppColors("material", "Material You", dark = false),
    AppColors(
        "solarized-light", "Solarized Light", dark = false, background = c(0xFDF6E3), surface = c(0xEEE8D5), text = c(0x586E75),
        primary = c(0x2AA198), secondary = c(0x859900), speaker = c(0xCB4B16), headphones = c(0x268BD2), error = c(0xDC322F),
    ),
    AppColors(
        "gruvbox-light", "Gruvbox Light", dark = false, background = c(0xFBF1C7), surface = c(0xEBDBB2), text = c(0x3C3836),
        primary = c(0xB57614), secondary = c(0x79740E), speaker = c(0xAF3A03), headphones = c(0x076678), error = c(0x9D0006),
    ),
    AppColors(
        "latte", "Catppuccin Latte", dark = false, background = c(0xEFF1F5), surface = c(0xDCE0E8), text = c(0x4C4F69),
        primary = c(0x8839EF), secondary = c(0x40A02B), speaker = c(0xFE640B), headphones = c(0x1E66F5), error = c(0xD20F39),
    ),
    AppColors(
        "onelight", "One Light", dark = false, background = c(0xFAFAFA), surface = c(0xEAEAEB), text = c(0x383A42),
        primary = c(0xA626A4), secondary = c(0x50A14F), speaker = c(0xC18401), headphones = c(0x4078F2), error = c(0xE45649),
    ),
)

enum class Appearance(@StringRes val title: Int) {
    SYSTEM(R.string.theme_automatic),
    LIGHT(R.string.theme_light),
    DARK(R.string.theme_dark),
}

class ThemeSettings(private val prefs: SharedPreferences) {
    var appearance by mutableStateOf(Appearance.entries.firstOrNull { it.name == prefs.getString("appearance", null) } ?: Appearance.SYSTEM)
        private set
    var light by mutableStateOf(LIGHT_THEMES.firstOrNull { it.id == prefs.getString("light", null) } ?: LIGHT_THEMES.first())
        private set
    var dark by mutableStateOf(DARK_THEMES.firstOrNull { it.id == prefs.getString("dark", null) } ?: DARK_THEMES.first())
        private set

    fun choose(chosen: Appearance) {
        appearance = chosen
        prefs.edit { putString("appearance", chosen.name) }
    }

    fun choose(theme: AppColors) {
        if (theme.dark) dark = theme else light = theme
        prefs.edit { putString(if (theme.dark) "dark" else "light", theme.id) }
    }
}
