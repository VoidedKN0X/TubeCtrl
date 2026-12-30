package com.vknxworks.tubectrl.ui.shorts

import com.vknxworks.tubectrl.ui.theme.CtrlColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.FlowColumn
import androidx.compose.material.icons.outlined.SwipeUp
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import android.view.accessibility.AccessibilityManager
import com.vknxworks.tubectrl.ui.nav.reducedMotion
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineScope
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Comment
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.yt.Ratings
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.player.Mode
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.common.NetImage
import com.vknxworks.tubectrl.ui.common.PullDown
import com.vknxworks.tubectrl.ui.components.MessageView
import com.vknxworks.tubectrl.ui.components.LocalBottomClearance
import com.vknxworks.tubectrl.ui.nav.LocalNavigator
import com.vknxworks.tubectrl.ui.nav.OnTabReselect
import com.vknxworks.tubectrl.ui.nav.OpenRequests
import com.vknxworks.tubectrl.ui.nav.ShortsRoute
import com.vknxworks.tubectrl.ui.watch.CommentsSheet
import com.vknxworks.tubectrl.ui.watch.DescriptionSheet
import com.vknxworks.tubectrl.ui.watch.PlayerSurface
import com.vknxworks.tubectrl.ui.watch.SubscribeButton
import com.vknxworks.tubectrl.ui.watch.rated
import com.vknxworks.tubectrl.ui.watch.rating
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Shorts: YouTube's own endless sequence, full screen and vertical. Swipe up for the next, tap to pause; likes and
 * (Return YouTube Dislike's) dislikes, comments, share and subscribe. A Short opened from a list or a link comes first.
 * The list and your place in it are [ShortsModel]'s.
 */
@Composable
fun ShortsScreen() {
    val ctx = LocalContext.current
    val c = ctx.container
    val nav = LocalNavigator.current
    val model = c.shorts
    val ids = model.ids
    val seed by OpenRequests.shortSeed.collectAsStateWithLifecycle()
    val pager = remember { PagerState(currentPage = model.page) { model.ids.size } }
    // The list the pager stands in: a new one starts at its first Short, and nothing of it plays before that.
    var at by remember { mutableIntStateOf(model.version) }

    // Before the list is asked for: a Short opened from a list or a link comes first.
    LaunchedEffect(seed) {
        val s = seed ?: return@LaunchedEffect
        OpenRequests.shortSeed.value = null
        model.open(s)
    }
    LifecycleStartEffect(model) {
        if (OpenRequests.shortSeed.value == null) model.enter()
        onStopOrDispose { model.leave() }
    }
    LaunchedEffect(model.version) {
        if (at != model.version) pager.scrollToPage(model.page)
        at = model.version
    }
    // The page that settles plays; the next pages load before you get there.
    LaunchedEffect(pager) {
        snapshotFlow { if (at == model.version && !model.replacing) model.ids.getOrNull(pager.settledPage)?.let { pager.settledPage to it } else null }.collect { settled ->
            val (page, id) = settled ?: return@collect
            if (c.player.state.value.video?.id != id || c.player.state.value.mode != Mode.Short) c.player.playShort(Video(id = id, short = true))
            model.shown(page)
        }
    }
    // Tapping the open tab: back to the first Short; there already, new ones.
    OnTabReselect(ShortsRoute) {
        if (pager.settledPage == 0) model.pull()
        else if (pager.settledPage > 3) pager.scrollToPage(0)
        else pager.animateScrollToPage(0)
    }

    val settings by c.settings.settings.collectAsStateWithLifecycle()
    var touched by remember { mutableStateOf(false) }
    // This page's own scope: a move that has begun ends well, also when auto-scroll is turned off meanwhile.
    val moves = rememberCoroutineScope()
    if (settings.autoScrollShorts) AutoScroll(pager, model, moves, touched)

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
    Box(Modifier.fillMaxSize().background(Color.Black).whileTouched { touched = it }.statusBarsPadding().navigationBarsPadding().padding(bottom = LocalBottomClearance.current)) {
        when {
            ids.isEmpty() && model.error != null -> MessageView(Icons.Outlined.Slideshow, stringResource(R.string.no_shorts), stringResource(R.string.no_shorts_body), modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()), actionLabel = stringResource(R.string.retry), onAction = { model.retry() })
            ids.isEmpty() || model.replacing -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            // Pulling the first Short down asks for new ones.
            else -> PullDown(model.refreshing, model::pull) { VerticalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 0, key = { model.ids.getOrElse(it) { i -> "$i" } }) { page ->
                model.ids.getOrNull(page)?.let { id -> ShortPage(id, current = page == pager.settledPage, openChannel = nav::channel) }
            } }
        }
    }
}

/**
 * Goes to the next Short when the one you're at has played to its end. Only while you're just watching: not under a
 * sheet, a menu or a question, with your finger on it, in the small window or behind another app, nor with TalkBack;
 * then the Short repeats, and so it does without a connection or a next one.
 */
@Composable
private fun AutoScroll(pager: PagerState, model: ShortsModel, moves: CoroutineScope, touched: Boolean) {
    val c = LocalContext.current.container
    val still by rememberUpdatedState(reducedMotion())
    val life by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    // Every sheet, menu and question is a window of its own.
    val watching = life == Lifecycle.State.RESUMED && LocalWindowInfo.current.isWindowFocused && !touched && !talkBack()
    DisposableEffect(watching, pager, model) {
        if (watching) c.player.onShortEnd = {
            val page = pager.settledPage
            val next = model.ids.getOrNull(page + 1)
            val here = !pager.isScrollInProgress && !model.refreshing && !model.replacing && c.player.state.value.video?.id == model.ids.getOrNull(page)
            if (here && next == null) model.shown(page)
            if (here && next != null && c.player.shortReachable(next)) moves.launch {
                try {
                    if (still) pager.scrollToPage(page + 1) else pager.animateScrollToPage(page + 1)
                } finally {
                    if (pager.settledPage == page) c.player.repeatShort()
                }
            } else c.player.repeatShort()
        }
        onDispose { c.player.onShortEnd = null }
    }
}

