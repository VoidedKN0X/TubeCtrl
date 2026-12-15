package com.vknxworks.tubectrl.ui.common

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.ext.DeArrow
import com.vknxworks.tubectrl.data.yt.Item
import com.vknxworks.tubectrl.data.yt.Page
import com.vknxworks.tubectrl.data.yt.Video
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
 * An endless list: the first page, then the next one whenever the list nears its end (every list in TubeCtrl).
 * Errors show with "Try again" instead of the list.
 */
class PagedState(private val ctx: Context, private val scope: CoroutineScope, private val first: () -> Page, private val more: ((String) -> Page)?) {
    var items by mutableStateOf<List<Item>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loaded by mutableStateOf(false)
        private set
    private var token: String? = null

    val canLoadMore get() = token != null && more != null && !loading && error == null

    fun refresh() {
        token = null
        loading = true
        error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching(first) }
            r.onSuccess { p ->
                items = p.items
                token = p.continuation
                DeArrowState.fetch(ctx, scope, p.videos())
            }.onFailure { error = humanize(ctx, it) }
            loading = false
            loaded = true
        }
    }

    fun loadMore() {
        val t = token ?: return
        val m = more ?: return
        if (loading) return
        loading = true
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { m(t) } }
            r.onSuccess { p ->
                val seen = items.map { it.id }.toHashSet()
                items = items + p.items.filter { seen.add(it.id) }
                token = p.continuation.takeIf { it != t && p.items.isNotEmpty() }
                DeArrowState.fetch(ctx, scope, p.videos())
            }.onFailure { token = null }
            loading = false
        }
    }
}

@Composable
fun rememberPaged(vararg keys: Any?, more: ((String) -> Page)? = null, first: () -> Page): PagedState {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state = remember(*keys) { PagedState(ctx, scope, first, more) }
    LaunchedEffect(state) { if (!state.loaded) state.refresh() }
    return state
}
