package com.vknxworks.tubectrl

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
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
        NotifierJob.ensureChannel(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                AppLock.onForeground(container.vault.enabled, container.settings.settings.value.lockTimeout.millis)
            }

            override fun onStop(owner: LifecycleOwner) {
                AppLock.onBackground(container.vault.enabled, container.settings.settings.value.lockTimeout.millis)
                container.library.flush()
                // Without Background playback, leaving TubeCtrl pauses (as YouTube without Premium does).
                if (!inPictureInPicture) container.player.pauseForBackground()
                NotifierJob.sync(this@TubeCtrlApp)
            }
        })
    }
}
