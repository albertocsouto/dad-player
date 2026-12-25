package com.dadplayer.playback

import android.app.Notification
import android.app.Service
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ServiceInfo
import android.os.IBinder
import com.dadplayer.R
import com.dadplayer.app

/**
 * Keeps the app in the foreground while the speaker's player is playing, and [PlaybackService] alive meanwhile. See there why each
 * player needs its own service.
 */
class SpeakerForegroundService : Service() {
    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder) = Unit

        override fun onServiceDisconnected(name: ComponentName) = Unit
    }

    override fun onCreate() {
        super.onCreate()
        running = this
        val keepAlive = Intent(this, PlaybackService::class.java).setAction(PlaybackService.ACTION_KEEP_ALIVE)
        bindService(keepAlive, connection, BIND_AUTO_CREATE)
    }

    /** Always shows a notification, even an empty one, because Android closes the app if a service started this way doesn't. */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = PlaybackService.running?.notification(app.decks.speaker)
            ?: Notification.Builder(this, PlaybackService.CHANNEL).setSmallIcon(R.drawable.ic_speaker).build()
        startForeground(PlaybackService.SPEAKER_NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onDestroy() {
        running = null
        unbindService(connection)
        super.onDestroy()
    }

    companion object {
        private var running: SpeakerForegroundService? = null

        fun stop() {
            running?.stopForeground(STOP_FOREGROUND_DETACH)
            running?.stopSelf()
        }
    }
}
