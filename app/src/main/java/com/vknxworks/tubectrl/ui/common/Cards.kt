package com.vknxworks.tubectrl.ui.common

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.ext.DeArrow
import com.vknxworks.tubectrl.data.yt.Channel
import com.vknxworks.tubectrl.data.yt.Item
import com.vknxworks.tubectrl.data.yt.Playlist
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.ui.components.CtrlSecondaryButton
import com.vknxworks.tubectrl.ui.components.MessageView
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.ui.theme.Gutter

/** The title to show: DeArrow's when that's on and it has one. */
@Composable
fun displayTitle(v: Video): String {
    val s by LocalContext.current.container.settings.settings.collectAsStateWithLifecycle()
    @Suppress("UNUSED_VARIABLE") val tick = DeArrowState.version
    return if (s.dearrowTitles) DeArrow.cached(v.id)?.title ?: v.title else v.title
}

/** The pictures to try for [v] at [px] pixels: DeArrow's first when that's on and it has one. */
@Composable
fun thumbs(v: Video, px: Int, vertical: Boolean = false): List<String> {
    val s by LocalContext.current.container.settings.settings.collectAsStateWithLifecycle()
    @Suppress("UNUSED_VARIABLE") val tick = DeArrowState.version
    val chain = v.thumbChain(px, vertical)
    val t = if (s.dearrowThumbnails) DeArrow.cached(v.id)?.thumbTime else null
    return if (t != null) listOf(DeArrow.thumbUrl(v.id, t)) + chain else chain
}

@Composable
private fun BoxScope.Badge(text: String, live: Boolean) {
    Text(
        text,
        color = Color.White,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(4.dp))
            .background(if (live) Color(0xFFCC0000) else Color.Black.copy(alpha = 0.78f)).padding(horizontal = 5.dp, vertical = 1.dp),
    )
}

/** The red "watched this far" line along a picture's bottom. */
@Composable
private fun BoxScope.Progress(id: String) {
    val lib by LocalContext.current.container.library.library.collectAsStateWithLifecycle()
    val p = lib.progress(id) ?: return
    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = 0.35f)))
    Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(p).height(3.dp).background(Color(0xFFFF0000)))
}

/** A video's picture with its badge and progress line. */
@Composable
fun VideoThumb(v: Video, modifier: Modifier = Modifier, px: Int = 1280, rounded: Boolean = true) {
    val ctx = LocalContext.current
    Box(modifier.aspectRatio(16f / 9f).then(if (rounded) Modifier.clip(RoundedCornerShape(12.dp)) else Modifier)) {
        NetImage(thumbs(v, px), Modifier.fillMaxWidth().fillMaxHeight(), cropBars = true)
        Fmt.badge(ctx, v)?.let { Badge(it, v.live) }
        Progress(v.id)
    }
}

/** The big card of Home and Subscriptions: the picture edge to edge, then channel picture (it opens the channel), title and details. */
@Composable
fun VideoCard(v: Video, onClick: () -> Unit, onMenu: () -> Unit, onChannel: ((String) -> Unit)?) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onMenu).padding(bottom = 16.dp)) {
        VideoThumb(v, Modifier.fillMaxWidth(), rounded = false)
        Row(Modifier.padding(start = Gutter, end = 4.dp, top = 10.dp)) {
            if (v.channelAvatar != null) {
                Box(Modifier.padding(end = 12.dp).size(36.dp), contentAlignment = Alignment.Center) {
                    NetImage(listOf(v.channelAvatar), Modifier.fillMaxSize().clip(CircleShape))
                    val name = stringResource(R.string.go_to, v.channel)
                    // Easier to hit than the picture is big, without moving anything.
                    if (onChannel != null && v.channelId.isNotEmpty()) Box(
                        Modifier.requiredSize(48.dp).clip(CircleShape).combinedClickable(role = Role.Button, onClick = { onChannel(v.channelId) }, onLongClick = onMenu).semantics { contentDescription = name },
                    )
                }
            }
            Column(Modifier.weight(1f)) {
                Text(displayTitle(v), style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, color = CtrlColors.Text)
                // Nothing to say (a Short from a shelf without its count): no empty line under the title.
                Fmt.meta(ctx, v).takeIf { it.isNotEmpty() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            IconButton(onClick = onMenu) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more), tint = CtrlColors.Muted) }
        }
    }
}

