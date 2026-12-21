package com.vknxworks.tubectrl.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NetworkCell
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.PictureInPicture
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Swipe
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Title
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.VideoSettings
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.WorkHistory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.tubectrl.R
import com.vknxworks.tubectrl.container
import com.vknxworks.tubectrl.data.lock.LockVault
import com.vknxworks.tubectrl.data.settings.AppSettings
import com.vknxworks.tubectrl.data.settings.CAPTION_SIZES
import com.vknxworks.tubectrl.data.settings.LockTimeout
import com.vknxworks.tubectrl.data.settings.QUALITIES
import com.vknxworks.tubectrl.data.settings.SEEK_STEPS
import com.vknxworks.tubectrl.data.settings.SPEEDS
import com.vknxworks.tubectrl.data.yt.Clients
import com.vknxworks.tubectrl.data.yt.Links
import com.vknxworks.tubectrl.ui.common.Actions
import com.vknxworks.tubectrl.ui.components.ConfirmDialog
import com.vknxworks.tubectrl.ui.components.Group
import com.vknxworks.tubectrl.ui.components.GroupChoice
import com.vknxworks.tubectrl.ui.components.GroupRow
import com.vknxworks.tubectrl.ui.components.GroupSwitch
import com.vknxworks.tubectrl.ui.components.ScreenTopBar
import com.vknxworks.tubectrl.ui.lock.AppLock
import com.vknxworks.tubectrl.ui.lock.PinRequest
import com.vknxworks.tubectrl.ui.lock.findActivity
import com.vknxworks.tubectrl.ui.nav.LocalNavigator
import com.vknxworks.tubectrl.ui.nav.ManageSubsRoute
import com.vknxworks.tubectrl.ui.nav.OpenRequests
import com.vknxworks.tubectrl.ui.nav.SponsorBlockRoute
import com.vknxworks.tubectrl.ui.theme.PulseAccent
import com.vknxworks.tubectrl.work.NotifierJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Caption languages offered (code, name in its own language), as on Linux. */
private val LANGS = listOf(
    "en" to "English", "nl" to "Nederlands", "fr" to "Français", "de" to "Deutsch", "es" to "Español", "it" to "Italiano",
    "pt" to "Português", "pl" to "Polski", "tr" to "Türkçe", "ru" to "Русский", "uk" to "Українська", "ar" to "العربية",
    "hi" to "हिन्दी", "ja" to "日本語", "ko" to "한국어", "zh-Hans" to "中文",
)

/**
 * Settings, opened from the You page: look, privacy and security (the app lock, histories), playback, captions,
 * SponsorBlock and more, the feeds, links, the YouTube connection, and the backups. TubeCtrl follows the phone's
 * dark theme setting (Ctrl / Signal), so there is no theme choice.
 */
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val c = context.container
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    fun set(transform: (AppSettings) -> AppSettings) = c.settings.set(transform)
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.settings))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top = 4.dp, bottom = 24.dp)) {
            AppearanceGroup()
            PrivacyAndSecurityGroup(settings, ::set)
            PlaybackGroup(settings, ::set)
            CaptionsGroup(settings, ::set)
            ExtrasGroup(settings, ::set)
            FeedsGroup(settings, ::set)
            LinksGroup()
            ConnectionGroup(settings, ::set)
            BackupGroup()
        }
    }
}

@Composable
private fun AppearanceGroup() {
    Group(stringResource(R.string.pulse_appearance)) {
        GroupSwitch(stringResource(R.string.pulse_wallpaper), stringResource(R.string.pulse_wallpaper_subtitle), checked = PulseAccent.enabled, onChange = { PulseAccent.set(it) })
        GroupSwitch(stringResource(R.string.island_reduce_transparency), stringResource(R.string.island_reduce_transparency_subtitle), checked = PulseAccent.reduceTransparency, onChange = { PulseAccent.changeReduceTransparency(it) })
    }
}

