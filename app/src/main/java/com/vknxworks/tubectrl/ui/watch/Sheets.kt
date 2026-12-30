package com.vknxworks.tubectrl.ui.watch

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.settings.SPEEDS
import com.vknxworks.tubectrl.data.yt.Comment
import com.vknxworks.tubectrl.data.yt.Comments
import com.vknxworks.tubectrl.data.yt.Dash
import com.vknxworks.tubectrl.data.yt.Links
import com.vknxworks.tubectrl.data.yt.Text as YtText
import com.vknxworks.tubectrl.data.yt.Watch
import com.vknxworks.tubectrl.player.PlayerState
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.common.ChoiceRows
import com.vknxworks.tubectrl.ui.common.Fmt
import com.vknxworks.tubectrl.ui.common.NetImage
import com.vknxworks.tubectrl.ui.common.VideoRow
import com.vknxworks.tubectrl.ui.common.humanize
import com.vknxworks.tubectrl.ui.components.CtrlBottomSheet
import com.vknxworks.tubectrl.ui.components.GroupRow
import com.vknxworks.tubectrl.ui.nav.LocalNavigator
import com.vknxworks.tubectrl.ui.nav.OpenRequests
import com.vknxworks.tubectrl.ui.nav.SearchRoute
import com.vknxworks.tubectrl.ui.theme.CtrlColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The player's settings: quality, speed, dubbed audio track, sleep timer and sound only. */
@Composable
fun PlayerSettingsSheet(st: PlayerState, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    var page by remember { mutableStateOf("main") }
    CtrlBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            when (page) {
                "quality" -> {
                    val heights = st.streams?.let { Dash.heights(it) }.orEmpty()
                    ChoiceRows(stringResource(R.string.quality), listOf<Int?>(null) + heights, st.heightOverride, label = { h -> if (h == null) ctx.getString(R.string.automatic) else "${h}p" }) {
                        c.player.setQuality(it)
                        onDismiss()
                    }
                }
                "speed" -> ChoiceRows(stringResource(R.string.speed), SPEEDS, st.speed, label = { s -> if (s == 1.0) ctx.getString(R.string.normal) else "${s.toString().removeSuffix(".0")}×" }) {
                    c.player.setSpeed(it)
                    onDismiss()
                }
                "audio" -> {
                    val tracks = st.streams?.let { Dash.audioTracks(it) }.orEmpty()
                    ChoiceRows(stringResource(R.string.audio_track), listOf<String?>(null) + tracks, st.audioTrack, label = { it ?: ctx.getString(R.string.original_audio) }) {
                        c.player.setAudioTrack(it)
                        onDismiss()
                    }
                }
                "sleep" -> ChoiceRows(stringResource(R.string.sleep_timer), listOf(0, 15, 30, 45, 60, 90, -1), if (st.sleepAtEnd) -1 else if (st.sleepAt != null) -2 else 0, label = { m ->
                    when (m) {
                        0 -> ctx.getString(R.string.off)
                        -1 -> ctx.getString(R.string.sleep_end_of_video)
                        else -> ctx.getString(R.string.n_minutes, m)
                    }
                }) {
                    c.player.setSleep(it)
                    onDismiss()
                }
                else -> {
                    Text(stringResource(R.string.player_settings), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
                    if (!st.live && !st.audioOnly) GroupRow(stringResource(R.string.quality), st.heightOverride?.let { "${it}p" } ?: stringResource(R.string.automatic_now, if (st.playingHeight > 0) "${st.playingHeight}p" else "…"), icon = Icons.Outlined.HighQuality, onClick = { page = "quality" })
                    if (!st.live) GroupRow(stringResource(R.string.speed), if (st.speed == 1.0) stringResource(R.string.normal) else "${st.speed}×", icon = Icons.Outlined.Speed, onClick = { page = "speed" })
                    if (st.streams?.let { Dash.audioTracks(it) }?.isNotEmpty() == true) GroupRow(stringResource(R.string.audio_track), st.audioTrack ?: stringResource(R.string.original_audio), icon = Icons.Outlined.RecordVoiceOver, onClick = { page = "audio" })
                    GroupRow(
                        stringResource(R.string.sleep_timer),
                        when {
                            st.sleepAtEnd -> stringResource(R.string.sleep_end_of_video)
                            st.sleepAt != null -> stringResource(R.string.sleep_at, java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(st.sleepAt)))
                            else -> stringResource(R.string.off)
                        },
                        icon = Icons.Outlined.Bedtime,
                        onClick = { page = "sleep" },
                    )
                    if (!st.live) GroupRow(stringResource(R.string.sound_only), stringResource(if (st.audioOnly) R.string.on else R.string.off), icon = Icons.Outlined.Headphones, onClick = {
                        c.player.setAudioOnly(!st.audioOnly)
                        onDismiss()
                    })
                }
            }
        }
    }
}

