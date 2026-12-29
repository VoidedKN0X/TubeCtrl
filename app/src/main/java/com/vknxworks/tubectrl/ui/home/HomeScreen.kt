package com.vknxworks.tubectrl.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import android.content.Context
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.vknxworks.tubectrl.AppContainer
import com.vknxworks.tubectrl.data.yt.HomeMore
import com.vknxworks.tubectrl.data.yt.HomePicks
import com.vknxworks.tubectrl.data.yt.Page
import com.vknxworks.tubectrl.ui.common.ListTail
import com.vknxworks.tubectrl.ui.common.NearEnd
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.common.PagedState
import com.vknxworks.tubectrl.ui.common.PullDown
import com.vknxworks.tubectrl.ui.nav.HomeRoute
import com.vknxworks.tubectrl.ui.nav.ScrollToTopOnReselect
import com.vknxworks.tubectrl.ui.common.pagedFooter
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.yt.Item
import com.vknxworks.tubectrl.data.yt.Me
import com.vknxworks.tubectrl.data.yt.Parse
import com.vknxworks.tubectrl.data.yt.Shelf
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.data.yt.Watch
import com.vknxworks.tubectrl.ui.common.DeArrowState
import com.vknxworks.tubectrl.ui.common.VideoCard
import com.vknxworks.tubectrl.ui.common.VideoThumb
import com.vknxworks.tubectrl.ui.common.displayTitle
import com.vknxworks.tubectrl.ui.common.rememberItemActions
import com.vknxworks.tubectrl.ui.components.CtrlSquareButton
import com.vknxworks.tubectrl.ui.components.MessageView
import com.vknxworks.tubectrl.ui.components.TabTitle
import com.vknxworks.tubectrl.ui.components.bottomClearance
import com.vknxworks.tubectrl.ui.nav.LocalNavigator
import com.vknxworks.tubectrl.ui.nav.SearchRoute
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.ui.theme.Gutter
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** YouTube's topic channels: key, name, channel ID (Explore on Home). */
private val TOPICS = listOf(
    Triple("music", R.string.topic_music, "UC-9-kyTW8ZkZNDHQJ6FgpwQ"),
    Triple("gaming", R.string.topic_gaming, "UCOpNcN46UbXVtpKMrmU4Abg"),
    Triple("news", R.string.topic_news, "UCYfdidRxbB8Qhf0Nx7ioOYw"),
    Triple("sports", R.string.topic_sports, "UCEgdi0XIXXZ-qJOFPf4JSKw"),
    Triple("live", R.string.topic_live, "UC4R8DWoMoI7CAwX8_LjQHig"),
)

internal data class HomeData(
    val recommended: List<Video> = emptyList(),
    val subs: List<Video> = emptyList(),
    val because: Pair<String, List<Video>>? = null,
    val explore: List<Pair<String, List<Shelf>>> = emptyList(),
)

/** How many of each section show before the endless part. */
private const val REC_FIRST = 24
private const val SUBS_FIRST = 6
private const val BECAUSE_FIRST = 8
private const val EXPLORE_FIRST = 4

/** "More like what you watched" goes through this many of your last videos. */
private const val RECENT_FOR_MORE = 5

private fun topic(id: String): List<Shelf> {
    val v = com.vknxworks.tubectrl.data.yt.InnerTube.web("browse", com.vknxworks.tubectrl.data.yt.j("browseId" to id))
    val root = (v as? kotlinx.serialization.json.JsonObject)?.get("contents") ?: v
    val shelves = Parse.shelves(root)
    if (shelves.isNotEmpty()) return shelves
    val items = Parse.items(root)
    return if (items.isEmpty()) emptyList() else listOf(Shelf("", items))
}

/**
 * Home's content, kept while Home is in the back stack: going to a video, a channel or another tab and back finds
 * the page and its place as they were. Nothing here runs by itself: the page loads when Home first shows or on
 * Refresh, and more only when the list nears its end on screen.
 */
internal class HomeModel : ViewModel() {
    internal var data by mutableStateOf<HomeData?>(null)
    var loading by mutableStateOf(false)

    /** The endless part under the sections (see [HomeMore]). */
    var more by mutableStateOf<PagedState?>(null)

    /** Whether the endless part is YouTube's own feed for the account (else the app's own sources, which end). */
    var accountFeed by mutableStateOf(false)
    var loadedFor: String? = null
    private var generation = 0

