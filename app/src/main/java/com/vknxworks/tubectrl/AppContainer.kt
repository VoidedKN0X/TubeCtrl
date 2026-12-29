package com.vknxworks.tubectrl

import android.content.Context
import com.vknxworks.tubectrl.data.account.AccountStore
import com.vknxworks.tubectrl.data.crypto.DataKeyStore
import com.vknxworks.tubectrl.data.crypto.KeystoreWrapper
import com.vknxworks.tubectrl.data.crypto.SealedJson
import com.vknxworks.tubectrl.data.library.LibraryRepository
import com.vknxworks.tubectrl.data.lock.LockReset
import com.vknxworks.tubectrl.data.lock.LockVault
import com.vknxworks.tubectrl.data.settings.SettingsRepository
import com.vknxworks.tubectrl.data.yt.Me
import com.vknxworks.tubectrl.data.yt.Ratings
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.data.yt.YtConfig
import com.vknxworks.tubectrl.player.PlayerController
import com.vknxworks.tubectrl.ui.common.Images
import com.vknxworks.tubectrl.ui.lock.AppLock
import kotlinx.coroutines.flow.collectIndexed
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** Manual dependency container; one per process. */
class AppContainer(val context: Context) {
    /** Background work that outlives a screen. A failure there (a full disk) must never close the app. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, _ -> })

    val settings = SettingsRepository(context, appScope)

    /** The key the library and the account are encrypted with at rest (asked of the secure hardware off the main thread). */
    private val dataKeys = DataKeyStore(context.filesDir, KeystoreWrapper("tubectrl_data_at_rest"))

    /** Subscriptions, history, playlists, Watch later and searches: only on this phone. */
    val library = LibraryRepository(SealedJson(context.filesDir, "library.json", dataKeys, copies = context.noBackupFilesDir, fits = LibraryRepository::fits), appScope)

    /** Your subscriptions' newest videos (their RSS feeds). */
    val subsFeed = com.vknxworks.tubectrl.data.library.SubsFeed(SealedJson(context.filesDir, "feed.json", dataKeys))

    /** The Shorts already shown (not first again next time); written only while watch history is on. */
    val shortsSeen = com.vknxworks.tubectrl.data.library.ShortsSeen(SealedJson(context.filesDir, "shorts-seen.json", dataKeys), appScope) {
        settings.loaded.value && settings.settings.value.historyEnabled
    }

    /** The Shorts tab's list and place, for as long as TubeCtrl stays open. */
    val shorts by lazy { com.vknxworks.tubectrl.ui.shorts.ShortsModel(context, this) }

    /** The optional YouTube sign-in. */
    val account = AccountStore(SealedJson(context.filesDir, "account.json", dataKeys, copies = context.noBackupFilesDir, fits = AccountStore::fits), appScope)

    /** Your likes and dislikes, as you tap them. */
    val ratings = Ratings(CoroutineScope(appScope.coroutineContext + Dispatchers.Main)) { id, rating -> withContext(Dispatchers.IO) { Me.rate(id, rating) } }

    /** Your YouTube history merged into this phone's (only with "Sync watch history with YouTube" on, signed in, and history on). */
    val historySync = com.vknxworks.tubectrl.data.library.HistorySync(library, appScope) {
        account.signedIn() && settings.settings.value.ytHistorySync && settings.settings.value.historyEnabled
    }

    /** The newest video the notifications know of each channel with a bell. */
    val notified = SealedJson(context.filesDir, "notifier.json", dataKeys)

    /** The app lock's PIN and fingerprint key (the shared Ctrl series lock). */
    val vault = LockVault(context, "tubectrl")

    /** Pictures from YouTube, in memory and in the cache folder. */
    val images = Images(File(context.cacheDir, "pictures"))

    /** The one player. */
    val player by lazy { PlayerController(context, this) }

    /** The innertube.json client list loaded in Settings (TubeCtrl for Linux's ~/.config/tubectrl/innertube.json). */
    val clientsFile = File(context.filesDir, "innertube.json")

