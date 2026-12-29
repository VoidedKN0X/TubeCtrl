package com.vknxworks.tubectrl.player

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Looper
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import com.vknxworks.tubectrl.AppContainer
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.data.ext.Ryd
import com.vknxworks.tubectrl.data.ext.SponsorBlock
import com.vknxworks.tubectrl.data.ext.SponsorBlock.Segment
import com.vknxworks.tubectrl.data.yt.Captions
import com.vknxworks.tubectrl.data.yt.Clients
import com.vknxworks.tubectrl.data.yt.Dash
import com.vknxworks.tubectrl.data.yt.Me
import com.vknxworks.tubectrl.data.yt.PlayerApi
import com.vknxworks.tubectrl.data.yt.Streams
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.data.yt.Watch
import com.vknxworks.tubectrl.data.yt.InnerTube
import com.vknxworks.tubectrl.data.yt.WatchInfo
import com.vknxworks.tubectrl.ui.common.humanize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream

/** A short message over the video ("Skipped: Sponsor  Undo"). */
data class Notice(val text: String, val undo: Segment? = null, val until: Long)

enum class Mode { Video, Short }

/** Everything the watch page, the mini player, the notification and the Shorts screen show. */
data class PlayerState(
    val video: Video? = null,
    val mode: Mode = Mode.Video,
    val streams: Streams? = null,
    val watch: WatchInfo? = null,
    val votes: Ryd.Votes? = null,
    val segments: List<Segment> = emptyList(),
    val loading: Boolean = false,
    val error: String? = null,
    /** The error is YouTube's bot check: the screen offers what you can do about it. */
    val errorBotCheck: Boolean = false,
    val notice: Notice? = null,
    /** A segment offered with a button (manual skip, or the highlight). */
    val offer: Segment? = null,
    val captionText: String = "",
    /** (language, translate-to) or null when captions are off. */
    val captionLang: Pair<String, String?>? = null,
    val audioOnly: Boolean = false,
    val speed: Double = 1.0,
    val heightOverride: Int? = null,
    val audioTrack: String? = null,
    val playingHeight: Int = 0,
    val sleepAt: Long? = null,
    val sleepAtEnd: Boolean = false,
    val queue: List<Video> = emptyList(),
    val index: Int = 0,
    val autoplay: Boolean = true,
    val playing: Boolean = false,
    val buffering: Boolean = false,
    /** The first picture of this video is on screen (until then a Short keeps showing its still). */
    val firstFrame: Boolean = false,
    val ended: Boolean = false,
    val durationMs: Long = 0,
    val videoWidth: Int = 16,
    val videoHeight: Int = 9,
    /** The watch page is open (else the mini player shows). */
    val expanded: Boolean = false,
    val fullscreen: Boolean = false,
) {
    val live get() = streams?.live == true
    val hasNext get() = index + 1 < queue.size || (autoplay && relatedNext() != null)

    fun relatedNext(): Video? {
        val played = queue.map { it.id }.toSet()
        return watch?.related?.firstOrNull { it.id !in played && !it.live && !it.short }
    }
}

/** Where playback is. Apart from [PlayerState], as it changes four times a second: only the time and the seek bar redraw. */
data class Progress(val positionMs: Long = 0, val bufferedMs: Long = 0)

/**
 * An address YouTube refuses (403, 410) is not tried over and over with growing pauses: one quick second try, then the
 * player gives up on it at once and [PlayerController] asks YouTube for fresh addresses. Everything else as Media3 does it.
 */
private object RefusedFast : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(info: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        val code = (info.exception as? HttpDataSource.InvalidResponseCodeException)?.responseCode
        return if ((code == 403 || code == 410) && info.errorCount > 1) C.TIME_UNSET else super.getRetryDelayMsFor(info)
    }
}

/**
 * The one player (Media3's ExoPlayer) and what TubeCtrl does around it, as TubeCtrl for Linux's player: the queue
 * and autoplay, resume positions, SponsorBlock (skip, offer, mute, highlight, Undo), Return YouTube Dislike, the
 * watch page details, captions, the sleep timer, quality, sound only and dubbed tracks, and the watchdog (expired
 * addresses are renewed, a stuck start is retried, then with fresh addresses from YouTube, never an endless
 * spinner). Runs on the main thread; YouTube is asked on IO threads.
 */