    /** Pulled down or Refresh: the old page stays until the new one is there. */
    var refreshing by mutableStateOf(false)
        private set

    /** The last answers, part by part: a part that fails later keeps what it had. */
    private var parts: Parts? = null
    private val picks = HomePicks()
    private var pulls = 0

    private class Parts(val rec: Page?, val subs: List<Video>?, val because: Because?, val explore: Map<String, List<Shelf>>)
    private class Because(val title: String, val videos: List<Video>, val more: String?)

    /** Another account: nothing of the old page is kept. */
    internal fun forget() {
        parts = null
    }

    /** A new selection, asked by hand. One at a time. */
    internal fun pull(ctx: Context, c: AppContainer, sports: Boolean) {
        refreshing = true
        if (!loading) load(ctx, c, force = true, sports = sports)
    }

    internal fun load(ctx: Context, c: AppContainer, force: Boolean, sports: Boolean) {
        val gen = ++generation
        loading = true
        val lib = c.library.library.value
        val settings = c.settings.settings.value
        val subIds = lib.subscriptions.map { it.id }
        val watched = if (settings.homeRelated) lib.history.filter { !it.video.short }.take(RECENT_FOR_MORE).map { it.video } else emptyList()
        // Each pull goes on to the next of the last videos you watched.
        if (force) pulls++
        val from = if (watched.isEmpty()) 0 else pulls % watched.size
        val recent = watched.drop(from) + watched.take(from)
        val last = recent.firstOrNull()
        val signed = c.account.account.value != null
        val keep = { v: Video -> settings.showShortsInFeeds || !v.short }
        viewModelScope.launch {
            var asked = 0
            var failed = 0
            val old = parts
            val new = withContext(Dispatchers.IO) {
                coroutineScope {
                    fun <T> part(ask: suspend () -> T): Deferred<T?> {
                        asked++
                        return async { runCatching { ask() }.getOrNull() }
                    }
                    val rec = if (signed) part { Me.home() } else null
                    val subs = when {
                        signed -> part { Me.subscriptionsFeed().videos() }
                        subIds.isNotEmpty() -> part { c.subsFeed.fetch(subIds, force, ctx.getString(R.string.subs_failed)) }
                        else -> null
                    }
                    val because = last?.let { v -> part { Watch.info(v.id).let { w -> Because(v.title.ifEmpty { w.title }, w.related.filter { !it.short }, w.relatedMore) } } }
                    val explore = if (settings.homeExplore) TOPICS.filter { it.first != "sports" || sports }.map { t -> t.first to part { topic(t.third) } } else emptyList()
                    fun <T> kept(answer: T?, was: T?): T? = answer ?: was.also { failed++ }
                    Parts(
                        rec?.let { kept(it.await(), old?.rec) },
                        subs?.let { kept(it.await(), old?.subs) },
                        because?.let { kept(it.await(), old?.because) },
                        explore.mapNotNull { (k, p) -> kept(p.await(), old?.explore?.get(k))?.let { k to it } }.toMap(),
                    )
                }
            }
            if (gen != generation) return@launch
            val nothing = asked > 0 && failed == asked
            if (nothing && data != null && old != null) {
                // No answer at all: the old page stays, with its place.
                loading = false
                refreshing = false
                Actions.toast(ctx, R.string.refresh_failed)
                return@launch
            }
            parts = new
            val recToken = new.rec?.continuation
            val relToken = new.because?.more
            // Asked again, the same answers can come back: then what the page showed least comes first.
            val recAll = picks.order(new.rec?.videos().orEmpty().filter(keep), force)
            val becauseAll = picks.order(new.because?.videos.orEmpty(), force)
            val d = HomeData(
                recAll.take(REC_FIRST),
                new.subs.orEmpty().filter { !it.short },
                new.because?.let { it.title to becauseAll.take(BECAUSE_FIRST) }?.takeIf { it.second.isNotEmpty() },
                TOPICS.mapNotNull { t -> new.explore[t.first]?.takeIf { it.isNotEmpty() }?.let { t.first to it.mapIndexed { i, s -> if (i == 0) s.copy(items = picks.items(s.items, force)) else s } } },
            )
            // The endless part: what the sections didn't show, then page after page.
            val exploreFirst = d.explore.mapNotNull { (_, shelves) -> shelves.firstOrNull() }.flatMap { s -> s.items.mapNotNull { (it as? Item.V)?.video }.filter(keep).take(EXPLORE_FIRST) }
            val shown = (d.recommended + d.subs.take(SUBS_FIRST) + d.because?.second.orEmpty() + exploreFirst).map { it.id }.toHashSet()
            picks.shown(d.recommended + d.because?.second.orEmpty() + exploreFirst)
            // Explore's other videos, a shelf of each topic in turn.
            val exploreRest = ArrayList<Video>()
            val rows = d.explore.flatMap { (_, shelves) -> shelves.map { s -> s.items.mapNotNull { (it as? Item.V)?.video }.filter(keep) } }
            for (n in 0 until (rows.maxOfOrNull { it.size } ?: 0) step 4) for (r in rows) exploreRest += r.drop(n).take(4)
            val source = HomeMore(
                shown, recent.map { it.id }, relToken, d.subs.drop(SUBS_FIRST), exploreRest.distinctBy { it.id },
                related = { id -> Watch.info(id).let { w -> w.related to w.relatedMore } },
                moreRelated = { t -> Watch.moreRelated(t) },
                account = { t -> Me.more(t) },
            )
            accountFeed = signed && recAll.isNotEmpty()
            val firstItems = (if (accountFeed) recAll.drop(REC_FIRST) else becauseAll.drop(BECAUSE_FIRST)).filter { it.id !in shown }.map { Item.V(it) }
            val start = source.start(recToken)
            more = PagedState(ctx.applicationContext, viewModelScope, { Page(firstItems, start) }, { t -> source.page(t) }).also {
                it.usable = { i -> i !is Item.V || keep(i.video) }
                it.refresh()
            }
            data = d
            loading = false
            refreshing = false
            DeArrowState.fetch(ctx, viewModelScope, d.recommended + d.subs.take(SUBS_FIRST) + d.because?.second.orEmpty())
        }
    }
}

