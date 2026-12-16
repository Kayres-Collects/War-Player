package com.warplayer.app.player

import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.warplayer.app.WarPlayerApp

class PlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as WarPlayerApp
        mediaSession = MediaSession.Builder(this, app.playerController.exoPlayer).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        super.onDestroy()
    }
}
