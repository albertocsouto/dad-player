@file:OptIn(SavedStateHandleSaveableApi::class)

package com.dadplayer.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.SavedStateHandleSaveableApi
import androidx.lifecycle.viewmodel.compose.saveable
import com.dadplayer.app

/**
 * The state of the interface. What the user would miss, such as the open pages and the searches, survives when Android closes
 * the app in the background.
 *
 * It's the only view model. The rest of the state belongs to the players, the library and the podcasts, which live as long as the
 * process because playback doesn't depend on any screen.
 */
class AppViewModel(app: Application, saved: SavedStateHandle) : AndroidViewModel(app) {
    val home = HomeState(app.getSharedPreferences("ui", Context.MODE_PRIVATE))
    val nav = saved.saveable("nav", saver = Nav.Saver) { Nav() }
    var musicQuery by saved.saveable { mutableStateOf("") }
    val podcastFinder = app.app.podcastCountry.let { country ->
        saved.saveable("podcastFinder", saver = PodcastFinder.saver(country)) { PodcastFinder(country) }
    }
    val addressForm = AddressForm(app.app.podcasts::add, viewModelScope)

    /** Uses the scope of the app, so following a podcast finishes even if the user leaves. */
    val follower = PodcastFollower(app.app.podcasts::add, app.app.scope)

    /** The player shown last, to keep showing it while its screen closes. */
    var lastPlayer by mutableStateOf<String?>(null)
}