    init {
        YtConfig.region = context.resources.configuration.locales[0].country.takeIf { it.length == 2 }?.uppercase() ?: "US"
        YtConfig.playerClient = { settings.settings.value.playerClient }
        YtConfig.fallbackInstance = { settings.settings.value.fallbackInstance }
        YtConfig.sponsorBlockServer = { settings.settings.value.sbServer }
        YtConfig.overrides = { runCatching { clientsFile.takeIf { it.exists() }?.readText() }.getOrNull() }
        YtConfig.auth = account
        YtConfig.accountFetch = { settings.settings.value.accountFetch }
        YtConfig.historySync = { settings.settings.value.ytHistorySync }
        YtConfig.jsRunner = if (com.vknxworks.tubectrl.player.JsSandbox.supported()) com.vknxworks.tubectrl.player.JsSandbox(context) else null
        YtConfig.solverScripts = {
            runCatching {
                fun asset(n: String) = context.assets.open("solver/$n").use { it.readBytes().toString(Charsets.UTF_8) }
                asset("yt.solver.lib.min.js") to asset("yt.solver.core.min.js")
            }.getOrNull()
        }
        YtConfig.playerCacheDir = { File(context.cacheDir, "player") }
        val yt = context.getSharedPreferences("yt", Context.MODE_PRIVATE)
        YtConfig.rememberedClient = { yt.getString("player_client_ok", "").orEmpty() }
        YtConfig.rememberClient = { k -> yt.edit().putString("player_client_ok", k).apply() }
        AppLock.onLocked = { onLocked() }
        // Watch history turned off (in Settings or by a restored backup): the shown Shorts are forgotten too. Turned
        // on again: those shown in between aren't written after all. Settings that can't be read delete nothing.
        appScope.launch {
            settings.saved.filterNotNull().map { it.historyEnabled }.distinctUntilChanged().collectIndexed { i, on -> if (!on || i > 0) shortsSeen.clear() }
        }
        // Up to 0.3.1 this file was an ordinary one: reading it encrypts it, also when no check comes any more.
        appScope.launch(Dispatchers.IO) { notified.read() }
        // Another account, or none: its ratings aren't this one's.
        appScope.launch(Dispatchers.Main) {
            account.account.map { a -> a?.let { it.kind to it.userSessionId } }.distinctUntilChanged().collect { ratings.clear() }
        }
        DebugHooks.apply(this)
    }

    /** [v] was opened: into the history (when that's on). */
    fun watched(v: Video) {
        if (settings.settings.value.historyEnabled) library.update { it.watched(v, library.now) }
    }

    /** Clears the watch history on this phone, and which Shorts were shown. */
    fun clearHistory() {
        library.update { it.clearHistory() }
        shortsSeen.clear()
    }

    /** Turns the app lock on with [pin]. */
    suspend fun enableLock(pin: String) {
        AppLock.markUnlocked()
        withContext(Dispatchers.Default) { vault.setUp(pin) }
    }

    /** The PIN's key is lost and the phone's owner chose a new [pin]: it takes the place of the old one in one step. Everything else stays. */
    suspend fun resetLostLock(pin: String) {
        withContext(Dispatchers.Default) { vault.setUp(pin) }
        // Locked while the PIN was being saved: the new PIN counts, and it is asked for now.
        if (vault.isOpen) onUnlocked() else AppLock.lock()
    }

    /** After the PIN was confirmed. Nothing is sealed with the lock here. Throws, still on, when it can't or the app locked. */
    fun disableLock() = vault.turnOff()

    /**
     * "Forgot PIN?": the PIN can't be recovered, and skipping it would make the lock pointless, so what the lock
     * protects (the library: subscriptions, history, playlists, Watch later, searches; and the YouTube sign-in) and
     * every setting are erased with the lock.
     * It is written down before anything goes and finished at the next start when it is cut off ([LockReset]).
     */
    fun resetLock() {
        appScope.launch { runReset(LockReset.ERASE) }
    }

    /** At the start, before anything is shown: finishes a reset that was cut off. */
    fun finishReset() {
        vault.unfinishedReset?.let { appScope.launch { runReset(it) } }
    }

    private suspend fun runReset(what: String) {
        // Can't be written down (a full phone): nothing is touched, and the lock stays on.
        if (runCatching { vault.startReset(what) }.isFailure) return LockReset.tellFailed(context)
        // The sign-in goes first; then Google is told, not waited for longer than a moment; then Android erases everything.
        withTimeoutOrNull(REVOKE_MS) { runCatching { account.signOutForReset() } }
        val ok = LockReset.run(vault, what, eraseAll = { LockReset.eraseApp(context) }) { error("TubeCtrl erases everything") }
        if (!ok) LockReset.tellFailed(context)
    }

    fun onLocked() {
        vault.close()
    }

    fun onUnlocked() {
        AppLock.markUnlocked()
    }
}

/** How long the reset waits for Google at most. */
private const val REVOKE_MS = 8_000L

val Context.container: AppContainer
    get() = (applicationContext as TubeCtrlApp).container
