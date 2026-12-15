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
import androidx.compose.runtime.rememberCoroutineScope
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

private data class HomeData(
    val recommended: List<Video> = emptyList(),
    val subs: List<Video> = emptyList(),
    val because: Pair<String, List<Video>>? = null,
    val explore: List<Pair<String, List<Shelf>>> = emptyList(),
)

private fun topic(id: String): List<Shelf> {
    val v = com.vknxworks.tubectrl.data.yt.InnerTube.web("browse", com.vknxworks.tubectrl.data.yt.j("browseId" to id))
    val root = (v as? kotlinx.serialization.json.JsonObject)?.get("contents") ?: v
    val shelves = Parse.shelves(root)
    if (shelves.isNotEmpty()) return shelves
    val items = Parse.items(root)
    return if (items.isEmpty()) emptyList() else listOf(Shelf("", items))
}

/**
 * Home. Without an account YouTube has no home feed to give, so TubeCtrl makes its own: what you were watching,
 * the newest from your subscriptions, more like what you watched last (its related videos) and Explore, the
 * shelves of YouTube's own topic channels (Music, Gaming, News, Sports, Live). Signed in, your recommendations too.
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
    val scope = rememberCoroutineScope()
    val actions = rememberItemActions()
    var chip by rememberSaveable { mutableStateOf("all") }
    var data by remember { mutableStateOf<HomeData?>(null) }
    var loading by remember { mutableStateOf(false) }
    var generation by remember { mutableStateOf(0) }

    fun load(force: Boolean) {
        loading = true
        val subIds = lib.subscriptions.map { it.id }
        val last = lib.history.firstOrNull { !it.video.short }?.video
        val signed = account != null
        scope.launch {
            val d = withContext(Dispatchers.IO) {
                coroutineScope {
                    val rec = async { if (signed) runCatching { Me.home().videos() }.getOrDefault(emptyList()) else emptyList() }
                    val subs = async {
                        if (signed) runCatching { Me.subscriptionsFeed().videos() }.getOrDefault(emptyList())
                        else runCatching { c.subsFeed.fetch(subIds, force, ctx.getString(R.string.subs_failed)) }.getOrDefault(emptyList())
                    }
                    val because = async {
                        if (last != null && settings.homeRelated) runCatching { Watch.info(last.id) }.getOrNull()?.let { w -> (last.title.ifEmpty { w.title }) to w.related.filter { !it.short }.take(8) } else null
                    }
                    val explore = if (settings.homeExplore) TOPICS.filter { it.first != "sports" || chip == "sports" }.map { t -> async { t.first to runCatching { topic(t.third) }.getOrDefault(emptyList()) } } else emptyList()
                    HomeData(rec.await(), subs.await(), because.await()?.takeIf { it.second.isNotEmpty() }, explore.awaitAll().filter { it.second.isNotEmpty() })
                }
            }
            data = d
            loading = false
            DeArrowState.fetch(ctx, scope, d.recommended + d.subs + d.because?.second.orEmpty())
        }
    }
    LaunchedEffect(libLoaded, account?.kind, generation) { if (libLoaded && (data == null || generation > 0)) load(generation > 0) }

    val keep = { v: Video -> settings.showShortsInFeeds || !v.short }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            TabTitle(stringResource(R.string.tab_home), Modifier.statusBarsPadding()) {
                CtrlSquareButton(Icons.Outlined.Refresh, stringResource(R.string.refresh), onClick = { generation++ })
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
                            if (k == "sports" && data?.explore?.none { it.first == "sports" } == true) generation++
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
            for (v in list) item(key = "$prefix-${v.id}") { VideoCard(v, onClick = { actions.openVideo(v, list) }, onMenu = { actions.menu(v) }) }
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
            val rec = d.recommended.filter(keep).take(24)
            if (rec.isNotEmpty()) {
                any = true
                section(ctx.getString(R.string.recommended))
                cards("rec", rec)
            }
            val subs = d.subs.filter { !it.short }.take(6)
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
                val vids = s.items.mapNotNull { (it as? Item.V)?.video }.filter(keep).take(4)
                if (vids.isEmpty()) continue
                any = true
                section(if (s.title.isEmpty()) name else "$name · ${s.title}")
                cards("ex-$key", vids)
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
        if (!any && !loading) item {
            MessageView(Icons.Outlined.Home, stringResource(R.string.nothing_here_yet), stringResource(R.string.home_empty), Modifier.padding(top = 24.dp), actionLabel = stringResource(R.string.search), onAction = { nav.navigate(SearchRoute()) })
        }
        item { Box(Modifier.bottomClearance()) }
    }
}

private fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier = this.then(Modifier.clickable(onClick = onClick))
