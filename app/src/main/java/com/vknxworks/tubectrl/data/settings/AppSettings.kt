package com.vknxworks.tubectrl.data.settings

import android.content.Context
import androidx.annotation.StringRes
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.data.crypto.SealedFile
import com.vknxworks.tubectrl.data.ext.SponsorBlock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

/** How long TubeCtrl can be in the background before the app lock asks again (-1: only after a restart). */
enum class LockTimeout(@StringRes val label: Int, val millis: Long) {
    IMMEDIATELY(R.string.lock_again_immediately, 0L),
    MINUTE_1(R.string.lock_again_1m, 60_000L),
    MINUTES_5(R.string.lock_again_5m, 5 * 60_000L),
    MINUTES_15(R.string.lock_again_15m, 15 * 60_000L),
    HOUR_1(R.string.lock_again_1h, 60 * 60_000L),
    RESTART(R.string.lock_again_restart, -1L),
}

/** Picture heights offered (0 = automatic), speeds and caption sizes: the same lists as TubeCtrl for Linux. */
val QUALITIES = listOf(0, 144, 240, 360, 480, 720, 1080, 1440, 2160)
val SPEEDS = listOf(0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 1.75, 2.0, 2.5, 3.0)
val CAPTION_SIZES = listOf(75, 100, 125, 150, 200)
val SEEK_STEPS = listOf(5, 10, 15, 30)
val CODECS = listOf("h264", "av1", "any")

/**
 * The app's settings, with the names TubeCtrl for Linux uses (its settings.json and settings backups), so a backup
 * from either restores on the other. Settings Android does differently are kept for the file's sake: [theme]
 * (Android follows the phone's dark theme).
 */
@Serializable
data class AppSettings(
    /** TubeCtrl may keep working with the app closed (new-video checks, background playback). */
    @SerialName("run_in_background") val runInBackground: Boolean = true,
    /** Keep a small technical playback log (for bug reports). Off unless you turn it on. */
    @SerialName("playback_diagnostics") val playbackDiagnostics: Boolean = false,
    /** Linux only ("system", "light", "dark" or "black"); kept so backups go back and forth unchanged. */
    val theme: String = "system",
    @SerialName("lock_timeout") val lockTimeoutName: String = "IMMEDIATELY",

    // Playback
    /** Highest picture on Wi-Fi and on mobile data (0 = automatic: 1080 / 480). */
    @SerialName("quality_wifi") val qualityWifi: Int = 0,
    @SerialName("quality_mobile") val qualityMobile: Int = 0,
    /** "h264" (hardware decoding, up to 1080p), "av1" (up to 4K) or "any". */
    val codec: String = "h264",
    @SerialName("default_speed") val defaultSpeed: Double = 1.0,
    /** Keep playing with the screen off or TubeCtrl in the background (off unless you turned it on). */
    @SerialName("background_play") val backgroundPlay: Boolean = false,
    @SerialName("background_play_chosen") val backgroundPlayChosen: Boolean = false,
    /** Start new videos as sound only. */
    @SerialName("audio_only") val audioOnly: Boolean = false,
    @SerialName("autoplay_next") val autoplayNext: Boolean = true,
    val resume: Boolean = true,
    @SerialName("seek_step_seconds") val seekStepSeconds: Int = 10,
    val gestures: Boolean = true,
    /** "" = off, "auto" = your language when there is one, else a language code. */
    val captions: String = "",
    @SerialName("caption_size") val captionSize: Int = 100,
    @SerialName("captions_auto") val captionsAuto: Boolean = false,
    @SerialName("hw_decoding") val hwDecoding: Boolean = true,
    /** "auto" or one client to try first. */
    @SerialName("player_client") val playerClient: String = "auto",
    /** A Piped or Invidious instance asked when YouTube itself fails ("" = none). */
    @SerialName("fallback_instance") val fallbackInstance: String = "",
    /** Picture-in-picture when you leave TubeCtrl while a video plays (Android only). */
    @SerialName("picture_in_picture") val pictureInPicture: Boolean = true,

    // SponsorBlock, RYD, DeArrow
    @SerialName("sb_enabled") val sbEnabled: Boolean = true,
    /** Category to "auto", "auto_once", "manual", "show" or "off". */
    @SerialName("sb_actions") val sbActions: Map<String, String> = emptyMap(),
    @SerialName("sb_server") val sbServer: String = "",
    @SerialName("sb_min_ms") val sbMinMs: Int = 0,
    @SerialName("sb_notice") val sbNotice: Boolean = true,
    @SerialName("sb_count_skips") val sbCountSkips: Boolean = false,
    @SerialName("sb_markers") val sbMarkers: Boolean = true,
    @SerialName("ryd_enabled") val rydEnabled: Boolean = true,
    @SerialName("dearrow_titles") val dearrowTitles: Boolean = false,
    @SerialName("dearrow_thumbnails") val dearrowThumbnails: Boolean = false,

    // Content
    @SerialName("show_shorts_in_feeds") val showShortsInFeeds: Boolean = true,
    @SerialName("home_explore") val homeExplore: Boolean = true,
    @SerialName("home_related") val homeRelated: Boolean = true,
    @SerialName("history_enabled") val historyEnabled: Boolean = true,
    @SerialName("search_history") val searchHistory: Boolean = true,
    /** Signed in: tell YouTube what you watch and how far, so other devices can continue. Off unless you turn it on. */
    @SerialName("yt_history_sync") val ytHistorySync: Boolean = false,
    /** Signed in: fetch videos with your account (YouTube then sees what you play). Off unless you turn it on. */
    @SerialName("account_fetch") val accountFetch: Boolean = false,

    // Privacy (Android)
    /** "Hide in screenshots": FLAG_SECURE on the app's windows. */
    @SerialName("hide_screenshots") val hideScreenshots: Boolean = false,
    /** "Hide in recent apps": the Recents view shows a blank card. */
    @SerialName("hide_recents") val hideRecents: Boolean = false,
) {
    val lockTimeout: LockTimeout get() = LockTimeout.entries.firstOrNull { it.name == lockTimeoutName } ?: LockTimeout.IMMEDIATELY

    /** What SponsorBlock does with [cat] (the setting, or the default). */
    fun sbAction(cat: String): String = sbActions[cat] ?: SponsorBlock.defaultAction(cat)

    /** The highest picture to pick now (on mobile data its own limit). */
    fun maxHeight(metered: Boolean): Int {
        val q = if (metered) qualityMobile else qualityWifi
        return when {
            q == 0 && metered -> 480
            q == 0 -> 1080
            else -> q
        }
    }

    /** Background playback counts only when you chose it (as on Linux, where 1.0.0 had it on by default). */
    val backgroundPlayOn: Boolean get() = backgroundPlay && backgroundPlayChosen
}

val SettingsJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    prettyPrint = true
    coerceInputValues = true
}

/** The settings, in settings.json in TubeCtrl's private storage. Nothing secret is in here. */
class SettingsRepository(context: Context, private val scope: CoroutineScope) {
    private val file = File(context.filesDir, "settings.json")
    private val tmp = File(context.filesDir, "settings.json.tmp")
    private val lock = Mutex()
    private val current = MutableStateFlow(AppSettings())
    private val read = MutableStateFlow(false)

    /** The settings; the defaults until the saved ones have been read (see [loaded]). */
    val settings: StateFlow<AppSettings> = current

    /** True once the saved settings have been read from storage. */
    val loaded: StateFlow<Boolean> = read

    init {
        scope.launch(Dispatchers.IO) {
            lock.withLock {
                runCatching { SettingsJson.decodeFromString(AppSettings.serializer(), file.readText()) }.getOrNull()?.let { current.value = it }
                read.value = true
            }
        }
    }

    /** Saves a change. If the phone's storage fails, the change stays for this run only. */
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        withContext(Dispatchers.IO) {
            lock.withLock {
                val s = transform(current.value)
                current.value = s
                runCatching { SealedFile.writeAtomic(file, tmp, SettingsJson.encodeToString(AppSettings.serializer(), s).toByteArray()) }
            }
        }
    }

    /** For a restore. False: it couldn't be saved, and the settings are as before. */
    suspend fun replace(new: AppSettings): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            runCatching { SealedFile.writeAtomic(file, tmp, SettingsJson.encodeToString(AppSettings.serializer(), new).toByteArray()) }
                .isSuccess.also { if (it) current.value = new }
        }
    }

    /** [update] from anywhere (a switch, a player button). */
    fun set(transform: (AppSettings) -> AppSettings) {
        scope.launch { update(transform) }
    }
}
