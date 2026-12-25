package com.dadplayer.ui

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dadplayer.R
import com.dadplayer.app
import com.dadplayer.library.Index
import com.dadplayer.ui.design.Action
import com.dadplayer.ui.design.EmptyState
import com.dadplayer.ui.design.IconAction
import com.dadplayer.ui.design.LoadingPage
import com.dadplayer.ui.design.Motion
import com.dadplayer.ui.design.PageTitle
import com.dadplayer.ui.design.PullDownToClose
import com.dadplayer.ui.design.SearchField
import com.dadplayer.ui.design.Space
import com.dadplayer.ui.design.edges
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun DadPlayerApp(ui: AppViewModel) {
    val app = LocalContext.current.app
    val index by app.library.index.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val playing = remember { Playing(app.decks, app.resources, snackbar, scope) }
    val nav = ui.nav
    val player = nav.top as? Screen.Player
    if (player != null) ui.lastPlayer = player.deckId
    LifecycleResumeEffect(Unit) {
        app.library.rescanIfStale()
        app.podcasts.refreshOwnAudio()
        onPauseOrDispose {}
    }

    val noMusicYet = remember { Index(emptyList()) }
    CompositionLocalProvider(LocalPlaying provides playing, LocalNav provides nav, LocalIndex provides (index ?: noMusicYet)) {
        ReportFailedDownloads()
        ReportFollowed(ui.follower)
        AddressDialog(ui.addressForm)
        HideKeyboardOnLeavingSearch(nav)
        var barHeight by remember { mutableIntStateOf(0) }
        Box(Modifier.fillMaxSize()) {
            Scaffold(
                bottomBar = { MiniPlayers(Modifier.onSizeChanged { barHeight = it.height }) },
                contentWindowInsets = WindowInsets.edges.only(WindowInsetsSides.Horizontal),
            ) { padding ->
                Box(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize()) { Pages(ui, index) }
            }
            AnimatedVisibility(visible = player != null, enter = Motion.up(), exit = Motion.down()) {
                PullDownToClose(onClose = nav::back) {
                    ui.lastPlayer?.let { PlayerScreen(app.decks.byId(it), onClose = nav::back) }
                }
            }
            val aboveMiniPlayers = Modifier.padding(bottom = with(LocalDensity.current) { barHeight.toDp() })
            val aboveScreenEdge = Modifier.navigationBarsPadding().padding(bottom = Space.large)
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).then(if (player != null) aboveScreenEdge else aboveMiniPlayers))
        }
    }
}

private enum class Bar { HOME, SEARCH, FIND_PODCASTS, PLAIN, MUSIC }

private val Screen.bar
    get() = when (this) {
        Screen.Home -> Bar.HOME
        Screen.Search -> Bar.SEARCH
        Screen.FindPodcasts -> Bar.FIND_PODCASTS
        Screen.Settings, Screen.MusicFolders, Screen.PlaybackLog, Screen.Countries -> Bar.PLAIN
        else -> Bar.MUSIC
    }

/** Search pages fade in place, because the keyboard already moves. */
private val Screen.isSearch get() = this == Screen.Search || this == Screen.FindPodcasts

/** Hides the keyboard while the page leaves. Otherwise it would wait until the end of the transition. */
@Composable
private fun HideKeyboardOnLeavingSearch(nav: Nav) {
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(nav.top) { if (nav.top != Screen.Search) keyboard?.hide() }
}

@Composable
private fun TopBar(page: Screen, ui: AppViewModel) {
    TopAppBar(
        title = { BarTitle(page, ui) },
        navigationIcon = {
            if (page != Screen.Home) {
                IconAction(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), onClick = ui.nav::back)
            }
        },
        actions = {
            if (page.bar == Bar.HOME) SearchButton(ui)
            if (page.bar == Bar.HOME || page.bar == Bar.MUSIC) VolumeButton()
            if (page.bar == Bar.HOME) {
                IconAction(Icons.Rounded.Settings, stringResource(R.string.settings)) { ui.nav.go(Screen.Settings) }
            }
        },
    )
}

@Composable
private fun BarTitle(page: Screen, ui: AppViewModel) {
    when (page.bar) {
        Bar.HOME, Bar.MUSIC -> TargetSwitch()

        Bar.SEARCH -> SearchField(ui.musicQuery, stringResource(R.string.search_music_hint), focusOnOpening = true) { ui.musicQuery = it }

        Bar.FIND_PODCASTS -> ui.podcastFinder.let { finder ->
            SearchField(finder.text, stringResource(R.string.find_podcasts), focusOnOpening = false) { finder.text = it }
        }

        Bar.PLAIN -> PageTitle(stringResource(page.plainTitle()))
    }
}

