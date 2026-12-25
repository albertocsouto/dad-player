package com.dadplayer.backup

import com.dadplayer.library.Library
import com.dadplayer.playback.Decks
import com.dadplayer.podcasts.PodcastCountry
import com.dadplayer.podcasts.hasPodcasts
import com.dadplayer.ui.design.DARK_THEMES
import com.dadplayer.ui.design.LIGHT_THEMES
import com.dadplayer.ui.design.ThemeSettings

private val SPEEDS_ALLOWED = 0.5f..3f

/** Gathers the settings from the components that own them, and gives them back. */
class AppSettings(
    private val themes: ThemeSettings,
    private val country: PodcastCountry,
    private val library: Library,
    private val decks: Decks,
) {
    fun read() = Settings(
        appearance = themes.appearance,
        lightTheme = themes.light.id,
        darkTheme = themes.dark.id,
        podcastCountry = country.chosen,
        speakerLimit = decks.volumes.limit,
        speeds = decks.all.associate { it.id to it.speed },
        kidsFolders = library.kidsFolders.value,
    )

    /** Kids' folders are added to the current ones, because the music isn't the same in every phone. */
    fun restore(settings: Settings) {
        themes.choose(settings.appearance)
        LIGHT_THEMES.firstOrNull { it.id == settings.lightTheme }?.let(themes::choose)
        DARK_THEMES.firstOrNull { it.id == settings.darkTheme }?.let(themes::choose)
        country.choose(settings.podcastCountry?.takeIf(::hasPodcasts))
        decks.volumes.changeLimit(settings.speakerLimit)
        decks.all.forEach { deck -> settings.speeds[deck.id]?.let { decks.changeSpeed(deck, it.coerceIn(SPEEDS_ALLOWED)) } }
        settings.kidsFolders.forEach { library.markKids(it, kids = true) }
    }
}
