package com.vknxworks.tubectrl.ui.watch

import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.WatchLater
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.PlaylistAdd
import androidx.compose.material.icons.outlined.QueueMusic
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.outlined.WatchLater
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.yt.Me
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.data.yt.Watch
import com.vknxworks.tubectrl.player.PlayerState
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.common.Fmt
import com.vknxworks.tubectrl.ui.common.NetImage
import com.vknxworks.tubectrl.ui.common.SaveToPlaylistSheet
import com.vknxworks.tubectrl.ui.common.ShortsShelf
import com.vknxworks.tubectrl.ui.common.VideoRow
import com.vknxworks.tubectrl.ui.common.displayTitle
import com.vknxworks.tubectrl.ui.common.humanize
import com.vknxworks.tubectrl.ui.common.rememberItemActions
import com.vknxworks.tubectrl.ui.components.CtrlSwitch
import com.vknxworks.tubectrl.ui.lock.findActivity
import com.vknxworks.tubectrl.ui.nav.LocalNavigator
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import com.vknxworks.tubectrl.ui.theme.Gutter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The watch page, laid out like YouTube's app: the video stays on top; below it one scrolling page with the title,
 * views and date ("...more" opens the description), likes and dislikes, share, Watch later, save, sound only, open
 * on youtube.com, the channel with Subscribe, comments, the queue and related videos with Autoplay. Turning the
 * phone (or the full-screen button) shows the video alone.
 */
