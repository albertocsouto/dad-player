package com.dadplayer.ui

import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.staticCompositionLocalOf
import com.dadplayer.library.Index
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
sealed interface Screen {
    @Serializable
    data object Home : Screen

    @Serializable
    data class AlbumPage(val key: String) : Screen

    @Serializable
    data class ArtistPage(val key: String) : Screen

    @Serializable
    data class GenrePage(val key: String) : Screen

    @Serializable
    data class FolderPage(val path: String) : Screen

    @Serializable
    data class PlaylistPage(val id: Long) : Screen

    @Serializable
    data class PodcastPage(val id: Long) : Screen

    @Serializable
    data object Search : Screen

    @Serializable
    data object FindPodcasts : Screen

    @Serializable
    data object Settings : Screen

    @Serializable
    data object MusicFolders : Screen

    @Serializable
    data object PlaybackLog : Screen

    @Serializable
    data object Countries : Screen

    @Serializable
    data class Player(val deckId: String) : Screen
}

/** The navigation stack. */
class Nav(initial: List<Screen> = listOf(Screen.Home)) {
    val stack = mutableStateListOf<Screen>().apply { addAll(initial) }
    val top get() = stack.last()

    /** The current page, which may be behind the full-screen player. */
    val page get() = stack.last { it !is Screen.Player }

    /** The page that going back would show. Null if it would only close the player. */
    val previousPage get() = if (top is Screen.Player) null else stack.dropLast(1).lastOrNull()

    /** Whether [screen] is below [other] in the stack. True too if [other] has already been removed. */
    fun isBehind(screen: Screen, other: Screen): Boolean {
        val place = stack.indexOf(screen)
        val otherPlace = stack.indexOf(other)
        return place >= 0 && (otherPlace < 0 || place < otherPlace)
    }

    fun go(screen: Screen) {
        if (top != screen) stack.add(screen)
    }

    fun back() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    fun encode(): String = Json.encodeToString<List<Screen>>(stack.toList())

    companion object {
        val Saver = Saver<Nav, String>(save = { it.encode() }, restore = ::decode)

        /** Starts from the home page if the saved stack comes from a version with other pages. */
        fun decode(encoded: String): Nav {
            val screens = runCatching { Json.decodeFromString<List<Screen>>(encoded) }.getOrDefault(emptyList())
            return if (screens.isEmpty()) Nav() else Nav(screens)
        }
    }
}

val LocalNav = staticCompositionLocalOf<Nav> { error("no Nav") }

val LocalIndex = staticCompositionLocalOf { Index(emptyList()) }