private fun Screen.plainTitle() = when (this) {
    Screen.MusicFolders -> R.string.folders
    Screen.PlaybackLog -> R.string.log
    Screen.Countries -> R.string.country
    else -> R.string.settings
}

@Composable
private fun SearchButton(ui: AppViewModel) {
    val inPodcasts = ui.home.tab == HomeTab.PODCASTS
    IconAction(Icons.Rounded.Search, stringResource(if (inPodcasts) R.string.find_podcasts else R.string.search_music)) {
        ui.nav.go(if (inPodcasts) Screen.FindPodcasts else Screen.Search)
    }
}

@Composable
private fun VolumeButton() {
    var open by remember { mutableStateOf(false) }
    IconAction(Icons.AutoMirrored.Rounded.VolumeUp, stringResource(R.string.volume_both)) { open = true }
    if (open) VolumeSheet { open = false }
}

/**
 * Shows the current page, with its top bar. Each page keeps its state while others are on top of it, and the back gesture
 * previews the previous one.
 */
@Composable
private fun Pages(ui: AppViewModel, index: Index?) {
    val nav = ui.nav
    val scope = rememberCoroutineScope()
    val saved = rememberSaveableStateHolder()
    val shown = remember { SeekableTransitionState(nav.page) }
    val visited = remember { mutableSetOf<Screen>() }
    LaunchedEffect(nav.page) {
        visited += nav.page
        shown.animateTo(nav.page)
        val left = visited - nav.stack.toSet()
        left.forEach { saved.removeState(it.toString()) }
        visited -= left
    }
    PredictiveBackHandler(enabled = nav.previousPage != null) { gesture ->
        val before = nav.previousPage ?: return@PredictiveBackHandler
        try {
            gesture.collect { shown.seekTo(it.progress, before) }
            nav.back()
        } catch (cancelled: CancellationException) {
            scope.launch { shown.animateTo(nav.page) }
            throw cancelled
        }
    }
    val goingIn = Motion.pageTransition(goingBack = false)
    val goingBack = Motion.pageTransition(goingBack = true)
    rememberTransition(shown, label = "page").AnimatedContent(
        transitionSpec = {
            when {
                initialState.isSearch || targetState.isSearch -> Motion.fadeThrough
                nav.isBehind(targetState, initialState) -> goingBack
                else -> goingIn
            }
        },
    ) { page ->
        saved.SaveableStateProvider(page.toString()) {
            Column(Modifier.fillMaxSize()) {
                TopBar(page, ui)
                Box(Modifier.weight(1f)) { if (index == null) LoadingPage() else Page(page, ui, index) }
            }
        }
    }
}

@Composable
private fun Page(page: Screen, ui: AppViewModel, index: Index) {
    when (page) {
        Screen.Home -> Home(index, ui.home, onAddAddress = ui.addressForm::open)

        Screen.Search -> SearchResults(index, ui.musicQuery)

        is Screen.AlbumPage -> index.album(page.key)?.let { AlbumPage(it) } ?: Gone()

        is Screen.ArtistPage -> index.artist(page.key)?.let { ArtistPage(it, ui.home.albumView) } ?: Gone()

        is Screen.GenrePage -> index.genre(page.key)?.let { TracksPage(it.name, stringResource(R.string.genre), it.tracks) } ?: Gone()

        is Screen.FolderPage -> index.folder(page.path)?.let { TracksPage(it.name, it.parent, it.tracks) } ?: Gone()

        is Screen.PlaylistPage -> {
            val lists by LocalContext.current.app.playlists.all.collectAsStateWithLifecycle()
            lists.firstOrNull { it.id == page.id }?.let { PlaylistPage(it) }
        }

        is Screen.PodcastPage -> PodcastPage(page.id)

        Screen.FindPodcasts -> FindPodcasts(ui.podcastFinder, ui.follower, onAddAddress = ui.addressForm::open)

        Screen.Settings -> SettingsPage()

        Screen.MusicFolders -> MusicFoldersPage()

        Screen.PlaybackLog -> PlaybackLogPage()

        Screen.Countries -> CountriesPage()

        is Screen.Player -> Unit
    }
}

@Composable
private fun Gone() {
    val nav = LocalNav.current
    EmptyState(
        Icons.Rounded.LibraryMusic,
        stringResource(R.string.gone_title),
        stringResource(R.string.gone_text),
        Action(stringResource(R.string.go_back), nav::back),
    )
}