/** Captions: off, a track (real ones first), or YouTube's translation into your language. */
@Composable
fun CaptionsSheet(st: PlayerState, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val tracks = st.streams?.captions.orEmpty()
    val mine = java.util.Locale.getDefault().language
    CtrlBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(stringResource(R.string.captions), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            GroupRow(stringResource(R.string.off), titleColor = if (st.captionLang == null) CtrlColors.AccentText else CtrlColors.Text, onClick = { c.player.setCaptions(null); onDismiss() })
            for (t in tracks.sortedBy { it.auto }) {
                val sel = st.captionLang?.first == t.lang && st.captionLang.second == null
                GroupRow(t.name.ifEmpty { t.lang }, if (t.auto) stringResource(R.string.auto_generated) else null, titleColor = if (sel) CtrlColors.AccentText else CtrlColors.Text, onClick = { c.player.setCaptions(t.lang to null); onDismiss() })
            }
            val first = tracks.firstOrNull { !it.auto } ?: tracks.firstOrNull()
            if (first != null && tracks.none { it.lang == mine || it.lang.startsWith("$mine-") }) {
                val sel = st.captionLang?.second == mine
                GroupRow(stringResource(R.string.translated_into, java.util.Locale.getDefault().displayLanguage), first.name, titleColor = if (sel) CtrlColors.AccentText else CtrlColors.Text, onClick = { c.player.setCaptions(first.lang to mine); onDismiss() })
            }
        }
    }
}

private val CLOCK = Regex("""(?<![\d:])(\d{1,2}:)?\d{1,2}:\d{2}(?![\d:])""")
private val URL = Regex("""https?://[^\s]+""")
private val TAG = Regex("""(?<![\w#])#[\p{L}\p{N}_]+""")

/** The description with clickable times (seek), links (YouTube's open here) and hashtags (search). */
@Composable
private fun linkified(text: String, onTime: (Long) -> Unit, onUrl: (String) -> Unit, onTag: (String) -> Unit): AnnotatedString {
    val style = TextLinkStyles(SpanStyle(color = CtrlColors.AccentText))
    return remember(text) {
        data class M(val start: Int, val end: Int, val kind: Int, val value: String)
        val ms = (URL.findAll(text).map { M(it.range.first, it.range.last + 1, 1, it.value) } +
            CLOCK.findAll(text).map { M(it.range.first, it.range.last + 1, 0, it.value) } +
            TAG.findAll(text).map { M(it.range.first, it.range.last + 1, 2, it.value) }).sortedBy { it.start }.toList()
        buildAnnotatedString {
            var i = 0
            for (m in ms) {
                if (m.start < i) continue
                append(text.substring(i, m.start))
                val link = LinkAnnotation.Clickable(m.value, style) {
                    when (m.kind) {
                        0 -> YtText.parseClock(m.value)?.let { s -> onTime(s * 1000L) }
                        1 -> onUrl(m.value)
                        else -> onTag(m.value)
                    }
                }
                withLink(link) { append(m.value) }
                i = m.end
            }
            append(text.substring(i))
        }
    }
}