/** Privacy and security: the shared Ctrl series app lock, hiding TubeCtrl, and the histories. */
@Composable
private fun PrivacyAndSecurityGroup(settings: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val context = LocalContext.current
    val c = context.container
    val bioAvailable = remember { AppLock.biometricAvailable(context) }
    val lockOn = c.vault.enabled
    var clearing by remember { mutableStateOf(false) }
    var pauseAsk by remember { mutableStateOf<Boolean?>(null) }
    Group(stringResource(R.string.group_privacy), footer = if (lockOn) stringResource(R.string.lock_playing_footer) else null) {
        GroupSwitch(stringResource(R.string.app_lock), stringResource(R.string.app_lock_subtitle), checked = lockOn, icon = Icons.Outlined.Lock) { on ->
            AppLock.request = if (on) PinRequest.ENABLE else PinRequest.DISABLE
        }
        if (lockOn) {
            GroupRow(stringResource(R.string.lock_change_pin), stringResource(R.string.lock_change_pin_subtitle, LockVault.PIN_MIN), icon = Icons.Outlined.Password, showChevron = true, onClick = { AppLock.request = PinRequest.CHANGE })
            GroupSwitch(
                stringResource(R.string.lock_fingerprint),
                stringResource(if (bioAvailable || c.vault.biometricEnabled) R.string.lock_fingerprint_subtitle else R.string.lock_fingerprint_unavailable),
                checked = c.vault.biometricEnabled,
                icon = Icons.Outlined.Fingerprint,
            ) { on ->
                if (!on) {
                    c.vault.disableBiometric()
                } else if (bioAvailable) {
                    val activity = context.findActivity()
                    val cipher = c.vault.biometricEnrolCipher()
                    if (activity == null || cipher == null) {
                        Actions.toast(context, R.string.lock_fingerprint_setup_failed)
                    } else {
                        AppLock.biometricPrompt(activity, context.getString(R.string.lock_fingerprint_enable_title), context.getString(R.string.lock_fingerprint_enable_subtitle), cipher) { unlocked ->
                            if (!c.vault.finishBiometricEnrol(unlocked)) Actions.toast(context, R.string.lock_fingerprint_setup_failed)
                        }
                    }
                }
            }
            GroupChoice(stringResource(R.string.lock_again), LockTimeout.entries.map { it to stringResource(it.label) }, settings.lockTimeout, icon = Icons.Outlined.Timer) { t -> set { it.copy(lockTimeoutName = t.name) } }
        }
        GroupSwitch(stringResource(R.string.hide_screenshots), stringResource(R.string.hide_screenshots_subtitle), checked = settings.hideScreenshots, icon = Icons.Outlined.VisibilityOff) { on -> set { it.copy(hideScreenshots = on) } }
        GroupSwitch(stringResource(R.string.hide_recents), stringResource(R.string.hide_recents_subtitle), checked = settings.hideRecents, icon = Icons.Outlined.Layers) { on -> set { it.copy(hideRecents = on) } }
        GroupSwitch(stringResource(R.string.watch_history), stringResource(R.string.watch_history_sub), checked = settings.historyEnabled, icon = Icons.Outlined.History) { on ->
            if (!com.vknxworks.tubectrl.ui.common.historySyncOn(c)) {
                set { it.copy(historyEnabled = on) }
            } else if (!on) {
                pauseAsk = false
            } else {
                // Turning it back on: only asks when YouTube's own history is in fact paused.
                c.appScope.launch {
                    val recording = c.historySync.recording()
                    withContext(Dispatchers.Main) { if (recording == false) pauseAsk = true else set { it.copy(historyEnabled = true) } }
                }
            }
        }
        GroupSwitch(stringResource(R.string.search_history), checked = settings.searchHistory, icon = Icons.Outlined.Search) { on -> set { it.copy(searchHistory = on) } }
        GroupRow(stringResource(R.string.clear_history), icon = Icons.Outlined.DeleteSweep, onClick = { clearing = true })
        GroupRow(stringResource(R.string.clear_search_history), icon = Icons.Outlined.DeleteSweep, onClick = {
            c.library.update { it.copy(searches = emptyList()) }
            Actions.toast(context, R.string.done)
        })
    }
    if (clearing) com.vknxworks.tubectrl.ui.library.ClearHistoryDialog(onDismiss = { clearing = false })
    // Turning the history here off or on, with history sync on: the same in your YouTube account? Only when you say so.
    pauseAsk?.let { on ->
        com.vknxworks.tubectrl.ui.common.YouTubeTooDialog(
            stringResource(if (on) R.string.resume_yt_title else R.string.pause_yt_title), stringResource(if (on) R.string.resume_yt_body else R.string.pause_yt_body),
            onDismiss = { pauseAsk = null },
            onlyHere = { set { it.copy(historyEnabled = on) }; pauseAsk = null },
            alsoYouTube = {
                set { it.copy(historyEnabled = on) }
                com.vknxworks.tubectrl.ui.common.onYouTube(context) { c.historySync.setRecording(on) }
                pauseAsk = null
            },
        )
    }
}