/** A row: the small rounded picture and the text beside it (search, related, playlists, history). */
@Composable
fun VideoRow(v: Video, onClick: () -> Unit, onMenu: (() -> Unit)?, highlighted: Boolean = false, withChannel: Boolean = true) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().then(if (highlighted) Modifier.background(CtrlColors.Raised) else Modifier)
            .combinedClickable(onClick = onClick, onLongClick = onMenu).padding(start = Gutter, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        VideoThumb(v, Modifier.width(160.dp), px = 480)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(displayTitle(v), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxLines = 3, overflow = TextOverflow.Ellipsis, color = CtrlColors.Text)
            Spacer(Modifier.height(2.dp))
            Text(Fmt.meta(ctx, v, withChannel), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (onMenu != null) IconButton(onClick = onMenu) { Icon(Icons.Outlined.MoreVert, stringResource(R.string.more), tint = CtrlColors.Muted) }
    }
}

/** A Short's 9:16 tile (shelves). */
@Composable
fun ShortTile(v: Video, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    Box(modifier.width(132.dp).aspectRatio(9f / 16f).clip(RoundedCornerShape(12.dp)).combinedClickable(onClick = onClick)) {
        NetImage(thumbs(v, 360, vertical = true), Modifier.fillMaxWidth().fillMaxHeight())
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.7f)))).padding(8.dp)) {
            Column {
                Text(displayTitle(v), color = Color.White, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
                v.views?.let { Text(Fmt.views(ctx, it), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelSmall) }
            }
        }
    }
}

@Composable
fun ChannelRow(c: Channel, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick).padding(horizontal = Gutter, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NetImage(listOfNotNull(c.avatar), Modifier.size(48.dp).clip(CircleShape))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(c.name, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis, color = CtrlColors.Text)
            val sub = listOf(c.handle, c.subscribers).filter { it.isNotEmpty() }.joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing?.invoke()
    }
}