@Composable
fun WatchScreen() {
    val ctx = LocalContext.current
    val c = ctx.container
    val st by c.player.state.collectAsStateWithLifecycle()
    val activity = ctx.findActivity()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val fullscreen = st.fullscreen || landscape
    var sheet by remember { mutableStateOf<String?>(null) }

    // Full screen: no system bars; landscape for wide videos.
    DisposableEffect(fullscreen, activity) {
        val w = activity?.window
        if (w != null) {
            val ctl = WindowCompat.getInsetsController(w, w.decorView)
            if (fullscreen) {
                ctl.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                ctl.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                ctl.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { activity?.window?.let { WindowCompat.getInsetsController(it, it.decorView).show(WindowInsetsCompat.Type.systemBars()) } }
    }
    fun setFullscreen(on: Boolean) {
        c.player.setFullscreen(on)
        val wide = st.videoWidth >= st.videoHeight
        activity?.requestedOrientation = when {
            on && wide -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            on -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    DisposableEffect(Unit) { onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (fullscreen) {
            PlayerBox(st, true, Modifier.fillMaxSize(), onSettings = { sheet = "settings" }, onCaptions = { sheet = "captions" }, onFullscreen = { on -> if (!on && landscape) { c.player.setFullscreen(false); activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT } else setFullscreen(on) })
        } else {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.fillMaxWidth().background(Color.Black).statusBarsPadding()) {
                    val ratio = (st.videoWidth.toFloat() / st.videoHeight.coerceAtLeast(1)).coerceIn(0.75f, 2.4f)
                    PlayerBox(st, false, Modifier.fillMaxWidth().aspectRatio(maxOf(ratio, 16f / 9f * 0.75f).let { if (st.audioOnly) 16f / 9f else it }).heightIn(max = 520.dp), onSettings = { sheet = "settings" }, onCaptions = { sheet = "captions" }, onFullscreen = ::setFullscreen)
                }
                WatchPage(st, openSheet = { sheet = it })
            }
        }
    }
    when (sheet) {
        "settings" -> PlayerSettingsSheet(st, onDismiss = { sheet = null })
        "captions" -> CaptionsSheet(st, onDismiss = { sheet = null })
        "description" -> DescriptionSheet(st, onDismiss = { sheet = null })
        "comments" -> CommentsSheet(st.watch?.commentsToken, st.watch?.commentCount ?: "", onDismiss = { sheet = null })
        "queue" -> QueueSheet(st, onDismiss = { sheet = null })
        "save" -> st.video?.let { SaveToPlaylistSheet(it, onDismiss = { sheet = null }) }
    }
}

@Composable
private fun WatchPage(st: PlayerState, openSheet: (String) -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val nav = LocalNavigator.current
    val v = st.video ?: return
    val w = st.watch
    val lib by c.library.library.collectAsStateWithLifecycle()
    val account by c.account.account.collectAsStateWithLifecycle()
    val actions = rememberItemActions()
    val scope = rememberCoroutineScope()
    var rating by remember(v.id, w?.myRating) { mutableStateOf(w?.myRating ?: "none") }
    var more by remember(v.id) { mutableStateOf<List<Video>>(emptyList()) }
    var moreToken by remember(v.id, w) { mutableStateOf(w?.relatedMore) }
    var moreFailed by remember(v.id, w) { mutableStateOf(false) }
    val moreTokens = remember(v.id, w) { HashSet<String>() }

    fun rate(r: String) {
        val to = if (rating == r) "none" else r
        scope.launch {
            val res = withContext(Dispatchers.IO) { runCatching { Me.rate(v.id, to) } }
            res.onSuccess { rating = to }.onFailure { Actions.toast(ctx, humanize(ctx, it)) }
        }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "title") {
            Column(Modifier.fillMaxWidth().clickable { openSheet("description") }.padding(horizontal = Gutter, vertical = 12.dp)) {
                Text(displayTitle(v).ifEmpty { w?.title ?: "" }, style = MaterialTheme.typography.titleMedium, color = CtrlColors.Text)
                val meta = listOfNotNull(
                    (w?.views ?: v.views)?.let { if (v.live) Fmt.watching(ctx, it) else Fmt.views(ctx, it) },
                    w?.date?.takeIf { it.isNotEmpty() } ?: Fmt.published(ctx, v).takeIf { it.isNotEmpty() },
                ).joinToString(" · ")
                Text("$meta  ${stringResource(R.string.more_dots)}", style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(top = 4.dp))
            }
        }
        item(key = "channel") {
            Row(Modifier.fillMaxWidth().clickable { nav.channel(v.channelId); c.player.setExpanded(false) }.padding(horizontal = Gutter, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                NetImage(listOfNotNull(w?.channelAvatar ?: v.channelAvatar), Modifier.size(40.dp).clip(CircleShape))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(w?.channel?.ifEmpty { null } ?: v.channel, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!w?.subscribers.isNullOrEmpty()) Text(w!!.subscribers, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                }
                val cid = v.channelId.ifEmpty { w?.channelId ?: "" }
                if (cid.isNotEmpty()) SubscribeButton(cid, w?.channel?.ifEmpty { null } ?: v.channel, w?.channelAvatar)
            }
        }
        item(key = "actions") {
            LazyRow(contentPadding = PaddingValues(horizontal = Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    val likes = st.votes?.likes?.let { Fmt.compact(ctx, it) } ?: w?.likesText?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.likes)
                    Chip(if (rating == "like") Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, likes) { if (account != null) rate("like") }
                }
                item {
                    val dislikes = st.votes?.dislikes?.let { Fmt.compact(ctx, it) } ?: stringResource(R.string.dislike)
                    Chip(if (rating == "dislike") Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown, dislikes) { if (account != null) rate("dislike") }
                }
                item { Chip(Icons.Outlined.Share, stringResource(R.string.share)) { Actions.share(ctx, v.title, v.watchUrl()) } }
                item {
                    val inWl = lib.inWatchLater(v.id)
                    Chip(if (inWl) Icons.Filled.WatchLater else Icons.Outlined.WatchLater, stringResource(R.string.watch_later)) {
                        c.library.update { it.toggleWatchLater(v) }
                        Actions.toast(ctx, if (inWl) R.string.removed_from_watch_later else R.string.saved_to_watch_later)
                    }
                }
                item { Chip(Icons.Outlined.PlaylistAdd, stringResource(R.string.save)) { openSheet("save") } }
                if (!st.live) item { Chip(Icons.Outlined.Headphones, stringResource(R.string.sound_only), selected = st.audioOnly) { c.player.setAudioOnly(!st.audioOnly) } }
                item { Chip(Icons.Outlined.OpenInBrowser, stringResource(R.string.open_on_youtube)) { Actions.openUrl(ctx, v.watchUrl()) } }
            }
        }
        item(key = "comments") {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp).clip(RoundedCornerShape(16.dp)).background(CtrlColors.Raised).clickable { openSheet("comments") }.padding(14.dp),
            ) {
                Text(listOf(stringResource(R.string.comments), w?.commentCount ?: "").filter { it.isNotEmpty() }.joinToString("  "), style = MaterialTheme.typography.titleSmall)
                if (w != null && w.commentsToken == null) Text(stringResource(R.string.comments_off), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
            }
        }
        if (st.queue.size > 1) item(key = "queue") {
            Row(Modifier.fillMaxWidth().clickable { openSheet("queue") }.padding(horizontal = Gutter, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.QueueMusic, null, tint = CtrlColors.Text)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.queue_position, st.index + 1, st.queue.size), modifier = Modifier.weight(1f))
                st.queue.getOrNull(st.index + 1)?.let { Text(stringResource(R.string.up_next_is, it.title), color = CtrlColors.Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)) }
            }
        }
        item(key = "autoplay") {
            Row(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.up_next), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.autoplay), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted)
                Spacer(Modifier.width(8.dp))
                CtrlSwitch(st.autoplay, onCheckedChange = { c.player.setAutoplay(it) })
            }
        }
        val related = w?.related.orEmpty() + more
        val shorts = related.filter { it.short }
        val normal = related.filter { !it.short }
        if (shorts.size >= 2) item(key = "shorts") { ShortsShelf(shorts, actions) }
        for (r in normal) item(key = "r-${r.id}") { VideoRow(r, onClick = { c.player.play(r) }, onMenu = { actions.menu(r) }) }
        // More related videos for as long as YouTube has them; a failure leaves "Try again" instead of ending the list.
        moreToken?.let { t ->
            item(key = "more-$t") {
                if (moreFailed) {
                    com.vknxworks.tubectrl.ui.common.RetryRow(stringResource(R.string.couldnt_load)) { moreFailed = false }
                } else {
                    Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { androidx.compose.material3.CircularProgressIndicator(Modifier.size(28.dp), color = CtrlColors.Muted, strokeWidth = 2.dp) }
                    LaunchedEffect(t) {
                        val seen = related.mapTo(HashSet()) { it.id }
                        val r = withContext(Dispatchers.IO) { com.vknxworks.tubectrl.data.yt.Paging.more(t, seen, moreTokens, fetch = { Watch.moreRelated(it) }) }
                        more = more + r.items.mapNotNull { (it as? com.vknxworks.tubectrl.data.yt.Item.V)?.video }
                        when (r.status) {
                            com.vknxworks.tubectrl.data.yt.Paging.Status.END -> moreToken = null
                            com.vknxworks.tubectrl.data.yt.Paging.Status.ERROR -> { moreToken = r.next; moreFailed = true }
                            else -> moreToken = r.next
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.navigationBarsPadding()) }
    }
}

@Composable
private fun Chip(icon: ImageVector, label: String, selected: Boolean = false, onClick: () -> Unit) {
    AssistChip(
        onClick = onClick,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) },
        shape = RoundedCornerShape(50),
        colors = AssistChipDefaults.assistChipColors(containerColor = if (selected) CtrlColors.Accent else CtrlColors.Raised, labelColor = if (selected) CtrlColors.OnAccent else CtrlColors.Text, leadingIconContentColor = if (selected) CtrlColors.OnAccent else CtrlColors.Text),
        border = null,
    )
}

