package com.vknxworks.tubectrl.ui.watch

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.ClosedCaptionDisabled
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.FullscreenExit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.ext.SponsorBlock
import com.vknxworks.tubectrl.player.PlayerState
import com.vknxworks.tubectrl.ui.common.Fmt
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * The player with its controls and gestures: tap shows the controls, double-tap a side skips, drag sideways seeks,
 * swipe down minimises, swipe up goes full screen (down again to leave it). Captions, SponsorBlock's skip notice and
 * button, and the error with "Try again" sit on top.
 */
@Composable
fun PlayerBox(st: PlayerState, fullscreen: Boolean, modifier: Modifier, onSettings: () -> Unit, onCaptions: () -> Unit, onFullscreen: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    var visible by remember { mutableStateOf(true) }
    var lastTouch by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var seekPreview by remember { mutableStateOf<Long?>(null) }
    var skipFlash by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(visible, lastTouch, st.playing) {
        if (visible && st.playing) {
            delay(3500)
            visible = false
        }
    }
    LaunchedEffect(skipFlash) {
        if (skipFlash != null) {
            delay(700)
            skipFlash = null
        }
    }
    val step = settings.seekStepSeconds * 1000L
    Box(
        modifier
            .background(Color.Black)
            .pointerInput(st.durationMs, settings.gestures, step) {
                detectTapGestures(
                    onTap = {
                        visible = !visible
                        lastTouch = System.currentTimeMillis()
                    },
                    onDoubleTap = { o ->
                        if (o.x < size.width / 2f) {
                            c.player.seekBy(-step)
                            skipFlash = "−${settings.seekStepSeconds}s"
                        } else {
                            c.player.seekBy(step)
                            skipFlash = "+${settings.seekStepSeconds}s"
                        }
                    },
                )
            }
            .pointerInput(settings.gestures, st.durationMs, fullscreen) {
                if (!settings.gestures) return@pointerInput
                var dx = 0f
                var dy = 0f
                var start = 0L
                detectDragGestures(
                    onDragStart = {
                        dx = 0f
                        dy = 0f
                        start = c.player.player.currentPosition
                    },
                    onDragEnd = {
                        val p = seekPreview
                        if (p != null) {
                            c.player.seekTo(p)
                        } else if (abs(dy) > abs(dx) && abs(dy) > 120) {
                            if (dy > 0) {
                                if (fullscreen) onFullscreen(false) else c.player.setExpanded(false)
                            } else if (!fullscreen) {
                                onFullscreen(true)
                            }
                        }
                        seekPreview = null
                    },
                    onDragCancel = { seekPreview = null },
                ) { change, amount ->
                    change.consume()
                    dx += amount.x
                    dy += amount.y
                    if (abs(dx) > abs(dy) && abs(dx) > 24 && st.durationMs > 0) {
                        // A full width is 90 seconds (or the whole video when shorter).
                        val span = minOf(90_000L, st.durationMs)
                        seekPreview = (start + (dx / size.width * span).toLong()).coerceIn(0, st.durationMs)
                        visible = true
                    }
                }
            },
    ) {
        PlayerSurface(st.videoWidth, st.videoHeight, Modifier.fillMaxSize())
        if (st.audioOnly) {
            com.vknxworks.tubectrl.ui.common.NetImage(listOfNotNull(st.video?.thumbLarge()), Modifier.fillMaxSize(), cropBars = true)
        }
        Captions(st, settings.captionSize)
        if (st.loading || (st.buffering && st.error == null)) CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
        skipFlash?.let { Text(it, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center)) }
        seekPreview?.let { Text(Fmt.clock(it), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.Center).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.6f)).padding(horizontal = 12.dp, vertical = 6.dp)) }
        var botHelp by remember { mutableStateOf(false) }
        if (botHelp) com.vknxworks.tubectrl.ui.components.CtrlAlertDialog(
            onDismissRequest = { botHelp = false },
            title = { Text(stringResource(R.string.bot_check_title)) },
            text = { Text(stringResource(R.string.bot_check_help), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { botHelp = false }) { Text(stringResource(R.string.close)) } },
        )
        // Signed in, and videos aren't fetched with the account yet: offered here, with what it means.
        var askAccount by remember { mutableStateOf(false) }
        val canUseAccount = st.errorBotCheck && c.account.signedIn() && !settings.accountFetch && com.vknxworks.tubectrl.data.yt.YtConfig.jsRunner != null
        if (askAccount) com.vknxworks.tubectrl.ui.components.CtrlAlertDialog(
            onDismissRequest = { askAccount = false },
            title = { Text(stringResource(R.string.account_fetch_title)) },
            text = { Text(stringResource(R.string.account_fetch_body), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = {
                TextButton(onClick = {
                    askAccount = false
                    c.appScope.launch {
                        c.settings.update { it.copy(accountFetch = true) }
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) { c.player.retry() }
                    }
                }) { Text(stringResource(R.string.turn_on)) }
            },
            dismissButton = { TextButton(onClick = { askAccount = false }) { Text(stringResource(R.string.cancel)) } },
        )
        st.error?.let { err ->
            Column(Modifier.align(Alignment.Center).padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                // The video's box is small: a long message gets smaller before it pushes the buttons out, and they wrap.
                Text(
                    err, color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, maxLines = 4, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                    autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MaterialTheme.typography.bodyMedium.fontSize, stepSize = 1.sp),
                )
                @OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.Center) {
                    val small = MaterialTheme.typography.labelLarge.copy(fontSize = MaterialTheme.typography.labelLarge.fontSize * (minOf(LocalDensity.current.fontScale, 1.3f) / LocalDensity.current.fontScale))
                    TextButton(onClick = { c.player.retry() }) { Text(stringResource(R.string.retry), color = Color.White, style = small) }
                    if (canUseAccount) TextButton(onClick = { askAccount = true }) { Text(stringResource(R.string.bot_check_account), color = Color.White, style = small) }
                    if (st.errorBotCheck) TextButton(onClick = { botHelp = true }) { Text(stringResource(R.string.what_you_can_do), color = Color.White, style = small) }
                }
            }
        }
        AnimatedVisibility(visible && st.error == null, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f))) {
                Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (fullscreen) onFullscreen(false) else c.player.setExpanded(false) }) { Icon(Icons.Outlined.ExpandMore, stringResource(R.string.minimise), tint = Color.White) }
                    Text(st.video?.title ?: "", color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    if (st.streams?.captions?.isNotEmpty() == true) IconButton(onClick = onCaptions) {
                        Icon(if (st.captionLang != null) Icons.Outlined.ClosedCaption else Icons.Outlined.ClosedCaptionDisabled, stringResource(R.string.captions), tint = Color.White)
                    }
                    IconButton(onClick = onSettings) { Icon(Icons.Outlined.Settings, stringResource(R.string.player_settings), tint = Color.White) }
                }
                Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                    IconButton(onClick = { c.player.previous() }) { Icon(Icons.Filled.SkipPrevious, stringResource(R.string.previous), tint = Color.White, modifier = Modifier.size(32.dp)) }
                    if (!st.loading && !(st.buffering && st.playing)) IconButton(onClick = { c.player.togglePlay(); lastTouch = System.currentTimeMillis() }, modifier = Modifier.size(64.dp)) {
                        Icon(if (st.ended) Icons.Filled.Replay else if (st.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, stringResource(if (st.playing) R.string.pause else R.string.play), tint = Color.White, modifier = Modifier.size(48.dp))
                    } else Spacer(Modifier.size(64.dp))
                    IconButton(onClick = { c.player.next() }, enabled = st.hasNext) { Icon(Icons.Filled.SkipNext, stringResource(R.string.next), tint = if (st.hasNext) Color.White else Color.White.copy(alpha = 0.3f), modifier = Modifier.size(32.dp)) }
                }
                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TimeAndChapter(st, seekPreview)
                        IconButton(onClick = { onFullscreen(!fullscreen) }) { Icon(if (fullscreen) Icons.Outlined.FullscreenExit else Icons.Outlined.Fullscreen, stringResource(R.string.fullscreen), tint = Color.White) }
                    }
                    if (!st.live) SeekBar(st, settings.sbMarkers, onSeek = { c.player.seekTo(it); lastTouch = System.currentTimeMillis() })
                }
            }
        }
        SponsorOverlays(st)
    }
}

