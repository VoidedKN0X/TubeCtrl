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

    /**
     * Who may control playback: TubeCtrl itself, the system (notification, lock screen, Bluetooth and headset
     * buttons, which reach the session through the system's own controller) and controllers Android trusts
     * (media-control permission or an enabled notification listener, such as a watch or car companion you set up).
     * Any other app that binds to this exported service gets no session.
     */
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        val s = session ?: return null
        val pkg = controllerInfo.packageName
        val uid = controllerInfo.uid
        val pkgVerified = uid >= 0 && packageManager.getPackagesForUid(uid)?.contains(pkg) == true
        val allowed = uid == android.os.Process.myUid() ||
            controllerInfo.isTrusted ||
            (pkgVerified && isSystemApp(pkg)) ||
            (uid < 0 && pkg == MediaSession.ControllerInfo.LEGACY_CONTROLLER_PACKAGE_NAME &&
                controllerInfo.controllerVersion == MediaSession.ControllerInfo.LEGACY_CONTROLLER_VERSION) ||
            (pkgVerified && (s.isMediaNotificationController(controllerInfo) || s.isAutomotiveController(controllerInfo) || s.isAutoCompanionController(controllerInfo)))
        return if (allowed) s else null
    }

    private fun isSystemApp(pkg: String): Boolean = runCatching {
        val ai = packageManager.getApplicationInfo(pkg, 0)
        ai.flags and (android.content.pm.ApplicationInfo.FLAG_SYSTEM or android.content.pm.ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    }.getOrDefault(false)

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
