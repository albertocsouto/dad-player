package com.dadplayer.backup

import com.dadplayer.podcasts.PodcastLibrary
import com.dadplayer.ui.design.Appearance
import kotlinx.serialization.Serializable

/**
 * The contents of a backup file. Its names and those of [PodcastLibrary] are the file format, so changing one leaves older
 * backups without that data.
 */
@Serializable
data class Backup(val library: PodcastLibrary, val settings: Settings = Settings())

/** What the user has chosen. Something missing in a backup counts as never changed. */
@Serializable
data class Settings(
    val appearance: Appearance = Appearance.SYSTEM,
    val lightTheme: String = "",
    val darkTheme: String = "",
    val podcastCountry: String? = null,
    val speakerLimit: Float = 1f,
    val speeds: Map<String, Float> = emptyMap(),
    val kidsFolders: Set<String> = emptySet(),
)
