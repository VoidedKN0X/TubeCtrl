package com.vknxworks.tubectrl.ui.channel

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.yt.ChannelApi
import com.vknxworks.tubectrl.data.yt.ChannelPage
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.common.NetImage
import com.vknxworks.tubectrl.ui.common.PagedStatus
import com.vknxworks.tubectrl.ui.common.humanize
import com.vknxworks.tubectrl.ui.common.itemList
import com.vknxworks.tubectrl.ui.common.pagedFooter
import com.vknxworks.tubectrl.ui.common.rememberItemActions
import com.vknxworks.tubectrl.ui.common.rememberPaged
import com.vknxworks.tubectrl.ui.components.CtrlSquareButton
import com.vknxworks.tubectrl.ui.components.MessageView
import com.vknxworks.tubectrl.ui.components.ScreenTopBar
import com.vknxworks.tubectrl.ui.components.bottomClearance
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.ui.theme.Gutter
import com.vknxworks.tubectrl.ui.watch.SubscribeButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** A channel: banner, picture, handle, subscribers, about, Subscribe, and its Videos, Shorts, Live and Playlists tabs. */
@Composable
fun ChannelScreen(ref: String) {
    val ctx = LocalContext.current
    val settings by ctx.container.settings.settings.collectAsStateWithLifecycle()
    var page by remember(ref) { mutableStateOf<ChannelPage?>(null) }
    var error by remember(ref) { mutableStateOf<String?>(null) }
    var attempt by remember { mutableStateOf(0) }
    var tab by rememberSaveable(ref) { mutableStateOf(0) }
    var aboutOpen by remember { mutableStateOf(false) }
    val actions = rememberItemActions()
    LaunchedEffect(ref, attempt) {
        error = null
        withContext(Dispatchers.IO) { runCatching { ChannelApi.open(ref) } }.onSuccess { page = it }.onFailure { error = humanize(ctx, it) }
    }
    val p = page
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(p?.channel?.name ?: "") {
            if (p != null) CtrlSquareButton(Icons.Outlined.Share, stringResource(R.string.share), onClick = { Actions.share(ctx, p.channel.name, "https://www.youtube.com/" + (p.channel.handle.ifEmpty { "channel/${p.channel.id}" })) })
        }
        when {
            p == null && error != null -> MessageView(Icons.Outlined.AccountCircle, stringResource(R.string.couldnt_load), error, modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), actionLabel = stringResource(R.string.retry), onAction = { attempt++ })
            p == null -> Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CtrlColors.Muted) }
            else -> {
                val tabNames = mapOf("videos" to R.string.videos, "shorts" to R.string.tab_shorts, "streams" to R.string.live, "playlists" to R.string.playlists)
                val (key, params) = p.tabs.getOrElse(tab) { p.tabs.first() }
                val state = rememberPaged(p.channel.id, key, more = { t: String -> ChannelApi.more(t, p.channel) }) {
                    // The channel's own page came with its first videos; pulled down, they are asked again.
                    if (!loaded && key == "videos") p.first else ChannelApi.tab(p.channel.id, params, p.channel)
                }
                com.vknxworks.tubectrl.ui.common.PullDown(state.refreshing, state::pull) { LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    p.banner?.let { b -> item { NetImage(listOf(b), Modifier.fillMaxWidth().aspectRatio(6.2f).padding(horizontal = Gutter).clip(RoundedCornerShape(12.dp))) } }
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            NetImage(listOfNotNull(p.channel.avatar), Modifier.size(64.dp).clip(CircleShape))
                            Spacer(Modifier.width(14.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.channel.name, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                val sub = listOf(p.channel.handle, p.channel.subscribers, p.channel.videoCount).filter { it.isNotEmpty() }.joinToString(" · ")
                                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                            }
                        }
                    }
                    if (p.description.isNotEmpty()) item {
                        Text(
                            p.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = CtrlColors.Muted,
                            maxLines = if (aboutOpen) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = Gutter).fillMaxWidth().then(Modifier.clickableNoIndication { aboutOpen = !aboutOpen }),
                        )
                    }
                    item { Box(Modifier.padding(horizontal = Gutter, vertical = 10.dp)) { SubscribeButton(p.channel.id, p.channel.name, p.channel.avatar) } }
                    item {
                        PrimaryScrollableTabRow(selectedTabIndex = tab.coerceIn(0, p.tabs.size - 1), edgePadding = Gutter, containerColor = androidx.compose.ui.graphics.Color.Transparent) {
                            p.tabs.forEachIndexed { i, (k, _) ->
                                Tab(selected = tab == i, onClick = { tab = i }, text = { Text(stringResource(tabNames[k] ?: R.string.videos)) })
                            }
                        }
                    }
                    if (state.items.isEmpty()) {
                        item { PagedStatus(state, stringResource(R.string.nothing_here)) }
                    } else {
                        itemList(state.items, actions, rows = key != "shorts", hideShorts = key != "shorts" && !settings.showShortsInFeeds, state = state, onChannel = null)
                        pagedFooter(state)
                    }
                    item { Box(Modifier.bottomClearance()) }
                } }
            }
        }
    }
}

private fun Modifier.clickableNoIndication(onClick: () -> Unit): Modifier = this.then(Modifier.clickable(onClick = onClick))
