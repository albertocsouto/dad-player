package com.dadplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NavTest {
    private val album = Screen.AlbumPage("a|june avery|a winter sky")
    private val player = Screen.Player("speaker")

    @Test fun everyScreenSurvivesBeingSaved() {
        val screens = listOf(
            Screen.Home, album, Screen.ArtistPage("june avery"), Screen.GenrePage("indie"), Screen.FolderPage("Music/Rock/"),
            Screen.PlaylistPage(3), Screen.PodcastPage(-5), Screen.Search, Screen.FindPodcasts, Screen.Settings, Screen.MusicFolders,
            Screen.PlaybackLog, player,
        )
        val saved = Nav(screens).encode()
        assertEquals(screens, Nav.decode(saved).stack.toList())
    }

    @Test fun startsFromHomeIfTheSavedPagesAreUnknown() {
        assertEquals(listOf(Screen.Home), Nav.decode("""[{"type":"removed"}]""").stack.toList())
        assertEquals(listOf(Screen.Home), Nav.decode("").stack.toList())
        assertEquals(listOf(Screen.Home), Nav.decode("[]").stack.toList())
    }

    @Test fun homeNeverCloses() {
        val nav = Nav()
        nav.back()
        assertEquals(Screen.Home, nav.top)
    }

    @Test fun thePlayerDoesNotReplaceThePage() {
        val nav = Nav()
        nav.go(album)
        assertEquals(Screen.Home, nav.previousPage)
        nav.go(player)
        assertEquals(album, nav.page)
        assertNull(nav.previousPage)
    }

    @Test fun knowsWhichPageIsBehind() {
        val nav = Nav(listOf(Screen.Home, album))
        assertTrue(nav.isBehind(Screen.Home, album))
        assertFalse(nav.isBehind(album, Screen.Home))
        nav.back()
        assertTrue("a page already closed was in front", nav.isBehind(Screen.Home, album))
    }
}
