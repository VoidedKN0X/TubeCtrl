package com.vknxworks.tubectrl.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.vknxworks.tubectrl.MainActivity
import com.vknxworks.tubectrl.container

/**
 * The media session: the notification with play, pause, next and previous, the lock screen's controls, headset
 * buttons and Bluetooth. Android's counterpart of TubeCtrl for Linux's MPRIS service. Runs only while something
 * is loaded; with Background playback off, TubeCtrl pauses when you leave it (picture-in-picture excepted), and
 * swiping it away from Recents stops playback.
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        instance = this
        build()
    }

    private fun build() {
        val c = applicationContext.container
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).setAction(MainActivity.ACTION_SHOW_PLAYER).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        session = MediaSession.Builder(this, c.player.sessionPlayer).setSessionActivity(open).build().also { addSession(it) }
    }

    /** The controller made a new engine: the session follows it. */
    private fun rebuild() {
        session?.let {
            removeSession(it)
            it.release()
        }
        build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val c = applicationContext.container
        if (!c.settings.settings.value.backgroundPlayOn || !c.player.player.playWhenReady) {
            c.player.stop()
            stopSelf()
        }
    }

    override fun onDestroy() {
        instance = null
        session?.release()
        session = null
        super.onDestroy()
    }

    companion object {
        private var instance: PlaybackService? = null

        fun start(context: Context) {
            if (instance == null) runCatching { context.startService(Intent(context, PlaybackService::class.java)) }
        }

        fun playerReplaced(@Suppress("UNUSED_PARAMETER") context: Context) {
            instance?.rebuild()
        }
    }
}