class PlayerController(private val app: Context, private val c: AppContainer) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlayerState())
    val state: StateFlow<PlayerState> = _state.asStateFlow()
    private val _progress = MutableStateFlow(Progress())
    val progress: StateFlow<Progress> = _progress.asStateFlow()

    /** Changes when a new engine replaces the old one (video surfaces attach to the new one). */
    val engine = MutableStateFlow(0)

    /** Fires the Ctrl easter egg (every 100th skipped segment). */
    val milestones = MutableStateFlow<Long?>(null)

    private var exoPlayer: ExoPlayer? = null
    private var sessionPlayerCache: Player? = null
    private var loadGen = 0L
    private var tickJob: Job? = null
    private val skipped = HashSet<String>()
    private var shownFullLabel = false
    private var mutedBySegment = false
    private var captions: Captions.Track? = null
    private var recoveries = 0
    private var reresolved = 0
    private var softwareOnly = false
    private var marked = false
    // Reports to your YouTube account (only with "Sync watch history with YouTube" on): one id per playback, the
    // tracking addresses asked once per video, the last report's time.
    private var cpn = Me.newCpn()
    private var tracking: Me.Tracking? = null
    private var lastReport = 0L
    private val reportLock = kotlinx.coroutines.sync.Mutex()
    private var lastSaved = 0L
    private var startedAt = 0L

    private fun now() = System.currentTimeMillis()

    /** The playback log (only while "Save playback diagnostics" is on). */
    val diag = Diag(app) { c.settings.settings.value.playbackDiagnostics }

    // ------------------------------------------------------------------ the engine

    val player: ExoPlayer
        get() = exoPlayer ?: createPlayer().also { exoPlayer = it }

    /** The player the media session (notification, lock screen, headset) sees: next and previous go to the queue. */
    val sessionPlayer: Player
        get() = sessionPlayerCache ?: object : ForwardingPlayer(player) {
            override fun getAvailableCommands(): Player.Commands = super.getAvailableCommands().buildUpon()
                .add(Player.COMMAND_SEEK_TO_NEXT).add(Player.COMMAND_SEEK_TO_PREVIOUS)
                .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM).add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM).build()

            override fun isCommandAvailable(command: Int): Boolean = when (command) {
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> _state.value.hasNext
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> true
                else -> super.isCommandAvailable(command)
            }

            override fun seekToNext() = next()
            override fun seekToNextMediaItem() = next()
            override fun seekToPrevious() = previous()
            override fun seekToPreviousMediaItem() = previous()
            override fun hasNextMediaItem() = _state.value.hasNext
            override fun hasPreviousMediaItem() = true
            override fun stop() = this@PlayerController.stop()
        }.also { sessionPlayerCache = it }

    private fun createPlayer(): ExoPlayer {
        check(Looper.myLooper() == Looper.getMainLooper())
        val software = softwareOnly || !c.settings.settings.value.hwDecoding
        val selector = if (software) {
            MediaCodecSelector { mime, secure, tunneling -> MediaCodecUtil.getDecoderInfos(mime, secure, tunneling).filter { it.softwareOnly } }
        } else {
            MediaCodecSelector.DEFAULT
        }
        val renderers = DefaultRenderersFactory(app).setEnableDecoderFallback(true).setMediaCodecSelector(selector)
        val p = ExoPlayer.Builder(app, renderers)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setAudioAttributes(androidx.media3.common.AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), true)
            .build()
        p.addListener(object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                refresh()
                ensureTicking()
                if (playbackState == Player.STATE_ENDED) onEnded()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) = refresh()

            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                refresh()
                // Paused: where you are goes to your account now (another device can continue from here).
                if (!playWhenReady && marked) reportWatched()
                ensureTicking()
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    _state.update { it.copy(videoWidth = (videoSize.width * videoSize.pixelWidthHeightRatio).toInt(), videoHeight = videoSize.height, playingHeight = minOf(videoSize.width, videoSize.height)) }
                }
            }

            override fun onRenderedFirstFrame() = _state.update { it.copy(firstFrame = true) }

            override fun onPlayerError(error: PlaybackException) = onError(error)
        })
        return p
    }

    /** A new engine (after the hardware decoder hung, or the decoding setting changed). */
    private fun replacePlayer() {
        val old = exoPlayer ?: return
        exoPlayer = null
        sessionPlayerCache = null
        old.release()
        engine.value++
        PlaybackService.playerReplaced(app)
    }

    // ------------------------------------------------------------------ what plays

    fun play(v: Video, startS: Int? = null) = playList(listOf(v), 0, startS)

    fun playList(list: List<Video>, index: Int, startS: Int? = null) {
        if (list.isEmpty()) return
        val s = c.settings.settings.value
        _state.update {
            it.copy(
                queue = list, index = index.coerceIn(0, list.size - 1), mode = Mode.Video, expanded = true, autoplay = s.autoplayNext,
                audioOnly = if (it.mode == Mode.Video && it.video != null) it.audioOnly else s.audioOnly,
                speed = if (it.video == null || it.mode == Mode.Short) s.defaultSpeed else it.speed,
            )
        }
        load(list[index.coerceIn(0, list.size - 1)], startS?.let { it * 1000L })
    }

    /** A Short in the Shorts player (loops unless [onShortEnd] goes on, no history entry, nothing resumed). */
    fun playShort(v: Video) {
        _state.update { it.copy(queue = listOf(v), index = 0, mode = Mode.Short, expanded = false, audioOnly = false, speed = 1.0, fullscreen = false) }
        load(v, 0)
    }

    /** The next Short's addresses, asked while the current one plays, so it starts sooner when you swipe. */
    private var aheadStreams: Pair<String, Deferred<Result<Streams>>>? = null

    fun prepareShort(id: String) {
        if (aheadStreams?.first == id || _state.value.mode != Mode.Short || _state.value.video?.id == id) return
        aheadStreams?.second?.cancel()
        aheadStreams = id to scope.async(Dispatchers.IO) { runCatching { PlayerApi.streams(id, app.getString(R.string.no_streams)) } }
    }

    /** The next Short [id] can be gone to at the end of this one: not without a connection. */
    fun shortReachable(id: String): Boolean {
        if (app.getSystemService(ConnectivityManager::class.java).activeNetwork == null) return false
        val (asked, answer) = aheadStreams ?: return true.also { prepareShort(id) }
        if (asked != id || !answer.isCompleted || answer.isCancelled) return true
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        val e = answer.getCompleted().exceptionOrNull() ?: return true
        // YouTube's own "can't be played" is for its page to show. No answer: asked again, for the next end.
        if (generateSequence(e) { it.cause }.none { it is java.io.IOException }) return true
        aheadStreams = null
        prepareShort(id)
        return false
    }

    /**
     * What happens when a Short has played to its end while auto-scroll may go on to the next one; null: it repeats.
     * Whoever sets this calls [repeatShort] when it stays.
     */
    var onShortEnd: (() -> Unit)? = null
        set(value) {
            field = value
            if (_state.value.mode != Mode.Short) return
            exoPlayer?.repeatMode = if (value == null) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            if (value == null) repeatShort()
        }

    /** The Short that is over plays again. */
    fun repeatShort() {
        val p = exoPlayer ?: return
        if (_state.value.mode == Mode.Short && p.playbackState == Player.STATE_ENDED) p.seekTo(0)
    }

    fun enqueue(v: Video, next: Boolean) {
        val st = _state.value
        if (st.video == null) {
            play(v)
            return
        }
        val q = st.queue.toMutableList()
        if (next) q.add((st.index + 1).coerceAtMost(q.size), v) else q.add(v)
        _state.update { it.copy(queue = q) }
    }

    fun setExpanded(on: Boolean) = _state.update { it.copy(expanded = on, fullscreen = if (on) it.fullscreen else false) }
    fun setFullscreen(on: Boolean) = _state.update { it.copy(fullscreen = on) }
    fun setAutoplay(on: Boolean) = _state.update { it.copy(autoplay = on) }

    private fun load(v: Video, startMs: Long?) {
        val gen = ++loadGen
        val st = _state.value
        val same = st.video?.id == v.id
        if (!same) {
            reportWatched()
            marked = false
            tracking = null
            cpn = Me.newCpn()
            savePosition()
            skipped.clear()
            shownFullLabel = false
            captions = null
            recoveries = 0
            reresolved = 0
            _state.update {
                it.copy(streams = null, watch = null, votes = null, segments = emptyList(), captionText = "", audioTrack = null, heightOverride = null, durationMs = 0, playingHeight = 0, firstFrame = false)
            }
            _progress.value = Progress()
        }
        _state.update { it.copy(video = v, notice = null, offer = null, loading = true, error = null, errorBotCheck = false, ended = false) }
        if (_state.value.mode == Mode.Video) c.watched(v)
        val lib = c.library.library.value
        // Your YouTube account's position (from the list the video was opened from) when this phone has none of its
        // own, or when YouTube's changed since TubeCtrl last looked: then you watched further on another device.
        val resume = if (_state.value.mode == Mode.Short) 0L else startMs
            ?: accountResume(v)?.takeIf { v.id !in lib.positions || lib.remoteChanged(v.id, v.watchedPercent) }
            ?: lib.resumePosition(v.id)
        player.stop()
        // A new video plays; from here on only you (or the sleep timer) decide, also while it still loads.
        player.playWhenReady = true
        ensureTicking()
        scope.launch {
            val ahead = aheadStreams?.takeIf { it.first == v.id }?.second
            if (ahead == null) aheadStreams?.second?.cancel()
            aheadStreams = null
            val r = ahead?.await()?.takeIf { it.isSuccess } ?: withContext(Dispatchers.IO) { runCatching { PlayerApi.streams(v.id, app.getString(R.string.no_streams)) } }
            if (gen != loadGen) return@launch
            r.onSuccess { start(it, resume ?: 0, gen) }
                .onFailure { e -> _state.update { it.copy(loading = false, error = humanize(app, e), errorBotCheck = (e as? com.vknxworks.tubectrl.data.yt.YtException)?.botCheck == true) } }
        }
        if (!same) fetchExtras(v.id, gen)
    }

    private fun metered(): Boolean = runCatching { (app.getSystemService(ConnectivityManager::class.java)).isActiveNetworkMetered }.getOrDefault(false)

    private fun start(s: Streams, startMs: Long, gen: Long) {
        // Fill in what the list didn't know (a link, an import).
        val v0 = _state.value.video ?: return
        val v = v0.copy(
            title = v0.title.ifEmpty { s.title },
            channel = v0.channel.ifEmpty { s.author },
            channelId = v0.channelId.ifEmpty { s.channelId },
            durationS = v0.durationS ?: s.lengthS.takeIf { it > 0 },
            live = s.live,
        )
        _state.update { it.copy(video = v, streams = s) }
        if (_state.value.mode == Mode.Video) c.watched(v)
        if (s.upcoming && s.formats.isEmpty() && s.hls == null) {
            _state.update { it.copy(loading = false, error = app.getString(R.string.not_started)) }
            return
        }
        val p = c.settings.settings.value
        val st = _state.value
        val maxH = st.heightOverride ?: p.maxHeight(metered())
        val ua = Clients.userAgentOf(s.source).ifEmpty { com.vknxworks.tubectrl.data.yt.Http.WEB_UA }
        val ds = DefaultHttpDataSource.Factory().setUserAgent(ua).setAllowCrossProtocolRedirects(true).setConnectTimeoutMs(10_000).setReadTimeoutMs(20_000)
        val meta = MediaMetadata.Builder()
            .setTitle(v.title)
            .setArtist(v.channel)
            .setArtworkUri(Uri.parse(v.thumbLarge()))
            .build()
        val item = MediaItem.Builder().setMediaId(v.id).setMediaMetadata(meta)
        val source: MediaSource? = if (s.live && s.hls != null) {
            HlsMediaSource.Factory(ds).createMediaSource(item.setUri(s.hls).build())
        } else {
            val choice = Dash.choose(s, maxH, p.codec, st.audioOnly, st.audioTrack, exact = st.heightOverride != null)
            diag.log("load", "client=${s.source}${PlayerApi.lastAccountNote.takeIf { it.isNotEmpty() && it != "account" }?.let { " account=$it" } ?: ""} video=${choice.video?.let { "${it.itag} ${it.codecs} ${it.width}x${it.height}@${it.fps}" } ?: "none"} audio=${choice.audio?.let { "${it.itag} ${it.codecs}" } ?: "none"} limit=${maxH}p software=${softwareOnly || !p.hwDecoding} start=${startMs / 1000}s")
            when (val src = Dash.source(s, choice)) {
                is Dash.Source.Manifest -> {
                    val manifest = DashManifestParser().parse(Uri.parse("https://www.youtube.com/"), ByteArrayInputStream(src.xml.toByteArray()))
                    DashMediaSource.Factory(ds).setLoadErrorHandlingPolicy(RefusedFast).createMediaSource(manifest, item.setUri("https://www.youtube.com/watch?v=${v.id}").build())
                }
                is Dash.Source.File -> ProgressiveMediaSource.Factory(ds).setLoadErrorHandlingPolicy(RefusedFast).createMediaSource(item.setUri(src.url).build())
                null -> s.hls?.let { HlsMediaSource.Factory(ds).createMediaSource(item.setUri(it).build()) }
            }
        }
        if (source == null) {
            _state.update { it.copy(loading = false, error = app.getString(R.string.no_streams)) }
            return
        }
        val exo = player
        exo.setMediaSource(source, if (s.live) C.TIME_UNSET else startMs)
        exo.repeatMode = if (st.mode == Mode.Short && onShortEnd == null) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
        exo.playbackParameters = PlaybackParameters(if (s.live) 1f else st.speed.toFloat())
        exo.prepare()
        startedAt = now()
        _state.update { it.copy(loading = false) }
        PlaybackService.start(app)
        // Captions as set (or as chosen for the previous video).
        if (_state.value.captionLang == null) pickCaption(s)?.let { ch -> _state.update { it.copy(captionLang = ch) } }
        loadCaptions(gen)
    }

    /** SponsorBlock segments, Return YouTube Dislike votes and the watch page details, side by side. */
    private fun fetchExtras(id: String, gen: Long) {
        val p = c.settings.settings.value
        if (p.sbEnabled) scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { SponsorBlock.segments(id) } }
            if (gen == loadGen) r.onSuccess { s -> _state.update { it.copy(segments = s) } }
        }
        if (p.rydEnabled) scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Ryd.votes(id) } }
            if (gen == loadGen) r.getOrNull()?.let { v -> _state.update { it.copy(votes = v) } }
        }
        scope.launch {
            val mine = InnerTube.watchHasAccount() && c.account.account.value != null
            val r = withContext(Dispatchers.IO) { runCatching { Watch.info(id) } }
            if (mine) r.onSuccess { w -> c.ratings.said(id, w.myRating) }
            if (gen == loadGen) r.onSuccess { w -> _state.update { it.copy(watch = w) } }
        }
    }

    /** The caption track to start with: your language (or the one set), real ones first; null when off. */
    private fun pickCaption(s: Streams): Pair<String, String?>? {
        val p = c.settings.settings.value
        if (p.captions.isEmpty() || s.captions.isEmpty()) return null
        val want = if (p.captions == "auto") java.util.Locale.getDefault().language else p.captions
        val usable = s.captions.filter { p.captionsAuto || !it.auto }
        usable.firstOrNull { it.lang == want || it.lang.startsWith("$want-") }?.let { return it.lang to null }
        // Not in your language: YouTube's translation of the first real track.
        return usable.firstOrNull()?.let { it.lang to want }
    }

    private fun loadCaptions(gen: Long) {
        captions = null
        _state.update { it.copy(captionText = "") }
        val (lang, translate) = _state.value.captionLang ?: return
        val tracks = _state.value.streams?.captions ?: return
        val track = tracks.firstOrNull { it.lang == lang } ?: tracks.firstOrNull { it.lang.startsWith(lang) } ?: return
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { Captions.fetch(track.url, translate) } }
            if (gen == loadGen) {
                captions = r.getOrNull()
                ensureTicking()
            }
        }
    }

    /** Captions in [lang] (translated into the second), or off with null. */
    fun setCaptions(choice: Pair<String, String?>?) {
        _state.update { it.copy(captionLang = choice) }
        loadCaptions(loadGen)
    }

    /** Reloads the same video where it is (another quality, sound only, another audio track). */
    private fun reloadHere() {
        val s = _state.value.streams ?: return
        start(s, player.currentPosition, loadGen)
    }

    fun setAudioOnly(on: Boolean) {
        if (_state.value.audioOnly == on) return
        _state.update { it.copy(audioOnly = on) }
        if (!_state.value.live) reloadHere()
    }

    fun setQuality(height: Int?) {
        _state.update { it.copy(heightOverride = height) }
        reloadHere()
    }

    fun setAudioTrack(track: String?) {
        _state.update { it.copy(audioTrack = track) }
        reloadHere()
    }

    fun setSpeed(s: Double) {
        _state.update { it.copy(speed = s) }
        if (!_state.value.live) player.playbackParameters = PlaybackParameters(s.toFloat())
    }

    fun togglePlay() {
        val p = player
        if (p.playbackState == Player.STATE_ENDED) {
            p.seekTo(0)
            p.play()
        } else {
            p.playWhenReady = !p.playWhenReady
        }
        refresh()
    }

    fun setPlaying(on: Boolean) {
        player.playWhenReady = on
        refresh()
    }

    fun seekTo(ms: Long) {
        player.seekTo(ms.coerceAtLeast(0))
        refresh()
        ensureTicking()
    }

    fun seekBy(delta: Long) {
        val d = player.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        seekTo((player.currentPosition + delta).coerceIn(0, d))
    }

    fun next() {
        val st = _state.value
        val i = st.index + 1
        val nextVideo = st.queue.getOrNull(i)
        if (nextVideo != null) {
            _state.update { it.copy(index = i) }
            load(nextVideo, null)
        } else {
            val r = st.relatedNext() ?: return
            _state.update { it.copy(queue = it.queue + r, index = i) }
            load(r, null)
        }
    }

    fun previous() {
        val st = _state.value
        if (player.currentPosition > 5_000 || st.index == 0) {
            seekTo(0)
            return
        }
        val v = st.queue.getOrNull(st.index - 1) ?: return
        _state.update { it.copy(index = st.index - 1) }
        load(v, null)
    }

    fun jumpTo(i: Int) {
        val v = _state.value.queue.getOrNull(i) ?: return
        _state.update { it.copy(index = i) }
        load(v, null)
    }

    fun removeFromQueue(i: Int) {
        val st = _state.value
        if (i == st.index || i !in st.queue.indices) return
        _state.update { it.copy(queue = it.queue.filterIndexed { j, _ -> j != i }, index = if (i < it.index) it.index - 1 else it.index) }
    }

    private fun onEnded() {
        val st = _state.value
        if (st.mode == Mode.Short) {
            onShortEnd?.invoke() ?: repeatShort()
            return
        }
        savePosition()
        if (st.sleepAtEnd) {
            _state.update { it.copy(sleepAt = null, sleepAtEnd = false) }
            return
        }
        if (st.index + 1 < st.queue.size || st.autoplay) {
            scope.launch {
                delay(600)
                if (player.playbackState == Player.STATE_ENDED) next()
            }
        }
    }

    fun retry() {
        val v = _state.value.video ?: return
        reresolved = 0
        recoveries = 0
        val pos = player.currentPosition
        replacePlayer()
        load(v, pos)
    }

    private fun onError(e: PlaybackException) {
        val v = _state.value.video ?: return
        diag.log("error", "code=${e.errorCodeName} reresolved=$reresolved software=$softwareOnly recoveries=$recoveries")
        val pos = player.currentPosition
        val http = e.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        val decoder = e.errorCode in PlaybackException.ERROR_CODE_DECODER_INIT_FAILED..PlaybackException.ERROR_CODE_DECODING_RESOURCES_RECLAIMED
        when {
            // Expired or refused addresses: fresh ones from YouTube (the same ones would only be refused again).
            http && reresolved < 3 -> {
                reresolved++
                // Refused again with fresh addresses: another of YouTube's clients first.
                val avoid = if (reresolved > 1) _state.value.streams?.source else null
                _state.update { it.copy(streams = null) }
                scope.launch {
                    val gen = loadGen
                    val r = withContext(Dispatchers.IO) { runCatching { PlayerApi.streams(v.id, avoid = avoid) } }
                    if (gen != loadGen) return@launch
                    r.onSuccess { start(it, pos, gen) }.onFailure { err -> _state.update { it.copy(error = humanize(app, err), errorBotCheck = (err as? com.vknxworks.tubectrl.data.yt.YtException)?.botCheck == true) } }
                }
            }
            decoder && !softwareOnly -> {
                // The hardware decoder gave up: software decoding from now on, where it was.
                softwareOnly = true
                val play = player.playWhenReady
                replacePlayer()
                player.playWhenReady = play
                _state.value.streams?.let { start(it, pos, loadGen) }
            }
            recoveries < 2 -> {
                recoveries++
                _state.update { it.copy(notice = Notice(app.getString(R.string.stuck_restarting), null, now() + 4000)) }
                _state.value.streams?.let { start(it, pos, loadGen) }
            }
            else -> _state.update { it.copy(error = app.getString(R.string.stuck_error)) }
        }
    }

    /** Skips the offered segment (the button), or jumps to the highlight. */
    fun skipOffer() {
        val s = _state.value.offer ?: return
        if (s.action == "poi") {
            seekTo(s.startMs)
        } else {
            seekTo(s.endMs)
            countSkip(s)
        }
        skipped += s.uuid
        _state.update { it.copy(offer = null) }
    }

    /** Undo of an automatic skip: back to the segment's start; it isn't skipped again. */
    fun undoSkip() {
        val s = _state.value.notice?.undo ?: return
        skipped += s.uuid
        seekTo(s.startMs)
        _state.update { it.copy(notice = null) }
    }

    private fun countSkip(s: Segment) {
        val ms = s.endMs - s.startMs
        c.library.update { it.countSkip(ms) }
        val n = c.library.library.value.stats.sbSkips
        if (n > 0 && n % 100 == 0L) milestones.value = n
        if (c.settings.settings.value.sbCountSkips) scope.launch(Dispatchers.IO) { SponsorBlock.countSkip(s.uuid) }
    }

    fun categoryName(cat: String): String = CATEGORY_NAMES[cat]?.let { app.getString(it) } ?: cat

    /** SponsorBlock at the current position: skip, offer a button, mute, or leave alone. */
    private fun sponsorBlock(pos: Long, playing: Boolean) {
        val p = c.settings.settings.value
        val segs = _state.value.segments
        if (segs.isEmpty()) return
        // The whole video is labelled (sponsored, exclusive access): said once at the start.
        if (!shownFullLabel) {
            segs.firstOrNull { it.action == "full" && p.sbAction(it.category) != "off" }?.let { full ->
                shownFullLabel = true
                _state.update { it.copy(notice = Notice(app.getString(R.string.sb_whole_video, categoryName(full.category)), null, now() + 5000)) }
            }
        }
        var offer: Segment? = null
        var mute = false
        for (s in segs) {
            val action = p.sbAction(s.category)
            if (action == "off" || action == "show" || s.action == "full" || s.action == "chapter") continue
            if (s.endMs - s.startMs < p.sbMinMs && s.action != "poi") continue
            if (s.action == "poi") {
                // The highlight: offered in the first seconds, until you're past it.
                if (pos < 15_000 && pos < s.startMs && s.uuid !in skipped) offer = s
                continue
            }
            if (!s.contains(pos)) continue
            if (s.action == "mute") {
                mute = true
                continue
            }
            val done = s.uuid in skipped
            when {
                (action == "auto" || action == "auto_once") && !done && playing -> {
                    val d = player.duration
                    player.seekTo(if (d > 0) minOf(s.endMs, d) else s.endMs)
                    if (action == "auto_once") skipped += s.uuid
                    countSkip(s)
                    if (p.sbNotice) _state.update { it.copy(notice = Notice(app.getString(R.string.sb_skipped, categoryName(s.category)), s, now() + 5000)) }
                    return
                }
                action == "manual" && !done -> offer = s
            }
        }
        if (mute != mutedBySegment) {
            mutedBySegment = mute
            player.volume = if (mute) 0f else 1f
        }
        if (_state.value.offer != offer) _state.update { it.copy(offer = offer) }
    }

    private fun refresh() {
        val p = exoPlayer ?: return
        _state.update {
            it.copy(
                playing = p.playWhenReady && p.playbackState != Player.STATE_ENDED,
                buffering = p.playbackState == Player.STATE_BUFFERING,
                ended = p.playbackState == Player.STATE_ENDED,
                durationMs = p.duration.takeIf { d -> d != C.TIME_UNSET && d > 0 } ?: 0,
            )
        }
        _progress.value = Progress(p.currentPosition.coerceAtLeast(0), p.bufferedPosition.coerceAtLeast(0))
    }

    /** Paused or over, with nothing left to time: no need to wake up four times a second. Playing, seeking or a new video starts it again. */
    private fun atRest(): Boolean {
        val st = _state.value
        val p = exoPlayer ?: return true
        return !st.loading && st.notice == null && st.sleepAt == null && (!p.playWhenReady || p.playbackState == Player.STATE_ENDED || st.error != null)
    }

    private fun ensureTicking() {
        if (tickJob?.isActive == true) return
        tickJob = scope.launch {
            while (isActive) {
                delay(250)
                tick()
                if (atRest()) break
            }
        }
    }

    private fun tick() {
        val st = _state.value
        if (st.video == null) return
        refresh()
        val p = exoPlayer ?: return
        val playing = p.playWhenReady && p.playbackState == Player.STATE_READY
        watchdog()
        sponsorBlock(p.currentPosition, playing)
        captions?.let { t ->
            val text = t.at(p.currentPosition)
            if (text != _state.value.captionText) _state.update { it.copy(captionText = text) }
        }
        if (_state.value.notice?.let { now() > it.until } == true) _state.update { it.copy(notice = null) }
        st.sleepAt?.let { at ->
            if (now() >= at) {
                _state.update { it.copy(sleepAt = null) }
                p.pause()
                sleepFired.value = now()
            }
        }
        if (now() - lastSaved > 5000 && playing) savePosition()
        // Signed in: in your account's history once it really plays.
        if (playing && p.currentPosition > 10_000 && (!marked || now() - lastReport > REPORT_MS)) reportWatched()
    }

    /** The sleep timer paused playback (the screen says so). */
    val sleepFired = MutableStateFlow<Long?>(null)

    /** A start that never got going (no length known after a while): once more, then with fresh addresses. */
    private fun watchdog() {
        val st = _state.value
        val p = exoPlayer ?: return
        if (st.loading || st.error != null || st.streams == null || st.live) return
        val waiting = p.playWhenReady && p.playbackState == Player.STATE_BUFFERING && p.duration == C.TIME_UNSET
        if (waiting && startedAt > 0 && now() - startedAt > START_MS) {
            startedAt = now()
            diag.log("watchdog", "reason=never-started step=$recoveries")
            when (recoveries) {
                0 -> {
                    recoveries++
                    st.streams.let { start(it, p.currentPosition, loadGen) }
                }
                1 -> {
                    recoveries++
                    reresolved = 0
                    st.video?.let { load(it, p.currentPosition) }
                }
                else -> _state.update { it.copy(error = app.getString(R.string.stuck_error)) }
            }
        }
    }

    /** Where your YouTube account says you were (from the list the video was opened from), when history sync is on and this phone has no position of its own. */
    private fun accountResume(v: Video): Long? {
        if (!c.account.signedIn() || !c.settings.settings.value.ytHistorySync) return null
        return resumeFromPercent(v.watchedPercent, v.durationS)
    }

    /** Tells your YouTube account how far you watched: the first time also that you started. */
    private fun reportWatched() {
        val st = _state.value
        // Never unless you turned it on, never signed out, never for Shorts or live streams.
        if (!c.account.signedIn() || !c.settings.settings.value.ytHistorySync || st.mode != Mode.Video || st.live) return
        val v = st.video ?: return
        val p = exoPlayer ?: return
        if (p.currentPosition <= 0) return
        val first = !marked
        marked = true
        lastReport = now()
        val pos = p.currentPosition / 1000.0
        val len = maxOf(p.duration, p.currentPosition) / 1000.0
        val id = cpn
        scope.launch(Dispatchers.IO) {
            // One after the other, so "started" never arrives after "this far".
            reportLock.lock()
            try {
                runCatching {
                    // The addresses to report to: the ones that came with the video when it was fetched with your
                    // account, else asked once per video with the sign-in (that request fetches no streams).
                    val t = tracking?.takeIf { it.videoId == v.id }
                        ?: st.streams?.tracking?.takeIf { it.videoId == v.id }?.also { tracking = it }
                        ?: Me.tracking(v.id)?.also { tracking = it } ?: return@runCatching
                    // What YouTube now has for this video: the next look at your YouTube history compares with it.
                    if (Me.report(t, id, pos, len, first)) c.library.update { it.reported(v.id, (pos * 1000).toLong(), (len * 1000).toLong()) }
                }
            } finally {
                reportLock.unlock()
            }
        }
    }

    private fun savePosition() {
        lastSaved = now()
        val st = _state.value
        if (st.mode == Mode.Short || st.live) return
        val v = st.video ?: return
        val p = exoPlayer ?: return
        if (p.duration > 0 && c.settings.settings.value.resume) {
            val pos = p.currentPosition
            val dur = p.duration
            c.library.update { it.savePosition(v.id, pos, dur) }
        }
    }

    /** Sleep timer: minutes from now, or at the end of this video (-1), or off (0). */
    fun setSleep(minutes: Int) {
        _state.update { it.copy(sleepAtEnd = minutes < 0, sleepAt = if (minutes > 0) now() + minutes * 60_000L else null) }
        ensureTicking()
    }

    /** Pauses when TubeCtrl goes to the background without background playback (as on Linux without Premium). */
    fun pauseForBackground() {
        if (_state.value.video == null) return
        savePosition()
        if (!c.settings.settings.value.backgroundPlayOn) exoPlayer?.pause()
    }

    /** Stops for good: saves the position, lets go of the engine and the notification. */
    fun stop() {
        if (_state.value.video == null && exoPlayer == null) return
        reportWatched()
        savePosition()
        loadGen++
        aheadStreams?.second?.cancel()
        aheadStreams = null
        tickJob?.cancel()
        exoPlayer?.let {
            it.stop()
            it.clearMediaItems()
        }
        _state.value = PlayerState()
        _progress.value = Progress()
        app.stopService(Intent(app, PlaybackService::class.java))
    }

    companion object {
        /** A watched share of 1..94 % of a known length, as a position; nothing for "just started" or "finished". */
        fun resumeFromPercent(percent: Int?, durationS: Int?): Long? {
            if (percent == null || durationS == null || durationS < 30 || percent !in 1..94) return null
            return (durationS * 10L * percent).takeIf { it > 5_000 }
        }

        private const val START_MS = 12_000L

        /** How often a playing video's position is reported (battery: one small request a minute). */
        private const val REPORT_MS = 60_000L

        /** SponsorBlock's categories by name, in your language. */
        val CATEGORY_NAMES = mapOf(
            "sponsor" to R.string.sb_cat_sponsor,
            "selfpromo" to R.string.sb_cat_selfpromo,
            "interaction" to R.string.sb_cat_interaction,
            "intro" to R.string.sb_cat_intro,
            "outro" to R.string.sb_cat_outro,
            "preview" to R.string.sb_cat_preview,
            "music_offtopic" to R.string.sb_cat_music_offtopic,
            "filler" to R.string.sb_cat_filler,
            "poi_highlight" to R.string.sb_cat_poi_highlight,
            "exclusive_access" to R.string.sb_cat_exclusive_access,
        )
    }
}
