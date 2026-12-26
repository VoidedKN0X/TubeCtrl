package com.vknxworks.tubectrl.work

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.vknxworks.tubectrl.MainActivity
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.yt.Feed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * New-video notifications for the channels you rang the bell for: every 30 minutes (when there is a network)
 * their RSS feeds are checked and each new upload becomes a notification (tap it to watch). Android's counterpart
 * of TubeCtrl for Linux's background check: a scheduled job, only there while a bell is on and "Run in the
 * background" is on, and kept over restarts of the phone.
 */
class NotifierJob : JobService() {
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        job = CoroutineScope(Dispatchers.IO).launch {
            runCatching { check(applicationContext) }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        job?.cancel()
        return true
    }

    companion object {
        private const val JOB_ID = 4201
        const val CHANNEL = "new_videos"
        private val json = Json { ignoreUnknownKeys = true }

        /**
         * Schedules the check while a bell is on (and background work is allowed), cancels it otherwise. While the settings
         * or the library aren't read yet, or can't be, "no bell" may be wrong: a check that is there stays.
         */
        fun sync(context: Context) {
            val c = context.container
            val wanted = c.settings.settings.value.runInBackground && c.library.library.value.subscriptions.any { it.notify }
            val js = context.getSystemService(JobScheduler::class.java)
            if (!wanted) {
                val known = c.settings.saved.value != null && c.library.loaded.value && !c.library.unreadable.value
                if (known) js.cancel(JOB_ID)
                return
            }
            if (js.getPendingJob(JOB_ID) != null) return
            val persisted = context.checkSelfPermission(Manifest.permission.RECEIVE_BOOT_COMPLETED) == PackageManager.PERMISSION_GRANTED
            js.schedule(
                JobInfo.Builder(JOB_ID, ComponentName(context, NotifierJob::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(30 * 60_000L)
                    .setPersisted(persisted)
                    .build(),
            )
        }

        fun ensureChannel(context: Context) {
            val nm = context.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.notif_channel_new), NotificationManager.IMPORTANCE_DEFAULT))
        }

        private suspend fun check(context: Context) {
            val c = context.container
            c.library.loaded.first { it }
            c.settings.loaded.first { it }
            if (!c.settings.settings.value.runInBackground) return
            val subs = c.library.library.value.subscriptions.filter { it.notify }
            if (subs.isEmpty()) return
            val ser = MapSerializer(String.serializer(), Long.serializer())
            val seen = runCatching { c.notified.read().text?.let { json.decodeFromString(ser, it) } }.getOrNull()?.toMutableMap() ?: mutableMapOf()
            ensureChannel(context)
            val nm = context.getSystemService(NotificationManager::class.java)
            val allowed = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            val found = mutableListOf<Pair<String, Notification>>()
            for (s in subs) {
                val videos = runCatching { Feed.channel(s.id) }.getOrNull() ?: continue
                val newest = videos.mapNotNull { it.publishedAt }.maxOrNull() ?: 0
                val since = seen[s.id]
                if (since != null && allowed) {
                    for (v in videos.filter { (it.publishedAt ?: 0) > since }.take(3)) {
                        val open = PendingIntent.getActivity(
                            context, v.id.hashCode(),
                            Intent(Intent.ACTION_VIEW, Uri.parse(v.watchUrl()), context, MainActivity::class.java),
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        )
                        val n = NotificationCompat.Builder(context, CHANNEL)
                            .setSmallIcon(R.drawable.ic_notification)
                            .setContentTitle(v.channel.ifEmpty { s.name })
                            .setContentText(v.title)
                            .setContentIntent(open)
                            .setAutoCancel(true)
                            .build()
                        found += "new-${v.id}" to n
                    }
                }
                if (newest > 0) seen[s.id] = maxOf(newest, since ?: 0)
            }
            seen.keys.retainAll(subs.mapTo(HashSet()) { it.id })
            // Told only once it is written down: otherwise the same videos would come again at every check.
            if (c.notified.write(json.encodeToString(ser, seen), must = false)) for ((tag, n) in found) nm.notify(tag, 1, n)
        }
    }
}
