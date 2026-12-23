package com.vknxworks.tubectrl.ui.shorts

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.vknxworks.tubectrl.AppContainer
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.data.yt.ShortsApi
import com.vknxworks.tubectrl.data.yt.ShortsFeed
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.common.humanize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The Shorts tab's list and your place in it, kept in memory while TubeCtrl is open: a look at another tab or app
 * finds both as they were. Away for [ShortsFeed.AWAY_MS], or TubeCtrl closed: a new list. All on the main thread;
 * nothing is asked unless the page is on screen.
 */
class ShortsModel(private val ctx: Context, private val c: AppContainer) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    var ids by mutableStateOf<List<String>>(emptyList())
        private set

    /** The Short you're at. */
    var page = 0
        private set

    /** Counts the lists: the pager goes to [page] when it changes. */
    var version by mutableIntStateOf(0)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** Pulled down: the old list plays on until the new one is there. */
    var refreshing by mutableStateOf(false)
        private set

    /** The old list is out of date: neither shown nor played while the new one is asked. */
    var replacing by mutableStateOf(false)
        private set
    private var next: String? = null
    private var visitor: String? = null
    private var first: Job? = null
    private var more: Job? = null

    /** When the page was last on screen (the phone's running time); 0 while it is, or when it never was. */
    private var leftAt = 0L
    private var closed = false
    private var who: String? = null

    /** The page is on screen from now on. Whether the list is out of date (away long enough, closed, another account). */
    private fun arrive(): Boolean {
        val now = c.account.account.value?.kind?.toString()
        val stale = closed || who != now || ShortsFeed.stale(leftAt, SystemClock.elapsedRealtime())
        who = now
        closed = false
        leftAt = 0
        return stale
    }

    /** The page is on screen. */
    fun enter() {
        val stale = arrive()
        if (first?.isActive == true) return
        if (ids.isEmpty()) load() else if (stale) load(replace = true)
    }

    fun leave() {
        leftAt = SystemClock.elapsedRealtime()
    }

    /** TubeCtrl was closed. */
    fun forget() {
        closed = true
    }

    /** A Short opened from a list or a link comes first; the rest of the list follows it. */
    fun open(id: String) {
        val rest = if (arrive() || replacing) emptyList() else ids.drop(page + 1)
        ids = listOf(id) + rest.filter { it != id }
        page = 0
        opened = id
        replacing = false
        version++
        if (rest.isEmpty()) {
            next = null
            if (first?.isActive != true) load()
        }
    }

    /** The Short that must stay first when the list it was opened over arrives. */
    private var opened: String? = null

    /** A new list, asked by pulling the first Short down or tapping the open tab there. */
    fun pull() {
        refreshing = true
        if (first?.isActive == true) return
        opened = null
        load()
    }

    /** Try again after an error. */
    fun retry() {
        if (first?.isActive != true) load()
    }

    private fun load(replace: Boolean = false) {
        error = null
        replacing = replace
        more?.cancel()
        more = null
        first = scope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val seen = c.shortsSeen.list()
                    val s = ShortsApi.seedless(ctx.getString(R.string.no_shorts_sent))
                    ShortsFeed.unseen(s, seen) { ShortsApi.more(it, s.visitor) }
                }
            }
            r.onSuccess { s ->
                next = s.next
                visitor = s.visitor
                val keep = opened?.takeIf { ids.firstOrNull() == it }
                if (keep != null) {
                    // It plays already: the list goes on under it.
                    ids = listOf(keep) + s.ids.filter { it != keep }
                } else {
                    ids = s.ids
                    page = 0
                    version++
                }
                opened = null
            }.onFailure {
                if (ids.isEmpty()) error = humanize(ctx, it) else Actions.toast(ctx, R.string.refresh_failed)
            }
            refreshing = false
            replacing = false
        }
    }

    /** The Short at [at] is on screen: remembered as shown, and more are asked near the list's end. */
    fun shown(at: Int) {
        val id = ids.getOrNull(at) ?: return
        page = at
        c.shortsSeen.add(id)
        if (at < ids.size - 3 || first?.isActive == true || more?.isActive == true) return
        val t = next ?: return
        more = scope.launch {
            val v = visitor
            val have = ids.toSet()
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val seen = c.shortsSeen.list()
                    ShortsFeed.unseen(ShortsApi.more(t, v), seen, have) { ShortsApi.more(it, v) }
                }
            }
            r.onSuccess { s ->
                ids = (ids + s.ids).distinct()
                next = s.next
            }
        }
    }
}
