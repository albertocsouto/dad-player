package com.dadplayer

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.os.IBinder
import android.view.KeyEvent
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.lifecycleScope
import com.dadplayer.playback.Deck
import com.dadplayer.playback.PlaybackService
import com.dadplayer.ui.AppViewModel
import com.dadplayer.ui.DadPlayerApp
import com.dadplayer.ui.HomeTab
import com.dadplayer.ui.Screen
import com.dadplayer.ui.design.AppTheme
import com.dadplayer.ui.design.LocalDark
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class MainActivity : ComponentActivity() {
    /** Bound while on screen, so the service is already running when playback has to move to the foreground. */
    private val service = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) = Unit
        override fun onServiceDisconnected(name: ComponentName) = Unit
    }
    private val ui: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        volumeControlStream = AudioManager.STREAM_MUSIC
        if (savedInstanceState == null) keepSplashUntilHomeIsReady()
        setContent {
            AppTheme(app.themes) {
                MatchSystemBarsToTheme()
                DadPlayerApp(ui)
            }
        }
    }

    private fun keepSplashUntilHomeIsReady() {
        var isReady = false
        lifecycleScope.launch {
            withTimeoutOrNull(MAX_SPLASH_MS) {
                app.library.index.filterNotNull().first()
                if (ui.home.tab == HomeTab.PODCASTS) {
                    app.podcasts.podcasts.filterNotNull().first()
                    app.podcasts.started.filterNotNull().first()
                }
            }
            isReady = true
        }
        val content = findViewById<View>(android.R.id.content)
        content.viewTreeObserver.addOnPreDrawListener(
            object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (isReady) content.viewTreeObserver.removeOnPreDrawListener(this)
                    return isReady
                }
            },
        )
    }

    @Composable
    private fun MatchSystemBarsToTheme() {
        val dark = LocalDark.current
        LaunchedEffect(dark) {
            enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                navigationBarStyle = SystemBarStyle.auto(LIGHT_SCRIM, DARK_SCRIM) { dark },
            )
        }
    }

    /** With a player on screen and headphones connected, the volume keys change that player's volume. */
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val isVolumeKey = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN
        val deck = if (isVolumeKey) deckForVolumeKeys() else null
        if (deck == null) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN) app.decks.volumes.step(deck, up = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP)
        return true
    }

    private fun deckForVolumeKeys(): Deck? =
        (ui.nav.top as? Screen.Player)?.let { app.decks.byId(it.deckId) }?.takeIf { app.decks.volumes.areSeparate && !it.blocked }

    override fun onStart() {
        super.onStart()
        bindService(Intent(this, PlaybackService::class.java).setAction(PlaybackService.ACTION_KEEP_ALIVE), service, BIND_AUTO_CREATE)
    }

    override fun onStop() {
        unbindService(service)
        app.decks.save()
        super.onStop()
    }
}

private const val MAX_SPLASH_MS = 2_000L
private val LIGHT_SCRIM = Color.argb(0xE6, 0xFF, 0xFF, 0xFF)
private val DARK_SCRIM = Color.argb(0x80, 0x1B, 0x1B, 0x1B)
