package com.vknxworks.tubectrl.ui.shorts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Comment
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.filled.PlayArrow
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.yt.ShortsApi
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.player.Mode
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.common.Fmt
import com.vknxworks.tubectrl.ui.common.NetImage
import com.vknxworks.tubectrl.ui.common.humanize
import com.vknxworks.tubectrl.ui.components.MessageView
import com.vknxworks.tubectrl.ui.components.LocalBottomClearance
import com.vknxworks.tubectrl.ui.nav.LocalNavigator
import com.vknxworks.tubectrl.ui.nav.OpenRequests
import com.vknxworks.tubectrl.ui.watch.CommentsSheet
import com.vknxworks.tubectrl.ui.watch.PlayerSurface
import com.vknxworks.tubectrl.ui.watch.SubscribeButton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Shorts: YouTube's own endless sequence, full screen and vertical. Swipe up for the next, tap to pause; likes and
 * (Return YouTube Dislike's) dislikes, comments, share and subscribe. A Short opened from a list or a link comes first.
 */
@Composable
fun ShortsScreen() {
    val ctx = LocalContext.current
    val c = ctx.container
    val nav = LocalNavigator.current
    val scope = rememberCoroutineScope()
    var ids by remember { mutableStateOf<List<String>>(emptyList()) }
    var next by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loadingMore by remember { mutableStateOf(false) }
    val seed by OpenRequests.shortSeed.collectAsStateWithLifecycle()
    val pager = rememberPagerState { ids.size }

    fun loadFirst() {
        error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ShortsApi.seedless(ctx.getString(R.string.no_shorts_sent)) } }
            r.onSuccess { s ->
                ids = (ids + s.ids).distinct()
                next = s.next
            }.onFailure { error = humanize(ctx, it) }
        }
    }
    LaunchedEffect(Unit) { if (ids.isEmpty()) loadFirst() }
    LaunchedEffect(seed) {
        val s = seed ?: return@LaunchedEffect
        OpenRequests.shortSeed.value = null
        ids = listOf(s) + ids.filter { it != s }
        pager.scrollToPage(0)
        c.player.playShort(Video(id = s, short = true))
    }
    // The page that settles plays; the next pages load before you get there.
    LaunchedEffect(pager, ids.isNotEmpty()) {
        snapshotFlow { pager.settledPage }.collect { page ->
            val id = ids.getOrNull(page) ?: return@collect
            if (c.player.state.value.video?.id != id || c.player.state.value.mode != Mode.Short) c.player.playShort(Video(id = id, short = true))
            if (page >= ids.size - 3 && !loadingMore) {
                val t = next ?: return@collect
                loadingMore = true
                val r = withContext(Dispatchers.IO) { runCatching { ShortsApi.more(t) } }
                r.onSuccess { s ->
                    ids = (ids + s.ids).distinct()
                    next = s.next
                }
                loadingMore = false
            }
        }
    }

    // The next Short's still is loaded before you swipe to it.
    LaunchedEffect(pager, ids) {
        snapshotFlow { pager.settledPage }.collectLatest { page ->
            val id = ids.getOrNull(page + 1) ?: return@collectLatest
            val px = ctx.resources.displayMetrics.widthPixels.coerceIn(64, 1600)
            stills(id).firstOrNull { c.images.load(it, px) != null }
        }
    }

    // Once a Short's picture shows, the next one's addresses are asked, so it starts sooner when you swipe to it.
    LaunchedEffect(pager, ids) {
        c.player.state.map { it.mode == Mode.Short && it.firstFrame }.distinctUntilChanged().collect { shows ->
            if (shows) ids.getOrNull(pager.settledPage + 1)?.let(c.player::prepareShort)
        }
    }

    // The Shorts play between the status bar and the floating tab bar, never under it.
    Box(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().navigationBarsPadding().padding(bottom = LocalBottomClearance.current)) {
        when {
            ids.isEmpty() && error != null -> MessageView(Icons.Outlined.Slideshow, stringResource(R.string.no_shorts), stringResource(R.string.no_shorts_body), actionLabel = stringResource(R.string.retry), onAction = { loadFirst() })
            ids.isEmpty() -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            else -> VerticalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 0, key = { ids[it] }) { page ->
                ShortPage(ids[page], current = page == pager.settledPage, openChannel = nav::channel)
            }
        }
    }
}

/** A Short's upright still, else the ordinary picture. */
private fun stills(id: String) = listOf("https://i.ytimg.com/vi/$id/oar2.jpg", "https://i.ytimg.com/vi/$id/hqdefault.jpg")

@Composable
private fun ShortPage(id: String, current: Boolean, openChannel: (String) -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val st by c.player.state.collectAsStateWithLifecycle()
    val mine = current && st.video?.id == id && st.mode == Mode.Short
    var comments by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().clickable(enabled = mine) { c.player.togglePlay() }) {
        if (mine) PlayerSurface(st.videoWidth, st.videoHeight, Modifier.fillMaxSize())
        // The still stays in front until the video's first picture is there: no black flash after a swipe.
        if (!mine || !st.firstFrame) {
            NetImage(stills(id), Modifier.fillMaxSize())
        }
        if (mine && (st.loading || st.buffering)) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        if (mine && !st.playing && !st.loading) Icon(Icons.Filled.PlayArrow, null, Modifier.align(Alignment.Center).size(72.dp), tint = Color.White.copy(alpha = 0.8f))
        if (mine) st.error?.let { Text(it, color = Color.White, modifier = Modifier.align(Alignment.Center).padding(32.dp)) }
        val v = if (mine) st.video else null
        // Title, channel and Subscribe at the bottom; the actions on the right.
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))).padding(start = 16.dp, end = 80.dp, top = 24.dp, bottom = 12.dp)) {
            if (v != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val avatar = st.watch?.channelAvatar
                    if (avatar != null) NetImage(listOf(avatar), Modifier.size(32.dp).clip(CircleShape))
                    Text(v.channel, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).clickable { openChannel(v.channelId) })
                    if (v.channelId.isNotEmpty()) SubscribeButton(v.channelId, v.channel, st.watch?.channelAvatar, compact = true)
                }
                Text(v.title, color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
            }
        }
        if (v != null) Column(
            Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ShortAction(Icons.Outlined.ThumbUp, st.votes?.likes?.let { Fmt.compact(ctx, it) } ?: st.watch?.likesText ?: "", stringResource(R.string.likes)) {}
            ShortAction(Icons.Outlined.ThumbDown, st.votes?.dislikes?.let { Fmt.compact(ctx, it) } ?: "", stringResource(R.string.dislikes_ryd)) {}
            ShortAction(Icons.Outlined.Comment, "", stringResource(R.string.comments)) { comments = true }
            ShortAction(Icons.Outlined.Share, "", stringResource(R.string.share)) { Actions.share(ctx, v.title, "https://www.youtube.com/shorts/${v.id}") }
        }
        if (comments) {
            val token = st.watch?.commentsToken
            CommentsSheet(token, st.watch?.commentCount ?: "", onDismiss = { comments = false })
        }
    }
}

@Composable
private fun ShortAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, description: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, modifier = Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.35f))) {
            Icon(icon, description, tint = Color.White)
        }
        if (label.isNotEmpty()) Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(56.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = MaterialTheme.typography.labelSmall.fontSize * 0.6f, maxFontSize = MaterialTheme.typography.labelSmall.fontSize, stepSize = 1.sp))
    }
}
