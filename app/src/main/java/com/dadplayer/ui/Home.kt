@file:OptIn(ExperimentalMaterial3Api::class)

package com.dadplayer.ui

import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.edit
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.library.Album
import com.dadplayer.library.Index
import com.dadplayer.library.Ordering
import com.dadplayer.ui.design.Action
import com.dadplayer.ui.design.AppTabs
import com.dadplayer.ui.design.ChipBar
import com.dadplayer.ui.design.EmptyState
import com.dadplayer.ui.design.FadeThrough
import com.dadplayer.ui.design.LoadingPage
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.marginsToButton

enum class HomeTab(@StringRes val title: Int) {
    MUSIC(R.string.tab_music),
    KIDS(R.string.tab_kids),
    PODCASTS(R.string.tab_podcasts),
    LISTS(R.string.tab_lists),
}

enum class MusicView(@StringRes val title: Int) {
    ALBUMS(R.string.albums),
    ARTISTS(R.string.artists),
    GENRES(R.string.genres),
    SONGS(R.string.songs),
    FOLDERS(R.string.folders),
}

/** The current tab and how each view is sorted, saved between sessions. */
class HomeState(private val prefs: SharedPreferences) {
    val albumSort = SortState(prefs, "albums")
    val songSort = SortState(prefs, "songs")
    val albumView = AlbumView(prefs)

    var tab by mutableStateOf(HomeTab.entries.firstOrNull { it.name == prefs.getString("tab", null) } ?: HomeTab.MUSIC)
        private set
    var music by mutableStateOf(MusicView.entries.firstOrNull { it.name == prefs.getString("music", null) } ?: MusicView.ALBUMS)
        private set

    fun choose(choice: HomeTab) {
        tab = choice
        prefs.edit { putString("tab", choice.name) }
    }

    fun choose(choice: MusicView) {
        music = choice
        prefs.edit { putString("music", choice.name) }
    }
}

@Composable
fun Home(index: Index, state: HomeState, onAddAddress: () -> Unit) {
    val pager = rememberPagerState(initialPage = state.tab.ordinal) { HomeTab.entries.size }
    LaunchedEffect(pager.targetPage) { state.choose(HomeTab.entries[pager.targetPage]) }
    Column(Modifier.fillMaxSize()) {
        AppTabs(HomeTab.entries, pager) { stringResource(it.title) }
        HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
            when (HomeTab.entries[page]) {
                HomeTab.MUSIC -> MusicTab(index, state)
                HomeTab.KIDS -> KidsTab(index, state)
                HomeTab.PODCASTS -> PodcastsTab(onAddAddress)
                HomeTab.LISTS -> PlaylistsTab()
            }
        }
    }
}

@Composable
private fun MusicTab(index: Index, state: HomeState) = WithMusic(index) {
    val order = when (state.music) {
        MusicView.ALBUMS -> state.albumSort
        MusicView.SONGS -> state.songSort
        else -> null
    }
    Column(Modifier.fillMaxSize()) {
        ChipBar(MusicView.entries, state.music, state::choose, { stringResource(it.title) }) {
            order?.let { OrderMenu(it, state.albumView.takeIf { state.music == MusicView.ALBUMS }) }
        }
        FadeThrough(state.music) { view ->
            when (view) {
                MusicView.ALBUMS -> AlbumsInOrder(index.albums, state)
                MusicView.ARTISTS -> ArtistList(index.artists)
                MusicView.GENRES -> GenreList(index.genres)
                MusicView.SONGS -> SongList(index.songs, state.songSort.order)
                MusicView.FOLDERS -> FolderList(index.folders)
            }
        }
    }
}

@Composable
private fun AlbumsInOrder(albums: List<Album>, state: HomeState) =
    FadeThrough(state.albumSort.order to state.albumView.list) { (order, asList) ->
        Albums(remember(albums, order) { Ordering.sortAlbums(albums, order.sort, order.reversed) }, asList)
    }

@Composable
private fun KidsTab(index: Index, state: HomeState) = WithMusic(index) {
    val nav = LocalNav.current
    val folders by LocalContext.current.app.library.kidsFolders.collectAsStateWithLifecycle()
    when {
        folders.isEmpty() -> EmptyState(
            Icons.Rounded.ChildCare,
            stringResource(R.string.kids_music_title),
            stringResource(R.string.kids_music_text),
            Action(stringResource(R.string.mark_folders)) { nav.go(Screen.MusicFolders) },
        )

        index.kidsSongs.isEmpty() -> EmptyState(
            Icons.Rounded.ChildCare,
            stringResource(R.string.kids_music_empty_title),
            stringResource(R.string.kids_music_empty_text),
            Action(stringResource(R.string.see_folders)) { nav.go(Screen.MusicFolders) },
        )

        else -> Column(Modifier.fillMaxSize()) {
            Row(Modifier.marginsToButton(vertical = Space.small), verticalAlignment = Alignment.CenterVertically) {
                PlayButtons(index.kidsSongs, Modifier.weight(1f))
                OrderMenu(state.albumSort, state.albumView)
            }
            AlbumsInOrder(index.kidsAlbums, state)
        }
    }
}

/** Shows [content], or how to add music if there is none. */
@Composable
private fun WithMusic(index: Index, content: @Composable () -> Unit) {
    val library = LocalContext.current.app.library
    val nav = LocalNav.current
    val folders by library.folders.collectAsStateWithLifecycle()
    val scanning by library.scanning.collectAsStateWithLifecycle()
    val pick = rememberFolderPicker()
    when {
        folders.isEmpty() -> EmptyState(
            Icons.Rounded.FolderOpen,
            stringResource(R.string.choose_music_title),
            stringResource(R.string.choose_music_text),
            Action(stringResource(R.string.choose_folder), pick),
        )

        index.songs.isEmpty() && scanning -> LoadingPage(stringResource(R.string.looking_for_music))

        index.songs.isEmpty() -> EmptyState(
            Icons.Rounded.MusicOff,
            stringResource(R.string.no_music_title),
            stringResource(R.string.no_music_text),
            Action(stringResource(R.string.see_folders)) { nav.go(Screen.MusicFolders) },
        )

        else -> content()
    }
}
