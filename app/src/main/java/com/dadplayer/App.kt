package com.dadplayer

import android.app.Application
import android.content.Context
import androidx.room.Room
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.request.crossfade
import com.dadplayer.backup.AppSettings
import com.dadplayer.backup.Backups
import com.dadplayer.library.CoverFetcher
import com.dadplayer.library.CoverKeyer
import com.dadplayer.library.Db
import com.dadplayer.library.Library
import com.dadplayer.library.PlaylistFiles
import com.dadplayer.library.Playlists
import com.dadplayer.playback.Decks
import com.dadplayer.playback.PlaybackLog
import com.dadplayer.podcasts.PodcastCountry
import com.dadplayer.podcasts.PodcastDb
import com.dadplayer.podcasts.Podcasts
import com.dadplayer.podcasts.isEpisode
import com.dadplayer.ui.design.ThemeSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

private const val LOGGED_STACK_LINES = 12

/** Owns everything that lives as long as the process. Built lazily: a headphone button may start it without a screen. */
class App :
    Application(),
    SingletonImageLoader.Factory {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val db by lazy { Room.databaseBuilder(this, Db::class.java, "library.db").build() }
    val library by lazy { Library(this, db, scope) }
    val playlists by lazy { Playlists(db, scope) }
    val playlistFiles by lazy { PlaylistFiles(this) }
    val podcastDb by lazy { Room.databaseBuilder(this, PodcastDb::class.java, "podcasts.db").build() }
    val podcasts by lazy { Podcasts(this, podcastDb, library, scope) }
    val podcastCountry by lazy { PodcastCountry(getSharedPreferences("podcasts", MODE_PRIVATE)) }
    val decks by lazy { Decks(this, db, scope, podcasts).also(::dropMissingTracksFromQueues) }
    val themes by lazy { ThemeSettings(getSharedPreferences("ui", MODE_PRIVATE)) }
    val backups by lazy { Backups(this, podcasts, AppSettings(themes, podcastCountry, library, decks), scope) }

    override fun onCreate() {
        super.onCreate()
        PlaybackLog.open(this)
        logCrashes()
        scope.launch(Dispatchers.IO) { PlaybackLog.logStart(this@App) }
    }

    private fun logCrashes() {
        val systemHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            val stack = error.stackTraceToString().lines().take(LOGGED_STACK_LINES).joinToString(" ⏎ ") { it.trim() }
            PlaybackLog.addNow("ERROR, the app closes: $stack")
            systemHandler?.uncaughtException(thread, error)
        }
    }

    private fun dropMissingTracksFromQueues(decks: Decks) {
        scope.launch {
            library.index.filterNotNull().collect { index ->
                decks.all.forEach { deck -> deck.retain { id -> isEpisode(id) || index.track(id) != null } }
            }
        }
    }

    override fun newImageLoader(context: PlatformContext) = ImageLoader.Builder(context)
        .components {
            add(CoverFetcher.Factory(this@App))
            add(CoverKeyer())
        }
        .crossfade(true)
        .build()
}

val Context.app get() = applicationContext as App