@Composable
private fun PlaybackGroup(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val ctx = LocalContext.current
    fun q(auto: Int) = QUALITIES.map { it to if (it == 0) ctx.getString(auto) else "${it}p" }
    Group(stringResource(R.string.playback), footer = stringResource(R.string.playback_footer)) {
        GroupChoice(stringResource(R.string.quality_wifi), q(R.string.automatic_1080), s.qualityWifi, icon = Icons.Outlined.Wifi) { v -> set { it.copy(qualityWifi = v) } }
        GroupChoice(stringResource(R.string.quality_mobile), q(R.string.automatic_480), s.qualityMobile, icon = Icons.Outlined.NetworkCell) { v -> set { it.copy(qualityMobile = v) } }
        GroupChoice(
            stringResource(R.string.video_codec),
            listOf("h264" to stringResource(R.string.codec_h264), "av1" to stringResource(R.string.codec_av1), "any" to stringResource(R.string.codec_any)),
            s.codec, icon = Icons.Outlined.VideoSettings,
        ) { v -> set { it.copy(codec = v) } }
        GroupChoice(stringResource(R.string.default_speed), SPEEDS.map { it to if (it == 1.0) ctx.getString(R.string.normal) else "${it.toString().removeSuffix(".0")}×" }, s.defaultSpeed, icon = Icons.Outlined.Speed) { v -> set { it.copy(defaultSpeed = v) } }
        GroupSwitch(stringResource(R.string.run_in_background), stringResource(R.string.run_in_background_sub), checked = s.runInBackground, icon = Icons.Outlined.WorkHistory) { on ->
            set { it.copy(runInBackground = on) }
            NotifierJob.sync(ctx)
        }
        GroupSwitch(stringResource(R.string.background_playback), stringResource(R.string.background_playback_sub), checked = s.backgroundPlayOn, icon = Icons.Outlined.Headphones) { on -> set { it.copy(backgroundPlay = on, backgroundPlayChosen = true) } }
        GroupSwitch(stringResource(R.string.pip), stringResource(R.string.pip_sub), checked = s.pictureInPicture, icon = Icons.Outlined.PictureInPicture) { on -> set { it.copy(pictureInPicture = on) } }
        GroupSwitch(stringResource(R.string.start_sound_only), stringResource(R.string.start_sound_only_sub), checked = s.audioOnly, icon = Icons.Outlined.Headphones) { on -> set { it.copy(audioOnly = on) } }
        GroupSwitch(stringResource(R.string.autoplay), stringResource(R.string.autoplay_sub), checked = s.autoplayNext, icon = Icons.Outlined.PlayCircle) { on -> set { it.copy(autoplayNext = on) } }
        GroupSwitch(stringResource(R.string.resume), checked = s.resume, icon = Icons.Outlined.Restore) { on -> set { it.copy(resume = on) } }
        GroupChoice(stringResource(R.string.double_tap_skips), SEEK_STEPS.map { it to ctx.getString(R.string.n_seconds, it) }, s.seekStepSeconds, icon = Icons.Outlined.FastForward) { v -> set { it.copy(seekStepSeconds = v) } }
        GroupSwitch(stringResource(R.string.swipe_gestures), stringResource(R.string.swipe_gestures_sub), checked = s.gestures, icon = Icons.Outlined.Swipe) { on -> set { it.copy(gestures = on) } }
        GroupSwitch(stringResource(R.string.hw_decoding), stringResource(R.string.hw_decoding_sub), checked = s.hwDecoding, icon = Icons.Outlined.Memory) { on -> set { it.copy(hwDecoding = on) } }
    }
}