/** "...more": title, channel, views and date, the whole description and the chapters; of the watch page and the Shorts. */
@Composable
fun DescriptionSheet(st: PlayerState, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val nav = LocalNavigator.current
    val v = st.video ?: return
    val w = st.watch
    val desc = w?.description?.ifEmpty { null } ?: st.streams?.description ?: ""
    val chapters = w?.chapters?.ifEmpty { null } ?: Watch.chaptersFromDescription(desc)
    val text = linkified(
        desc,
        onTime = { c.player.seekTo(it); onDismiss() },
        onUrl = { u ->
            when (val t = Links.parse(u)) {
                null -> Actions.openUrl(ctx, u)
                else -> {
                    onDismiss()
                    c.player.setExpanded(false)
                    OpenRequests.pending.value = t
                }
            }
        },
        onTag = { tag -> onDismiss(); c.player.setExpanded(false); nav.navigate(SearchRoute(tag)) },
    )
    CtrlBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        LazyColumn(Modifier.navigationBarsPadding(), contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 24.dp)) {
            item {
                Text(v.title, style = MaterialTheme.typography.titleLarge)
                val channel = w?.channel?.ifEmpty { null } ?: v.channel
                val cid = v.channelId.ifEmpty { w?.channelId ?: "" }
                if (channel.isNotEmpty()) Text(
                    channel,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    color = CtrlColors.Text,
                    modifier = Modifier.fillMaxWidth().then(if (cid.isEmpty()) Modifier else Modifier.clickable { onDismiss(); c.player.setExpanded(false); nav.channel(cid) }).heightIn(min = 48.dp).wrapContentHeight(),
                )
                val meta = listOfNotNull((w?.views ?: v.views)?.let { Fmt.views(ctx, it) }, w?.date?.takeIf { it.isNotEmpty() } ?: Fmt.published(ctx, v).takeIf { it.isNotEmpty() }).joinToString(" · ")
                Text(meta, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, modifier = Modifier.padding(bottom = 8.dp))
                Text(text, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text)
            }
            if (chapters.isNotEmpty()) {
                item { Text(stringResource(R.string.chapters), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp)) }
                items(chapters) { ch ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { c.player.seekTo(ch.startMs); onDismiss() }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (ch.thumbnail != null) {
                            NetImage(listOf(ch.thumbnail), Modifier.width(96.dp).height(54.dp).clip(RoundedCornerShape(8.dp)))
                            Spacer(Modifier.width(12.dp))
                        }
                        Column {
                            Text(ch.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(Fmt.clock(ch.startMs), style = MaterialTheme.typography.bodySmall, color = CtrlColors.AccentText)
                        }
                    }
                }
            }
        }
    }
}

/** Comments, read only: top or newest first, with replies, pinned comments and creator hearts. */
@Composable
fun CommentsSheet(firstToken: String?, count: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var comments by remember(firstToken) { mutableStateOf<List<Comment>>(emptyList()) }
    var next by remember(firstToken) { mutableStateOf<String?>(null) }
    var sorts by remember(firstToken) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var sortIndex by remember(firstToken) { mutableStateOf(0) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var replies by remember { mutableStateOf<Comment?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun load(token: String, reset: Boolean) {
        // Top or Newest tapped: what was still loading for the other one doesn't count any more.
        job?.cancel()
        loading = true
        job = scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Comments.page(token) } }
            ensureActive()
            r.onSuccess { p ->
                comments = if (reset) p.comments else comments + p.comments
                next = p.next
                if (p.sortTokens.isNotEmpty() && sorts.isEmpty()) sorts = p.sortTokens
                error = null
            }.onFailure { error = humanize(ctx, it) }
            loading = false
        }
    }
    LaunchedEffect(firstToken) { firstToken?.let { load(it, true) } }

    CtrlBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        val r = replies
        if (r != null) {
            RepliesView(r, onBack = { replies = null })
            return@CtrlBottomSheet
        }
        Column(Modifier.fillMaxHeight(0.9f)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(listOf(stringResource(R.string.comments), count).filter { it.isNotEmpty() }.joinToString("  "), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Outlined.Close, stringResource(R.string.close)) }
            }
            if (sorts.size >= 2) Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                sorts.forEachIndexed { i, (_, token) ->
                    FilterChip(selected = sortIndex == i, onClick = { sortIndex = i; load(token, true) }, label = { Text(stringResource(if (i == 0) R.string.top else R.string.newest)) })
                }
            }
            when {
                firstToken == null -> Text(stringResource(R.string.comments_off), color = CtrlColors.Muted, modifier = Modifier.padding(24.dp))
                comments.isEmpty() && loading -> Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = CtrlColors.Muted) }
                comments.isEmpty() && error != null -> Text(error!!, color = CtrlColors.Muted, modifier = Modifier.padding(24.dp))
                comments.isEmpty() -> Text(stringResource(R.string.no_comments), color = CtrlColors.Muted, modifier = Modifier.padding(24.dp))
                else -> LazyColumn(Modifier.navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
                    items(comments, key = { it.id.ifEmpty { it.hashCode().toString() } }) { cm -> CommentView(cm, onReplies = { replies = cm }) }
                    next?.let { t -> item(key = "more-$t") { LaunchedEffect(t) { if (!loading) load(t, false) } } }
                }
            }
        }
    }
}