private fun chapterAt(st: PlayerState, pos: Long): String? = st.watch?.chapters?.lastOrNull { it.startMs <= pos }?.title?.takeIf { it.isNotEmpty() }

/** Where the video is, the length and the chapter's name. */
@Composable
private fun RowScope.TimeAndChapter(st: PlayerState, seekPreview: Long?) {
    val progress by LocalContext.current.container.player.progress.collectAsStateWithLifecycle()
    val pos = seekPreview ?: progress.positionMs
    val time = if (st.live) stringResource(R.string.live) else "${Fmt.clock(pos)} / ${Fmt.clock(st.durationMs)}"
    Text(time, color = Color.White, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
    chapterAt(st, pos)?.let { Text(it, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)) }
}

@Composable
private fun BoxScope.Captions(st: PlayerState, size: Int) {
    if (st.captionText.isEmpty()) return
    Text(
        st.captionText,
        color = Color.White,
        fontSize = (16 * size / 100).sp,
        textAlign = TextAlign.Center,
        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp, start = 24.dp, end = 24.dp).clip(RoundedCornerShape(4.dp)).background(Color.Black.copy(alpha = 0.7f)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
private fun BoxScope.SponsorOverlays(st: PlayerState) {
    val c = LocalContext.current.container
    st.notice?.let { n ->
        Row(
            Modifier.align(Alignment.TopCenter).padding(top = 48.dp).clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.75f)).padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(n.text, color = Color.White, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 10.dp))
            if (n.undo != null) TextButton(onClick = { c.player.undoSkip() }) { Text(stringResource(R.string.undo), color = Color(0xFF8AB4F8)) } else Spacer(Modifier.width(12.dp))
        }
    }
    st.offer?.let { s ->
        val label = if (s.action == "poi") stringResource(R.string.sb_jump_highlight) else stringResource(R.string.sb_skip_category, c.player.categoryName(s.category))
        TextButton(
            onClick = { c.player.skipOffer() },
            modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 64.dp, end = 12.dp).clip(RoundedCornerShape(8.dp)).background(Color.Black.copy(alpha = 0.75f)),
        ) { Text(label, color = Color.White) }
    }
}