@Composable
private fun CaptionsGroup(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val langs = listOf("" to stringResource(R.string.off), "auto" to stringResource(R.string.captions_your_language)) + LANGS
    Group(stringResource(R.string.captions)) {
        GroupChoice(stringResource(R.string.show_captions), langs, s.captions, icon = Icons.Outlined.ClosedCaption) { v -> set { it.copy(captions = v) } }
        GroupChoice(stringResource(R.string.caption_size), CAPTION_SIZES.map { it to "$it %" }, s.captionSize, icon = Icons.Outlined.FormatSize) { v -> set { it.copy(captionSize = v) } }
        GroupSwitch(stringResource(R.string.auto_captions), stringResource(R.string.auto_captions_sub), checked = s.captionsAuto, icon = Icons.Outlined.AutoAwesome) { on -> set { it.copy(captionsAuto = on) } }
    }
}

@Composable
private fun ExtrasGroup(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val nav = LocalNavigator.current
    Group(stringResource(R.string.extras), footer = stringResource(R.string.extras_footer)) {
        GroupRow(stringResource(R.string.sponsorblock), stringResource(if (s.sbEnabled) R.string.sb_sub_on else R.string.off), icon = Icons.Outlined.Shield, showChevron = true, onClick = { nav.navigate(SponsorBlockRoute) })
        GroupSwitch(stringResource(R.string.ryd), stringResource(R.string.ryd_sub), checked = s.rydEnabled, icon = Icons.Outlined.ThumbDown) { on -> set { it.copy(rydEnabled = on) } }
        GroupSwitch(stringResource(R.string.dearrow_titles), stringResource(R.string.dearrow_titles_sub), checked = s.dearrowTitles, icon = Icons.Outlined.Title) { on -> set { it.copy(dearrowTitles = on) } }
        GroupSwitch(stringResource(R.string.dearrow_thumbs), stringResource(R.string.dearrow_thumbs_sub), checked = s.dearrowThumbnails, icon = Icons.Outlined.Image) { on -> set { it.copy(dearrowThumbnails = on) } }
    }
}

@Composable
private fun FeedsGroup(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val c = LocalContext.current.container
    val nav = LocalNavigator.current
    val lib by c.library.library.collectAsStateWithLifecycle()
    val bells = lib.subscriptions.count { it.notify }
    Group(stringResource(R.string.feeds)) {
        GroupSwitch(stringResource(R.string.shorts_in_feeds), stringResource(R.string.shorts_in_feeds_sub), checked = s.showShortsInFeeds, icon = Icons.Outlined.Slideshow) { on -> set { it.copy(showShortsInFeeds = on) } }
        GroupSwitch(stringResource(R.string.explore_on_home), stringResource(R.string.explore_on_home_sub), checked = s.homeExplore, icon = Icons.Outlined.Explore) { on -> set { it.copy(homeExplore = on) } }
        GroupSwitch(stringResource(R.string.because_on_home), stringResource(R.string.because_on_home_sub), checked = s.homeRelated, icon = Icons.Outlined.ViewList) { on -> set { it.copy(homeRelated = on) } }
        GroupRow(stringResource(R.string.new_video_notifications), stringResource(if (bells == 1) R.string.n_bell else R.string.n_bells, bells), icon = Icons.Outlined.Notifications, showChevron = true, onClick = { nav.navigate(ManageSubsRoute) })
    }
}

