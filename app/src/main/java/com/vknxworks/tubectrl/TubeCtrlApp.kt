package com.vknxworks.tubectrl

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.vknxworks.tubectrl.ui.lock.AppLock
import com.vknxworks.tubectrl.work.NotifierJob

class TubeCtrlApp : Application() {
    lateinit var container: AppContainer
        private set

    /** Picture-in-picture is showing (MainActivity sets it): leaving TubeCtrl then doesn't pause. */
    @Volatile
    var inPictureInPicture = false

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.finishReset()
        NotifierJob.ensureChannel(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                AppLock.onForeground(container.vault.enabled, container.settings.settings.value.lockTimeout.millis)
                // History sync (only when you turned it on): what you watched elsewhere, at most every quarter of an hour.
                container.appScope.launch {
                    container.settings.loaded.first { it }
                    container.library.loaded.first { it }
                    kotlinx.coroutines.delay(800)
                    container.historySync.refresh()
                    // "Fetch videos with my account": the player code is made ready before the first video needs it.
                    if (container.settings.settings.value.accountFetch && container.account.signedIn()) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { com.vknxworks.tubectrl.data.yt.PlayerJs.warmUp() } }
                    }
                }
            }

            override fun onStop(owner: LifecycleOwner) {
                AppLock.onBackground(container.vault.enabled, container.settings.settings.value.lockTimeout.millis)
                container.library.flush()
                container.shortsSeen.flush()
                // Without Background playback, leaving TubeCtrl pauses (as YouTube without Premium does).
                if (!inPictureInPicture) container.player.pauseForBackground()
                NotifierJob.sync(this@TubeCtrlApp)
            }
        })
    }
}