@Composable
fun PlaylistRow(p: Playlist, onClick: () -> Unit, subtitle: String? = null) {
    val ctx = LocalContext.current
    Row(
        Modifier.fillMaxWidth().combinedClickable(onClick = onClick).padding(start = Gutter, end = Gutter, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.width(160.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))) {
            NetImage(listOfNotNull(p.thumbnail), Modifier.fillMaxWidth().fillMaxHeight())
            Row(
                Modifier.align(Alignment.BottomEnd).padding(6.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.78f)).padding(horizontal = 5.dp, vertical = 1.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Outlined.PlaylistPlay, null, Modifier.size(14.dp), tint = Color.White)
                p.count?.let { Text(" $it", color = Color.White, fontSize = 12.sp) }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(p.title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxLines = 3, overflow = TextOverflow.Ellipsis, color = CtrlColors.Text)
            val sub = subtitle ?: listOfNotNull(p.channel.takeIf { it.isNotEmpty() }, p.count?.let { ctx.getString(if (it == 1) R.string.n_video else R.string.n_videos, it) }).joinToString(" · ")
            if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** What tapping things in lists does (set up by each screen through [rememberItemActions]). */
class ItemActions(
    val openVideo: (Video, List<Video>) -> Unit,
    val openChannel: (String) -> Unit,
    val openPlaylist: (Playlist) -> Unit,
    val menu: (Video) -> Unit,
)

/** Items of a list, each in its shape; Shorts among videos go together in a shelf. [onChannel] null: this is the channel's own page. */
fun LazyListScope.itemList(items: List<Item>, actions: ItemActions, rows: Boolean, hideShorts: Boolean = false, state: PagedState? = null, onChannel: ((String) -> Unit)? = actions.openChannel) {
    // The next page is asked for a screen or two before the end: when one of the last few items comes up.
    val nearFrom = items.size - if (rows) 12 else 6
    state?.usable = { i -> !(hideShorts && i is Item.V && i.video.short) }
    val videos = items.filterIsInstance<Item.V>().map { it.video }.filter { !it.short }
    val shorts = items.filterIsInstance<Item.V>().map { it.video }.filter { it.short }
    var shelfShown = hideShorts || shorts.size < 2
    for ((index, it) in items.withIndex()) {
        val near = state != null && index >= nearFrom
        when (it) {
            is Item.V -> {
                val v = it.video
                if (v.short && !shelfShown) {
                    shelfShown = true
                    item(key = "shorts-shelf-${v.id}") { ShortsShelf(shorts, actions) }
                    continue
                }
                if (v.short && (hideShorts || shorts.size >= 2)) continue
                item(key = "v-${v.id}") {
                    if (near) NearEnd(state)
                    if (rows) VideoRow(v, onClick = { actions.openVideo(v, videos) }, onMenu = { actions.menu(v) })
                    else VideoCard(v, onClick = { actions.openVideo(v, videos) }, onMenu = { actions.menu(v) }, onChannel = onChannel)
                }
            }
            is Item.C -> item(key = "c-${it.id}") {
                if (near) NearEnd(state)
                ChannelRow(it.channel, onClick = { actions.openChannel(it.channel.id) })
            }
            is Item.P -> item(key = "p-${it.id}") {
                if (near) NearEnd(state)
                PlaylistRow(it.playlist, onClick = { actions.openPlaylist(it.playlist) })
            }
        }
    }
}

@Composable
fun ShortsShelf(shorts: List<Video>, actions: ItemActions, title: String? = null) {
    Column(Modifier.padding(vertical = 8.dp)) {
        Text(title ?: stringResource(R.string.tab_shorts), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = Gutter, vertical = 6.dp), color = CtrlColors.Text)
        LazyRow(contentPadding = PaddingValues(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(shorts, key = { it.id }) { s -> ShortTile(s, onClick = { actions.openVideo(s, listOf(s)) }) }
        }
    }
}

/** Asks for the next page when an item near the list's end comes on screen. */
@Composable
fun NearEnd(state: PagedState?) {
    if (state != null && state.canLoadMore) LaunchedEffect(state.pages) { state.loadMore() }
}

/**
 * The end of a paged list: a small spinner while the next page loads, "Try again" when it failed, "Load more"
 * after pages with nothing to show, and "That's all for now" only when YouTube has no more.
 */
fun LazyListScope.pagedFooter(state: PagedState, endText: String? = null, always: Boolean = false) {
    item(key = "footer") {
        if (state.canLoadMore) LaunchedEffect(state.pages) { state.loadMore() }
        ListTail(state.tail, state.tailError, always || state.items.isNotEmpty(), endText, onMore = { state.loadMore(asked = true) })
    }
}

/** The row under an endless list (see [pagedFooter]). */
@Composable
fun ListTail(tail: PagedState.Tail, error: String?, hasItems: Boolean, endText: String? = null, onMore: () -> Unit) {
    when (tail) {
        PagedState.Tail.LOADING -> Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), color = CtrlColors.Muted, strokeWidth = 2.dp) }
        PagedState.Tail.ERROR -> RetryRow(error ?: stringResource(R.string.couldnt_load), onMore)
        PagedState.Tail.PAUSED -> Box(Modifier.fillMaxWidth().padding(Gutter), contentAlignment = Alignment.Center) { CtrlSecondaryButton(onClick = onMore) { Text(stringResource(R.string.load_more)) } }
        PagedState.Tail.END -> if (hasItems) Text(endText ?: stringResource(R.string.thats_all), color = CtrlColors.Muted, style = MaterialTheme.typography.bodySmall, textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 20.dp))
        PagedState.Tail.IDLE -> {}
    }
}

/** The whole-screen states of a paged list: loading, error with "Try again", or empty. True when one showed. */
@Composable
fun PagedStatus(state: PagedState, emptyTitle: String, emptyBody: String? = null, emptyIcon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Outlined.PlaylistPlay): Boolean {
    when {
        state.items.isEmpty() && (state.loading || !state.loaded) -> {
            Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CtrlColors.Muted) }
            return true
        }
        state.items.isEmpty() && state.error != null -> {
            MessageView(Icons.Outlined.CloudOff, stringResource(R.string.couldnt_load), state.error, actionLabel = stringResource(R.string.retry), onAction = { state.refresh() })
            return true
        }
        state.items.isEmpty() -> {
            MessageView(emptyIcon, emptyTitle, emptyBody)
            return true
        }
    }
    return false
}

/** A small "Try again" button row. */
@Composable
fun RetryRow(text: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(Gutter), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, color = CtrlColors.Muted, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(8.dp))
        CtrlSecondaryButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
    }
}

