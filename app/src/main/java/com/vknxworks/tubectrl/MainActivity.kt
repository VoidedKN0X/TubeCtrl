package com.vknxworks.tubectrl

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.ui.lock.AppLockGate
import com.vknxworks.tubectrl.ui.lock.GuardWindow
import com.vknxworks.tubectrl.ui.lock.AppLock
import com.vknxworks.tubectrl.ui.lock.lockCovering
import com.vknxworks.tubectrl.data.yt.Links
import com.vknxworks.tubectrl.player.Mode
import com.vknxworks.tubectrl.ui.nav.AppRoot
import com.vknxworks.tubectrl.ui.nav.OpenRequests
import com.vknxworks.tubectrl.ui.theme.TubeCtrlTheme
import com.vknxworks.tubectrl.ui.watch.PlayerSurface
import android.app.PictureInPictureParams
import android.content.res.Configuration
import android.util.Rational
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_SHOW_PLAYER = "com.vknxworks.tubectrl.SHOW_PLAYER"
        private const val KEY_HANDLED = "handled_intents"
    }

    override fun onResume() {
        super.onResume()
        // The lock's time-away check (side trips such as a file picker end here).
        val c = container
        AppLock.onMainScreenShown(c.vault.enabled, c.settings.settings.value.lockTimeout.millis)
    }

    /**
     * The intents already taken, kept across process death: Android brings back a task whose process was killed
     * with the intent that reopened it (a link tapped in another app) as the activity's own, so that link must
     * open, while an intent already taken, handed back again after a restart, must not open twice.
     */
    private var handled: List<String> = emptyList()

    private fun intentKey(i: Intent): String =
        listOf(i.action, i.dataString, i.type, i.getStringExtra(Intent.EXTRA_TEXT)).joinToString("|")

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putStringArrayList(KEY_HANDLED, ArrayList(handled))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeLink(intent)
    }

    /**
     * A YouTube link another app handed over (a tap on a youtube.com, youtu.be or vnd.youtube: link, Share), or the
     * notification asking for the player.
     */
    private fun takeLink(intent: Intent?) {
        intent?.let { handled = (handled - intentKey(it) + intentKey(it)).takeLast(10) }
        val text = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            ACTION_SHOW_PLAYER -> {
                intent?.action = null
                OpenRequests.showPlayer.value = true
                return
            }
            else -> null
        } ?: return
        // Once only, also after the activity is recreated.
        intent?.action = null
        // Shared text may have words around the link.
        val target = Links.parse(text) ?: Regex("""https?://\S+""").findAll(text).firstNotNullOfOrNull { Links.parse(it.value) }
        if (target != null) OpenRequests.pending.value = target
    }

    /** Picture-in-picture when you leave TubeCtrl while a video plays on the watch page (and the setting is on). */
    private fun pipParams(): PictureInPictureParams? {
        val c = container
        val st = c.player.state.value
        val on = c.settings.settings.value.pictureInPicture && st.video != null && st.mode == Mode.Video && st.expanded && st.playing && !st.audioOnly
        val w = st.videoWidth.coerceAtLeast(1)
        val h = st.videoHeight.coerceAtLeast(1)
        val ratio = Rational(w, h).let { r -> if (r.toFloat() > 2.39f) Rational(239, 100) else if (r.toFloat() < 0.42f) Rational(42, 100) else r }
        return runCatching { PictureInPictureParams.Builder().setAspectRatio(ratio).setAutoEnterEnabled(on).setSeamlessResizeEnabled(true).build() }.getOrNull()
    }

    /** Older launchers and the Home key: enter picture-in-picture here when auto-enter didn't. */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        val p = pipParams() ?: return
        if (p.isAutoEnterEnabled && !isInPictureInPictureMode) runCatching { enterPictureInPictureMode(p) }
    }

    private fun updatePip() {
        pipParams()?.let { runCatching { setPictureInPictureParams(it) } }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip = isInPictureInPictureMode
        (application as TubeCtrlApp).inPictureInPicture = isInPictureInPictureMode
        // Closing the small window stops playback (like leaving TubeCtrl without Background playback).
        if (!isInPictureInPictureMode && lifecycle.currentState == androidx.lifecycle.Lifecycle.State.CREATED) container.player.pauseForBackground()
    }

    /** Closed (swiped away from the recent apps): the next time, Shorts starts with a new list. */
    override fun onDestroy() {
        super.onDestroy()
        if (!isChangingConfigurations) container.shorts.forget()
    }

    private var inPip by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handled = savedInstanceState?.getStringArrayList(KEY_HANDLED).orEmpty()
        if (savedInstanceState == null || intent.action != null && intentKey(intent) !in handled) takeLink(intent)
        enableEdgeToEdge()
        val c = container
        // Hidden from screenshots until the saved settings say otherwise, and no frame drawn before they're in.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val firstFrame = FirstFrameGate(this)
        setContent {
            // Follows the phone's dark theme setting. Status and navigation bars take the background colour,
            // with light icons in dark and dark icons in light.
            val dark = isSystemInDarkTheme()
            DisposableEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT) else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
                onDispose { }
            }
            // Read before the settings: once this is true, the settings read below are the saved ones.
            val loaded by c.settings.loaded.collectAsStateWithLifecycle()
            val settings by c.settings.settings.collectAsStateWithLifecycle()
            SideEffect { if (loaded) firstFrame.ready = true }
            // "Hide in screenshots": FLAG_SECURE (also blanks the Recents preview). Always on, whatever the
            // switch says, while the lock screen or a PIN screen shows.
            val secure = !loaded || settings.hideScreenshots || lockCovering(c.vault) || com.vknxworks.tubectrl.ui.lock.SecretScreens.showing > 0
            // "Hide in recent apps": a blank Recents card; screenshots still work. Always with the app lock on,
            // so Recents never shows what's behind the lock.
            val blankRecents = settings.hideRecents || c.vault.enabled
            // No overlays over the lock and PIN screens, and their content hidden from accessibility misuse.
            GuardWindow(lockCovering(c.vault), sensitive = true)
            LaunchedEffect(secure, blankRecents) {
                if (secure) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                setRecentsScreenshotEnabled(!blankRecents)
            }
            // Kept up to date, so Android 12+ can slide a playing video into picture-in-picture by itself when you
            // swipe home (auto-enter), instead of only after the Home key's leave hint.
            val pst by c.player.state.collectAsStateWithLifecycle()
            LaunchedEffect(pst.playing, pst.expanded, pst.mode, pst.video, pst.audioOnly, pst.videoWidth, pst.videoHeight, settings.pictureInPicture) {
                updatePip()
            }
            TubeCtrlTheme(dark) {
                // Nothing of the app is shown while the app lock is locked.
                AppLockGate {
                    AppRoot()
                    // Not over a PIN page: starting over turns "Hide in screenshots" off.
                    com.vknxworks.tubectrl.ui.components.NotSavedNotice(c.settings.notSaved)
                    if (com.vknxworks.tubectrl.ui.lock.AppLock.request == null) com.vknxworks.tubectrl.ui.components.SettingsNotice(c.settings.file)
                }
            }
        }
    }
}

/** The Ctrl / Signal backgrounds behind the status and navigation bars: dark #08080A, light #F5F5F1. */
private val DARK_BAR = android.graphics.Color.rgb(8, 8, 10)
private val LIGHT_BAR = android.graphics.Color.rgb(245, 245, 241)

/**
 * Holds back the window's first frame until the saved settings have been applied to what is drawn, so the
 * app doesn't flash its default settings first. The system's start screen stays up for those few
 * milliseconds; after [MAX_WAIT_MS] the frame is drawn regardless.
 */
internal class FirstFrameGate(activity: ComponentActivity) {
    /** Set once a composition has run with the saved settings. */
    @Volatile
    var ready = false

    init {
        val content: View = activity.findViewById(android.R.id.content)
        val started = SystemClock.uptimeMillis()
        content.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (!ready && SystemClock.uptimeMillis() - started < MAX_WAIT_MS) return false
                content.viewTreeObserver.removeOnPreDrawListener(this)
                return true
            }
        })
    }

    private companion object {
        const val MAX_WAIT_MS = 500L
    }
}