/** The seek bar: played, buffered, SponsorBlock's coloured segments and the gaps between chapters. */
@Composable
fun SeekBar(st: PlayerState, markers: Boolean, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    val dur = st.durationMs.coerceAtLeast(1)
    val segs = if (markers) st.segments.filter { it.action == "skip" || it.action == "mute" || it.action == "poi" } else emptyList()
    val chapters = st.watch?.chapters.orEmpty()
    // Read while drawing: a new position only redraws the bar.
    val progress = LocalContext.current.container.player.progress.collectAsStateWithLifecycle()
    Canvas(
        Modifier.fillMaxWidth().height(24.dp)
            .pointerInput(dur) {
                detectTapGestures { o -> onSeek((o.x / size.width * dur).toLong()) }
            }
            .pointerInput(dur) {
                detectDragGestures(
                    onDragStart = { o -> dragging = (o.x / size.width).coerceIn(0f, 1f) },
                    onDragEnd = { dragging?.let { onSeek((it * dur).toLong()) }; dragging = null },
                    onDragCancel = { dragging = null },
                ) { change, _ -> dragging = (change.position.x / size.width).coerceIn(0f, 1f) }
            },
    ) {
        val frac = dragging ?: (progress.value.positionMs.toFloat() / dur)
        val y = size.height / 2
        val h = 3.dp.toPx()
        val r = CornerRadius(h / 2)
        drawRoundRect(Color.White.copy(alpha = 0.3f), Offset(0f, y - h / 2), Size(size.width, h), r)
        drawRoundRect(Color.White.copy(alpha = 0.5f), Offset(0f, y - h / 2), Size(size.width * (progress.value.bufferedMs.toFloat() / dur).coerceIn(0f, 1f), h), r)
        drawRoundRect(Color(0xFFFF0000), Offset(0f, y - h / 2), Size(size.width * frac.coerceIn(0f, 1f), h), r)
        for (s in segs) {
            val x0 = size.width * s.startMs / dur
            val w = if (s.action == "poi") 3.dp.toPx() else size.width * (s.endMs - s.startMs) / dur
            drawRect(Color(0xFF000000.toInt() or SponsorBlock.color(s.category)), Offset(x0, y - h / 2), Size(w.coerceAtLeast(2f), h))
        }
        for (ch in chapters.drop(1)) {
            val x = size.width * ch.startMs / dur
            drawRect(Color.Black, Offset(x - 1.dp.toPx(), y - h / 2), Size(2.dp.toPx(), h))
        }
        drawCircle(Color(0xFFFF0000), radius = if (dragging != null) 8.dp.toPx() else 6.dp.toPx(), center = Offset(size.width * frac.coerceIn(0f, 1f), y))
    }
}

