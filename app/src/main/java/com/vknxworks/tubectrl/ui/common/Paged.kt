package com.vknxworks.tubectrl.ui.common

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.ext.DeArrow
import com.vknxworks.tubectrl.data.yt.Item
import com.vknxworks.tubectrl.data.yt.Page
import com.vknxworks.tubectrl.data.yt.Paging
import com.vknxworks.tubectrl.data.yt.Video
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** DeArrow's titles and pictures arrive after the lists: cards read this to show them as they come. */
object DeArrowState {
    var version by mutableIntStateOf(0)

    /** Asks DeArrow for these videos when either DeArrow switch is on. */
    fun fetch(ctx: Context, scope: CoroutineScope, videos: List<Video>) {
        val s = ctx.container.settings.settings.value
        if (!s.dearrowTitles && !s.dearrowThumbnails || videos.isEmpty()) return
        scope.launch {
            withContext(Dispatchers.IO) { runCatching { DeArrow.fetch(videos.map { it.id }) } }
            version++
        }
    }
}

/**
 * An endless list: the first page, then the next one a screen or two before the list's end, for as long as YouTube
 * has more (see [Paging]). It lives with its screen (a ViewModel of the screen's place in the back stack), so going
 * to a channel or a video and back finds the list and its place as they were. Nothing is fetched unless the list is
 * on screen and nears its end.
 */
class PagedState(private val ctx: Context, private val scope: CoroutineScope, private val first: PagedState.() -> Page, private val more: ((String) -> Page)?) {
    /** What the row under the list says. */
    enum class Tail { IDLE, LOADING, END, PAUSED, ERROR }

    var items by mutableStateOf<List<Item>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set

    /** Pulled down: the old list stays until the new one is there. */
    var refreshing by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loaded by mutableStateOf(false)
        private set
    var tail by mutableStateOf(Tail.IDLE)
        private set
    var tailError by mutableStateOf<String?>(null)
        private set

    /** What came with the first page besides the items (a playlist's title, a search's corrected spelling). */
    var extra by mutableStateOf<Any?>(null)

    /** Counts the pages that arrived (the footer asks again when it is still on screen after one). */
    var pages by mutableIntStateOf(0)
        private set

    /** Whether an item will show in this list (Shorts are hidden in some): a page without any is followed by the next. */
    @Volatile
    var usable: (Item) -> Boolean = { true }

    /** False while the screen is not in front: nothing more is fetched then. */
    @Volatile
    var active: () -> Boolean = { true }

    private var token: String? = null
    private var seen = HashSet<String>()
    private var tokens = HashSet<String>()

    /** Counts the lists: a next page that was asked for an older one is dropped. */
    private var generation = 0
    private var job: Job? = null

    val canLoadMore get() = token != null && more != null && !loading && tail == Tail.IDLE

    /** The list again from YouTube, asked by pulling it down. One at a time; a failure leaves the list as it was. */
    fun pull() {
        refreshing = true
        if (!loading) refresh()
    }

    fun refresh() {
        loading = true
        error = null
        job?.cancel()
        job = scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { first() } }
            r.onSuccess { p ->
                generation++
                seen = HashSet()
                tokens = HashSet()
                items = p.items.filter { it.id.isNotEmpty() && seen.add(it.id) }
                token = p.continuation?.takeIf { more != null && tokens.add(it) }
                tail = if (token == null) Tail.END else Tail.IDLE
                pages++
                DeArrowState.fetch(ctx, scope, p.videos())
            }.onFailure {
                // What was there stays, with its place and its next page.
                if (items.isEmpty()) error = humanize(ctx, it) else Actions.toast(ctx, R.string.refresh_failed)
            }
            loading = false
            refreshing = false
            loaded = true
        }
    }

    /** The next page. [asked]: the user tapped "Load more" or "Try again" (else only when the list nears its end). */
    fun loadMore(asked: Boolean = false) {
        val t = token ?: return
        val m = more ?: return
        if (loading || tail == Tail.LOADING || tail == Tail.END) return
        if (!asked && tail != Tail.IDLE) return
        if (!active()) return
        val gen = generation
        tail = Tail.LOADING
        tailError = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { Paging.more(t, seen, tokens, usable, active, m) }
            if (gen != generation) return@launch
            if (r.items.isNotEmpty()) {
                items = items + r.items
                DeArrowState.fetch(ctx, scope, r.items.mapNotNull { (it as? Item.V)?.video })
            }
            token = r.next
            tailError = r.error?.let { humanize(ctx, it) }
            tail = when (r.status) {
                Paging.Status.MORE -> Tail.IDLE
                Paging.Status.END -> Tail.END
                Paging.Status.PAUSED -> Tail.PAUSED
                Paging.Status.ERROR -> Tail.ERROR
            }
            pages++
        }
    }
}

/** Keeps a screen's lists while the screen is in the back stack. */
class PagedHolder : ViewModel() {
    val lists = HashMap<String, PagedState>()
}

@Composable
fun rememberPaged(vararg keys: Any?, more: ((String) -> Page)? = null, first: PagedState.() -> Page): PagedState {
    val ctx = LocalContext.current.applicationContext
    val holder: PagedHolder = viewModel()
    val key = keys.joinToString("\u0001") { it.toString() }
    val state = remember(holder, key) {
        // One list per screen at a time: another key (a new search, another tab of a channel) replaces it.
        holder.lists[key] ?: PagedState(ctx, holder.viewModelScope, first, more).also {
            holder.lists.clear()
            holder.lists[key] = it
        }
    }
    val owner = LocalLifecycleOwner.current
    DisposableEffect(state, owner) {
        state.active = { owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        onDispose { state.active = { false } }
    }
    LaunchedEffect(state) { if (!state.loaded && !state.loading) state.refresh() }
    return state
}