/**
 * Home. Signed in: your recommendations, and under the page's sections YouTube's Home feed goes on for as long as
 * YouTube has more. Without an account YouTube has no home feed to give, so TubeCtrl makes its own: what you were
 * watching, the newest from your subscriptions, more like what you watched last (its related videos) and Explore,
 * the shelves of YouTube's own topic channels (Music, Gaming, News, Sports, Live); under them more of the same,
 * until those lists end (and the page says that they did).
 */
@Composable
fun HomeScreen() {
    val ctx = LocalContext.current
    val c = ctx.container
    val nav = LocalNavigator.current
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    val lib by c.library.library.collectAsStateWithLifecycle()
    val libLoaded by c.library.loaded.collectAsStateWithLifecycle()
    val account by c.account.account.collectAsStateWithLifecycle()
    val actions = rememberItemActions()
    val model: HomeModel = viewModel()
    var chip by rememberSaveable { mutableStateOf("all") }
    val data = model.data
    val loading = model.loading
    val listState = rememberLazyListState()
    ScrollToTopOnReselect(HomeRoute, listState)

    // Loads once (and again when you sign in or out); Refresh and the Sports chip ask by hand.
    val who = account?.kind?.toString() ?: "-"
    LaunchedEffect(libLoaded, who) {
        if (libLoaded && model.loadedFor != who) {
            if (model.loadedFor != null) model.forget()
            model.loadedFor = who
            model.load(ctx, c, force = false, sports = chip == "sports")
        }
    }
    val more = model.more
    val owner = LocalLifecycleOwner.current
    DisposableEffect(more, owner) {
        more?.active = { owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        onDispose { more?.active = { false } }
    }

    val keep = { v: Video -> settings.showShortsInFeeds || !v.short }
    val refresh = { model.pull(ctx, c, sports = chip == "sports") }
    PullDown(model.refreshing, refresh) { LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            TabTitle(stringResource(R.string.tab_home), Modifier.statusBarsPadding()) {
                CtrlSquareButton(Icons.Outlined.Refresh, stringResource(R.string.refresh), onClick = refresh)
                CtrlSquareButton(Icons.Outlined.Search, stringResource(R.string.search), onClick = { nav.navigate(SearchRoute()) })
            }
        }
        if (settings.homeExplore) item {
            val chips = listOf("all" to stringResource(R.string.chip_all)) + TOPICS.map { it.first to stringResource(it.second) }
            LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(chips, key = { it.first }) { (k, label) ->
                    FilterChip(
                        selected = chip == k,
                        onClick = {
                            chip = k
                            if (k == "sports" && data?.explore?.none { it.first == "sports" } == true) model.load(ctx, c, force = false, sports = true)
                        },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = CtrlColors.Accent, selectedLabelColor = CtrlColors.OnAccent),
                    )
                }
            }
        }
        val d = data
        if (d == null) {
            item { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CtrlColors.Muted) } }
            return@LazyColumn
        }
        var any = false
        fun section(title: String) = item(key = "s-$title") {
            Text(title, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = Gutter, end = Gutter, top = 18.dp, bottom = 10.dp))
        }
        fun cards(prefix: String, list: List<Video>) {
            items(list, key = { "$prefix-${it.id}" }, contentType = { "card" }) { v -> VideoCard(v, onClick = { actions.openVideo(v, list) }, onMenu = { actions.menu(v) }, onChannel = actions.openChannel) }
        }
        if (chip == "all") {
            val cont = lib.history.filter { h -> lib.progress(h.video.id)?.let { it > 0.03f && it < 0.95f } == true }.take(10).map { it.video }
            if (cont.isNotEmpty()) {
                any = true
                section(ctx.getString(R.string.continue_watching))
                item(key = "continue") {
                    LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(cont, key = { it.id }) { v ->
                            Column(Modifier.width(200.dp).clickableNoRipple { c.player.play(v) }) {
                                VideoThumb(v, Modifier.fillMaxWidth(), px = 480)
                                Text(displayTitle(v), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            }
            val rec = d.recommended
            if (rec.isNotEmpty()) {
                any = true
                section(ctx.getString(R.string.recommended))
                cards("rec", rec)
            }
            val subs = d.subs.take(SUBS_FIRST)
            if (subs.isNotEmpty()) {
                any = true
                section(ctx.getString(R.string.new_from_subs))
                cards("subs", subs)
            }
            d.because?.let { (title, list) ->
                any = true
                section(ctx.getString(R.string.because_you_watched, title))
                cards("because", list)
            }
            // Explore: the first shelf of each topic, a few videos each.
            for ((key, shelves) in d.explore) {
                val name = TOPICS.firstOrNull { it.first == key }?.second?.let { ctx.getString(it) } ?: ""
                val s = shelves.firstOrNull() ?: continue
                val vids = s.items.mapNotNull { (it as? Item.V)?.video }.filter(keep).take(EXPLORE_FIRST)
                if (vids.isEmpty()) continue
                any = true
                section(if (s.title.isEmpty()) name else "$name · ${s.title}")
                cards("ex-$key", vids)
            }
            // The endless part: YouTube's feed for the account, or the app's own sources until they end.
            if (more != null && more.loaded) {
                val tail = more.items.mapNotNull { (it as? Item.V)?.video }.filter(keep)
                if (tail.isNotEmpty()) {
                    any = true
                    section(ctx.getString(if (model.accountFeed) R.string.more_recommended else R.string.more_to_watch))
                    itemsIndexed(tail, key = { _, v -> "more-${v.id}" }, contentType = { _, _ -> "card" }) { i, v ->
                        if (i >= tail.size - 6) NearEnd(more)
                        VideoCard(v, onClick = { actions.openVideo(v, tail) }, onMenu = { actions.menu(v) }, onChannel = actions.openChannel)
                    }
                }
                if (any) pagedFooter(more, endText = if (model.accountFeed) null else ctx.getString(R.string.home_end_signed_out), always = true)
            }
        } else {
            for ((i, s) in d.explore.firstOrNull { it.first == chip }?.second.orEmpty().withIndex()) {
                val vids = s.items.mapNotNull { (it as? Item.V)?.video }.filter(keep)
                if (vids.isEmpty()) continue
                any = true
                if (s.title.isNotEmpty()) section(s.title)
                cards("shelf$i", vids)
            }
        }
        if (chip != "all" && any) item(key = "topic-end") { ListTail(PagedState.Tail.END, null, true, onMore = {}) }
        if (!any && !loading) item {
            MessageView(Icons.Outlined.Home, stringResource(R.string.nothing_here_yet), stringResource(R.string.home_empty), Modifier.padding(top = 24.dp), actionLabel = stringResource(R.string.search), onAction = { nav.navigate(SearchRoute()) })
        }
        item { Box(Modifier.bottomClearance()) }
    } }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.then(Modifier.clickable(onClick = onClick))