@Composable
private fun RepliesView(parent: Comment, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var list by remember(parent.id) { mutableStateOf<List<Comment>>(emptyList()) }
    var next by remember(parent.id) { mutableStateOf(parent.repliesToken) }
    Column(Modifier.fillMaxHeight(0.9f)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text(stringResource(R.string.back)) }
            Text(stringResource(R.string.replies), style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(Modifier.navigationBarsPadding(), contentPadding = PaddingValues(bottom = 24.dp)) {
            item { CommentView(parent, onReplies = null) }
            items(list, key = { it.id.ifEmpty { it.hashCode().toString() } }) { cm -> Box(Modifier.padding(start = 32.dp)) { CommentView(cm, onReplies = null) } }
            next?.let { t ->
                item(key = "r-$t") {
                    LaunchedEffect(t) {
                        val p = withContext(Dispatchers.IO) { runCatching { Comments.page(t) }.getOrNull() }
                        list = list + p?.comments.orEmpty()
                        next = p?.next?.takeIf { it != t }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommentView(cm: Comment, onReplies: (() -> Unit)?) {
    val ctx = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp)) {
        NetImage(listOfNotNull(cm.avatar), Modifier.size(32.dp).clip(CircleShape))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (cm.pinned) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.PushPin, null, Modifier.size(14.dp), tint = CtrlColors.Muted)
                Text(" " + stringResource(R.string.pinned), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted)
            }
            Text(
                listOf(cm.author, cm.published).filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = if (cm.byCreator) CtrlColors.AccentText else CtrlColors.Muted,
                modifier = if (cm.byCreator) Modifier.clip(RoundedCornerShape(50)).background(CtrlColors.Raised).padding(horizontal = 6.dp) else Modifier,
            )
            Text(cm.text, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Text, modifier = Modifier.padding(top = 2.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                if (cm.likes.isNotEmpty()) Text("👍 ${cm.likes}", style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted)
                if (cm.hearted) {
                    Spacer(Modifier.width(10.dp))
                    Icon(Icons.Filled.Favorite, stringResource(R.string.loved_by_creator), Modifier.size(14.dp), tint = Color(0xFFFF4E45))
                }
                if (onReplies != null && cm.repliesToken != null) {
                    Spacer(Modifier.width(10.dp))
                    TextButton(onClick = onReplies) { Text(if (cm.replyCount.isNotEmpty()) ctx.getString(R.string.n_replies, cm.replyCount) else ctx.getString(R.string.replies), color = CtrlColors.AccentText) }
                }
            }
        }
    }
}

/** The queue: tap to jump, × to take one out. */
@Composable
fun QueueSheet(st: PlayerState, onDismiss: () -> Unit) {
    val c = LocalContext.current.container
    CtrlBottomSheet(onDismissRequest = onDismiss) {
        Text(stringResource(R.string.queue), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        LazyColumn(Modifier.navigationBarsPadding(), contentPadding = PaddingValues(bottom = 16.dp)) {
            itemsIndexed(st.queue, key = { i, v -> "$i-${v.id}" }) { i, v ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { VideoRow(v, onClick = { c.player.jumpTo(i); onDismiss() }, onMenu = null, highlighted = i == st.index) }
                    if (i != st.index) IconButton(onClick = { c.player.removeFromQueue(i) }) { Icon(Icons.Outlined.Close, stringResource(R.string.remove_from_queue)) }
                }
            }
        }
    }
}