/** Links: TubeCtrl as the app for YouTube links (Android's "Open by default"), and a link from the clipboard. */
@Composable
private fun LinksGroup() {
    val ctx = LocalContext.current
    Group(stringResource(R.string.links), footer = stringResource(R.string.links_footer)) {
        GroupRow(stringResource(R.string.open_links), stringResource(R.string.open_links_sub), icon = Icons.Outlined.Link, showChevron = true, onClick = {
            AppLock.expectReturn()
            runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })
        GroupRow(stringResource(R.string.open_clipboard_link), icon = Icons.Outlined.ContentPaste, onClick = {
            val text = ctx.getSystemService(ClipboardManager::class.java).primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString()?.trim()
            val t = text?.let { Links.parse(it) }
            if (t == null) Actions.toast(ctx, R.string.clipboard_no_link) else OpenRequests.pending.value = t
        })
    }
}

/** How the last video was fetched while "Fetch videos with my account" is on; null before any. */
fun accountFetchNote(ctx: android.content.Context): String? {
    val note = com.vknxworks.tubectrl.data.yt.PlayerApi.lastAccountNote
    return when (com.vknxworks.tubectrl.data.yt.PlayerApi.lastWithAccount) {
        null -> null
        true -> ctx.getString(R.string.account_fetch_last_with)
        false -> ctx.getString(
            R.string.account_fetch_last_without,
            when {
                note == "bot-check" -> ctx.getString(R.string.account_fetch_why_bot)
                note.startsWith("refused") -> ctx.getString(R.string.account_fetch_why_refused)
                note == "no-plain-addresses" || note == "no-streams" -> ctx.getString(R.string.account_fetch_why_format)
                note == "addresses-refused" -> ctx.getString(R.string.account_fetch_why_addresses)
                else -> ctx.getString(R.string.account_fetch_why_failed, note.removePrefix("failed: "))
            },
        )
    }
}