/** The mini player above the tab bar: the video small, its title, play/pause and ×; tap to go back, swipe down to stop. */
@Composable
fun MiniPlayer() {
    val c = LocalContext.current.container
    val st by c.player.state.collectAsStateWithLifecycle()
    val v = st.video ?: return
    var drag by remember { mutableStateOf(0f) }
    Row(
        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(18.dp)).background(com.vknxworks.tubectrl.ui.theme.PulseColors.BarTone)
            .clickable { c.player.setExpanded(true) }
            .draggable(rememberDraggableState { dy -> drag = (drag + dy).coerceAtLeast(0f) }, Orientation.Vertical, onDragStopped = { if (drag > 120) c.player.stop(); drag = 0f }),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(112.dp).height(64.dp)) {
            if (st.audioOnly) NetImage(listOf(v.thumbLarge()), Modifier.fillMaxSize(), cropBars = true) else PlayerSurface(st.videoWidth, st.videoHeight, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(displayTitle(v), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(v.channel, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconButton(onClick = { c.player.togglePlay() }) { Icon(if (st.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, stringResource(if (st.playing) R.string.pause else R.string.play)) }
        IconButton(onClick = { c.player.stop() }) { Icon(Icons.Outlined.Close, stringResource(R.string.close)) }
    }
}
