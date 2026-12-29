package com.vknxworks.tubectrl.ui.subs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vknxworks.tubectrl.data.yt.Item
import com.vknxworks.tubectrl.data.yt.Page
import com.vknxworks.tubectrl.ui.common.ListTail
import com.vknxworks.tubectrl.ui.common.NearEnd
import com.vknxworks.tubectrl.ui.common.PagedState
import com.vknxworks.tubectrl.ui.nav.ScrollToTopOnReselect
import com.vknxworks.tubectrl.ui.nav.SubsRoute
import com.vknxworks.tubectrl.ui.common.pagedFooter
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import android.content.Context
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vknxworks.tubectrl.AppContainer
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.library.SubsFeed
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.common.PullDown
import kotlinx.coroutines.Job
import com.vknxworks.tubectrl.data.yt.Channel
import com.vknxworks.tubectrl.data.yt.Me
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.ui.common.DeArrowState
import com.vknxworks.tubectrl.ui.common.NetImage
import com.vknxworks.tubectrl.ui.common.ShortsShelf
import com.vknxworks.tubectrl.ui.common.VideoCard
import com.vknxworks.tubectrl.ui.common.humanize
import com.vknxworks.tubectrl.ui.common.rememberItemActions
import com.vknxworks.tubectrl.ui.components.CtrlSquareButton
import com.vknxworks.tubectrl.ui.components.MessageView
import com.vknxworks.tubectrl.ui.components.TabTitle
import com.vknxworks.tubectrl.ui.components.bottomClearance
import com.vknxworks.tubectrl.ui.nav.LocalNavigator
import com.vknxworks.tubectrl.ui.nav.ManageSubsRoute
import com.vknxworks.tubectrl.ui.nav.SearchRoute
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.ui.theme.Gutter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Subscriptions' list, kept while the tab is in the back stack, so coming back finds it and its place as they were. */
internal class SubsModel : ViewModel() {
    var videos by mutableStateOf<List<Video>?>(null)
        private set
    var channels by mutableStateOf<List<Channel>>(emptyList())
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** Pulled down or Refresh: the old list stays until the new one is there. */
    var refreshing by mutableStateOf(false)
        private set

    /** Signed in: YouTube's own subscriptions feed goes on page after page. */
    var more by mutableStateOf<PagedState?>(null)
        private set
    private var job: Job? = null
    private var loadedFor: Pair<Any?, Int>? = null
    private var loadedAt = 0L

    fun enter(ctx: Context, c: AppContainer) {
        val key = c.account.account.value?.kind to c.library.library.value.subscriptions.size
        if (loadedFor?.first != key.first) {
            videos = null
            channels = emptyList()
            more = null
        }
        if (videos != null && loadedFor == key && SystemClock.elapsedRealtime() - loadedAt < SubsFeed.FRESH_SECS * 1000) return
        if (loadedFor == key && job?.isActive == true) return
        loadedFor = key
        load(ctx, c, force = false)
    }

    /** One at a time: a load that runs already is the answer. */
    fun pull(ctx: Context, c: AppContainer) {
        refreshing = true
        if (job?.isActive != true) load(ctx, c, force = true)
    }

    private fun load(ctx: Context, c: AppContainer, force: Boolean) {
        val app = ctx.applicationContext
        error = null
        job?.cancel()
        job = viewModelScope.launch {
            val own = c.library.library.value.subscriptions
            val signed = c.account.account.value != null
            var token: String? = null
            var list = own.map { Channel(id = it.id, name = it.name, avatar = it.avatar) }
            if (!signed) channels = list
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    if (signed) {
                        list = runCatching { Me.channels() }.getOrDefault(channels)
                        Me.subscriptionsFeed().also { token = it.continuation }.videos()
                    } else c.subsFeed.fetch(own.map { it.id }, force, app.getString(R.string.subs_failed))
                }
            }
            r.onSuccess {
                channels = list
                more = if (signed) PagedState(app, viewModelScope, { Page(emptyList(), token) }, { t -> Me.more(t) }).also { p -> p.refresh() } else null
                videos = it
                loadedAt = SystemClock.elapsedRealtime()
                DeArrowState.fetch(app, viewModelScope, it.take(60))
            }.onFailure { if (videos == null) error = humanize(app, it) else if (refreshing) Actions.toast(app, R.string.refresh_failed) }
            refreshing = false
        }
    }
}

/**
 * Subscriptions: the newest videos of your channels (their RSS feeds, newest first; signed in, your account's feed),
 * the channels in a row on top, All / Videos / Shorts, and Manage (unsubscribe, the bells, import).
 */