/** How TubeCtrl reaches YouTube, and what to do when YouTube changes something. */
@Composable
private fun ConnectionGroup(s: AppSettings, set: ((AppSettings) -> AppSettings) -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    var editing by remember { mutableStateOf(false) }
    var clientsVersion by remember { mutableStateOf(0) }
    val clients = remember(clientsVersion) { listOf("auto" to ctx.getString(R.string.automatic)) + Clients.playerKeys().map { it to it } }
    val loadClients = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        c.appScope.launch {
            val text = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().takeIf { b -> b.size < 256 * 1024 }?.toString(Charsets.UTF_8) } }.getOrNull() }
            val ok = text != null && Clients.parseOverrides(text) != null && withContext(Dispatchers.IO) { runCatching { c.clientsFile.writeText(text) }.isSuccess }
            withContext(Dispatchers.Main) {
                Actions.toast(ctx, if (ok) R.string.clients_loaded else R.string.clients_not_valid)
                clientsVersion++
            }
        }
    }
    Group(stringResource(R.string.youtube_connection), footer = stringResource(R.string.youtube_connection_footer)) {
        // Only with an account, and only when you turn it on: what you watch and how far then goes to YouTube.
        if (c.account.signedIn()) {
            // YouTube then sees what you play: only when you turn it on, and said so on the switch itself.
            val canRun = com.vknxworks.tubectrl.data.yt.YtConfig.jsRunner != null
            GroupSwitch(
                stringResource(R.string.account_fetch), stringResource(if (canRun) R.string.account_fetch_sub else R.string.account_fetch_unavailable),
                checked = s.accountFetch && canRun, icon = Icons.Outlined.AccountCircle,
            ) { on ->
                if (canRun) set { it.copy(accountFetch = on) }
                // Made ready now, so the first video doesn't wait for it.
                if (canRun && on) c.appScope.launch(Dispatchers.IO) { runCatching { com.vknxworks.tubectrl.data.yt.PlayerJs.warmUp() } }
            }
            if (s.accountFetch && canRun) accountFetchNote(ctx)?.let { GroupRow(stringResource(R.string.account_fetch_last), it, icon = Icons.Outlined.Info) }
            GroupSwitch(stringResource(R.string.yt_history_sync), stringResource(R.string.yt_history_sync_sub), checked = s.ytHistorySync, icon = Icons.Outlined.History) { on ->
                set { it.copy(ytHistorySync = on) }
                if (on) c.appScope.launch { kotlinx.coroutines.delay(600); c.historySync.refresh(force = true) }
            }
        }
        GroupChoice(stringResource(R.string.player_client), clients, s.playerClient, icon = Icons.Outlined.Dns) { v -> set { it.copy(playerClient = v) } }
        GroupRow(stringResource(R.string.load_client_list), stringResource(if (c.clientsFile.exists()) R.string.client_list_loaded else R.string.client_list_builtin), icon = Icons.Outlined.Description, onClick = {
            AppLock.expectReturn()
            loadClients.launch(arrayOf("application/json", "text/*", "application/octet-stream"))
        })
        if (c.clientsFile.exists()) GroupRow(stringResource(R.string.reset_client_list), icon = Icons.Outlined.Restore, onClick = {
            c.clientsFile.delete()
            clientsVersion++
            set { it.copy(playerClient = "auto") }
        })
        GroupRow(stringResource(R.string.fallback_instance), s.fallbackInstance.ifEmpty { stringResource(R.string.none) }, icon = Icons.Outlined.Public, showChevron = true, onClick = { editing = true })
        GroupRow(stringResource(R.string.clear_picture_cache), icon = Icons.Outlined.DeleteSweep, onClick = {
            c.appScope.launch(Dispatchers.IO) { c.images.clear() }
            Actions.toast(ctx, R.string.done)
        })
        GroupSwitch(stringResource(R.string.save_diagnostics), stringResource(R.string.save_diagnostics_sub), checked = s.playbackDiagnostics, icon = Icons.Outlined.BugReport) { on ->
            set { it.copy(playbackDiagnostics = on) }
            if (!on) c.player.diag.clear()
        }
        GroupRow(stringResource(R.string.copy_log), stringResource(R.string.copy_log_sub), icon = Icons.Outlined.ContentCopy, onClick = {
            val text = c.player.diag.read()
            if (text.isEmpty()) {
                Actions.toast(ctx, R.string.log_empty)
            } else {
                ctx.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("TubeCtrl", text).apply { description.extras = android.os.PersistableBundle().apply { putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true) } })
                Actions.toast(ctx, R.string.copied)
            }
        })
    }
    if (editing) {
        var value by remember { mutableStateOf(s.fallbackInstance) }
        com.vknxworks.tubectrl.ui.components.CtrlAlertDialog(
            onDismissRequest = { editing = false },
            title = { androidx.compose.material3.Text(stringResource(R.string.fallback_instance)) },
            text = {
                Column {
                    androidx.compose.material3.Text(stringResource(R.string.fallback_instance_body))
                    com.vknxworks.tubectrl.ui.components.CtrlTextField(value, { value = it.trim() }, singleLine = true, placeholder = { androidx.compose.material3.Text("https://") }, modifier = Modifier.padding(top = 12.dp))
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    if (value.isNotEmpty() && !value.startsWith("https://")) {
                        Actions.toast(ctx, R.string.fallback_needs_https)
                    } else {
                        set { it.copy(fallbackInstance = value) }
                        editing = false
                    }
                }) { androidx.compose.material3.Text(stringResource(R.string.save)) }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { editing = false }) { androidx.compose.material3.Text(stringResource(R.string.cancel)) } },
        )
    }
}