/** TalkBack (or another way to explore by touch) is on. */
@Composable
private fun talkBack(): Boolean {
    val manager = LocalContext.current.getSystemService(AccessibilityManager::class.java)
    var on by remember { mutableStateOf(manager.isTouchExplorationEnabled) }
    DisposableEffect(manager) {
        val listener = AccessibilityManager.TouchExplorationStateChangeListener { on = it }
        manager.addTouchExplorationStateChangeListener(listener)
        on = manager.isTouchExplorationEnabled
        onDispose { manager.removeTouchExplorationStateChangeListener(listener) }
    }
    return on
}

/** Tells [changed] when a finger comes and when the last one goes; takes nothing away from what is under it. */
private fun Modifier.whileTouched(changed: (Boolean) -> Unit) = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        changed(true)
        try {
            do { val e = awaitPointerEvent(PointerEventPass.Initial) } while (e.changes.any { it.pressed })
        } finally {
            changed(false)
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
    var about by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().clickable(enabled = mine) { c.player.togglePlay() }) {
        if (mine) PlayerSurface(st.videoWidth, st.videoHeight, Modifier.fillMaxSize())
        // The still stays in front until the video's first picture is there: no black flash after a swipe.
        if (!mine || !st.firstFrame) {
            NetImage(stills(id), Modifier.fillMaxSize())
        }
        if (mine && (st.loading || st.buffering)) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        if (mine && !st.playing && !st.loading && !st.ended) Icon(Icons.Filled.PlayArrow, null, Modifier.align(Alignment.Center).size(72.dp), tint = Color.White.copy(alpha = 0.8f))
        // The buttons are as wide as they need: on a low screen they stand in more than one column.
        var buttons by remember { mutableIntStateOf(0) }
        val beside = with(LocalDensity.current) { buttons.toDp() } + 16.dp
        if (mine) st.error?.let { Text(it, color = Color.White, modifier = Modifier.align(Alignment.Center).padding(horizontal = maxOf(32.dp, beside), vertical = 32.dp)) }
        val v = if (mine) st.video else null
        // Title, channel and Subscribe at the bottom; the actions on the right.
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.6f)))).padding(start = 16.dp, end = maxOf(80.dp, beside), top = 24.dp, bottom = 12.dp)) {
            if (v != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val avatar = st.watch?.channelAvatar
                    Row(
                        Modifier.weight(1f, fill = false).clickable(enabled = v.channelId.isNotEmpty()) { openChannel(v.channelId) }.heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (avatar != null) NetImage(listOf(avatar), Modifier.size(32.dp).clip(CircleShape))
                        Text(v.channel, color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (v.channelId.isNotEmpty()) SubscribeButton(v.channelId, v.channel, st.watch?.channelAvatar, compact = true)
                }
                Column(Modifier.fillMaxWidth().clickable { about = true }.heightIn(min = 48.dp)) {
                    Text(v.title, color = Color.White, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(stringResource(R.string.more_dots), color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
        if (v != null) FlowColumn(
            Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, top = 12.dp, bottom = 12.dp).onSizeChanged { buttons = it.width },
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom),
        ) {
            val rating = rating(st)
            ShortAction(if (rating.liked) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, rating.likes ?: "", null, Modifier.rated(R.string.like, rating.likes, rating.liked)) { rating.tap(Ratings.LIKE) }
            ShortAction(if (rating.disliked) Icons.Filled.ThumbDown else Icons.Outlined.ThumbDown, rating.dislikes ?: "", null, Modifier.rated(R.string.dislike, rating.dislikes, rating.disliked)) { rating.tap(Ratings.DISLIKE) }
            ShortAction(Icons.Outlined.Comment, "", stringResource(R.string.comments)) { comments = true }
            ShortAction(Icons.Outlined.Share, "", stringResource(R.string.share)) { Actions.share(ctx, v.title, "https://www.youtube.com/shorts/${v.id}") }
            val settings by c.settings.settings.collectAsStateWithLifecycle()
            val auto = settings.autoScrollShorts
            ShortAction(Icons.Outlined.SwipeUp, stringResource(R.string.auto_scroll_short), null, Modifier.rated(R.string.auto_scroll, null, auto, Role.Switch), on = auto) {
                c.settings.set { it.copy(autoScrollShorts = !auto) }
                Actions.toast(ctx, if (auto) R.string.auto_scroll_off else R.string.auto_scroll_on)
            }
        }
        if (comments) {
            val token = st.watch?.commentsToken
            CommentsSheet(token, st.watch?.commentCount ?: "", onDismiss = { comments = false })
        }
        if (about && mine) DescriptionSheet(st, onDismiss = { about = false })
    }
}

@Composable
private fun ShortAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, description: String?, modifier: Modifier = Modifier, on: Boolean = false, onClick: () -> Unit) {
    Column(Modifier.widthIn(min = 56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, modifier = modifier.size(48.dp).clip(CircleShape).background(if (on) CtrlColors.Accent else Color.Black.copy(alpha = 0.35f))) {
            Icon(icon, description, tint = if (on) CtrlColors.OnAccent else Color.White)
        }
        if (label.isNotEmpty()) Text(label, color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(56.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = MaterialTheme.typography.labelSmall.fontSize * 0.6f, maxFontSize = MaterialTheme.typography.labelSmall.fontSize, stepSize = 1.sp))
    }
}