@Composable
fun SubsScreen() {
    val ctx = LocalContext.current
    val c = ctx.container
    val nav = LocalNavigator.current
    val lib by c.library.library.collectAsStateWithLifecycle()
    val libLoaded by c.library.loaded.collectAsStateWithLifecycle()
    val account by c.account.account.collectAsStateWithLifecycle()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    val model: SubsModel = viewModel()
    val actions = rememberItemActions()
    val videos = model.videos
    val channels = model.channels
    val error = model.error
    var filter by rememberSaveable { mutableStateOf("all") }
    val more = model.more
    val listState = rememberLazyListState()
    ScrollToTopOnReselect(SubsRoute, listState)
    val owner = LocalLifecycleOwner.current
    DisposableEffect(more, owner) {
        more?.active = { owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        onDispose { more?.active = { false } }
    }

    // Loads when the page first shows, when your channels or your account change, and after half an hour; else only
    // when asked (pulled down, or Refresh).
    LaunchedEffect(libLoaded, account?.kind, lib.subscriptions.size) {
        if (libLoaded) model.enter(ctx, c)
    }

    PullDown(model.refreshing, if (lib.subscriptions.isEmpty() && account == null) null else ({ model.pull(ctx, c) })) { LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            TabTitle(stringResource(R.string.tab_subscriptions), Modifier.statusBarsPadding()) {
                CtrlSquareButton(Icons.Outlined.Refresh, stringResource(R.string.refresh), onClick = { model.pull(ctx, c) })
                CtrlSquareButton(Icons.Outlined.Tune, stringResource(R.string.manage), onClick = { nav.navigate(ManageSubsRoute) })
            }
        }
        if (lib.subscriptions.isEmpty() && account == null && libLoaded) {
            item {
                MessageView(Icons.Outlined.Subscriptions, stringResource(R.string.no_subs), stringResource(R.string.no_subs_body), Modifier.padding(top = 24.dp), actionLabel = stringResource(R.string.find_channels), onAction = { nav.navigate(SearchRoute()) })
            }
            item { Box(Modifier.bottomClearance()) }
            return@LazyColumn
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = Gutter, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                items(channels, key = { it.id }) { ch ->
                    Column(Modifier.width(64.dp).clickable { nav.channel(ch.id) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        NetImage(listOfNotNull(ch.avatar), Modifier.size(56.dp).clip(CircleShape))
                        Text(ch.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, color = CtrlColors.Muted)
                    }
                }
            }
        }
        item {
            LazyRow(contentPadding = PaddingValues(horizontal = Gutter, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("all" to R.string.chip_all, "videos" to R.string.videos, "shorts" to R.string.tab_shorts)) { (k, label) ->
                    FilterChip(selected = filter == k, onClick = { filter = k }, label = { Text(stringResource(label)) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CtrlColors.Accent, selectedLabelColor = CtrlColors.OnAccent))
                }
            }
        }
        val first = videos
        val seenFirst = first?.mapTo(HashSet()) { it.id }
        val list = first?.plus(more?.items.orEmpty().mapNotNull { (it as? Item.V)?.video }.filter { seenFirst?.contains(it.id) != true })
        when {
            list == null && error != null -> item { MessageView(Icons.Outlined.Subscriptions, stringResource(R.string.subs_failed), error, actionLabel = stringResource(R.string.retry), onAction = { model.pull(ctx, c) }) }
            list == null -> item { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CtrlColors.Muted) } }
            else -> {
                val shown = when (filter) {
                    "videos" -> list.filter { !it.short }
                    "shorts" -> list.filter { it.short }
                    else -> list.filter { settings.showShortsInFeeds || !it.short }
                }
                if (shown.isEmpty()) item { MessageView(Icons.Outlined.Subscriptions, stringResource(R.string.no_videos), stringResource(R.string.nothing_new)) }
                val m = more
                m?.usable = { i -> i is Item.V && (if (filter == "shorts") i.video.short else !i.video.short) }
                if (filter == "shorts") {
                    item { ShortsShelf(shown, actions) }
                } else {
                    val normal = shown.filter { !it.short }
                    val shorts = shown.filter { it.short }
                    if (shorts.size >= 2 && filter == "all") item(key = "shorts") { ShortsShelf(shorts.take(20), actions) }
                    itemsIndexed(normal, key = { _, v -> v.id }, contentType = { _, _ -> "card" }) { i, v ->
                        if (i >= normal.size - 6) NearEnd(m)
                        VideoCard(v, onClick = { actions.openVideo(v, normal) }, onMenu = { actions.menu(v) }, onChannel = actions.openChannel)
                    }
                }
                // Signed in: more pages until YouTube has none. Signed out: the channels' own feeds only list each
                // channel's newest videos, and the row says so.
                if (m != null) pagedFooter(m, always = true)
                else if (shown.isNotEmpty()) item(key = "end") { ListTail(PagedState.Tail.END, null, true, stringResource(R.string.subs_end_signed_out), onMore = {}) }
            }
        }
        item { Spacer(Modifier.bottomClearance()) }
    } }
}
