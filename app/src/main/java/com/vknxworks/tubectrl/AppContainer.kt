package com.vknxworks.tubectrl

import android.content.Context
import com.vknxworks.tubectrl.data.account.AccountStore
import com.vknxworks.tubectrl.data.crypto.DataKeyStore
import com.vknxworks.tubectrl.data.crypto.KeystoreWrapper
import com.vknxworks.tubectrl.data.crypto.SealedJson
import com.vknxworks.tubectrl.data.library.LibraryRepository
import com.vknxworks.tubectrl.data.lock.LockVault
import com.vknxworks.tubectrl.data.settings.AppSettings
import com.vknxworks.tubectrl.data.settings.SettingsRepository
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.data.yt.YtConfig
import com.vknxworks.tubectrl.player.PlayerController
import com.vknxworks.tubectrl.ui.common.Images
import com.vknxworks.tubectrl.ui.lock.AppLock
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.withContext
import java.io.File

/** Manual dependency container; one per process. */
class AppContainer(val context: Context) {
    /** Background work that outlives a screen. A failure there (a full disk) must never close the app. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, _ -> })

    val settings = SettingsRepository(context, appScope)

    /** The key the library and the account are encrypted with at rest (asked of the secure hardware off the main thread). */
    private val dataKeys = DataKeyStore(context.filesDir, KeystoreWrapper("tubectrl_data_at_rest"))

    /** Subscriptions, history, playlists, Watch later and searches: only on this phone. */
    val library = LibraryRepository(SealedJson(context.filesDir, "library.json", dataKeys), appScope)

    /** Your subscriptions' newest videos (their RSS feeds). */
    val subsFeed = com.vknxworks.tubectrl.data.library.SubsFeed(SealedJson(context.filesDir, "feed.json", dataKeys))

    /** The optional YouTube sign-in. */
    val account = AccountStore(SealedJson(context.filesDir, "account.json", dataKeys), appScope)

    /** Your YouTube history merged into this phone's (only with "Sync watch history with YouTube" on, signed in, and history on). */
    val historySync = com.vknxworks.tubectrl.data.library.HistorySync(library, appScope) {
        account.signedIn() && settings.settings.value.ytHistorySync && settings.settings.value.historyEnabled
    }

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
        DebugHooks.apply(this)
    }

    /** [v] was opened: into the history (when that's on). */
    fun watched(v: Video) {
        if (settings.settings.value.historyEnabled) library.update { it.watched(v, library.now) }
    }

    /** Turns the app lock on with [pin]. */
    suspend fun enableLock(pin: String) {
        AppLock.markUnlocked()
        withContext(Dispatchers.Default) { vault.setUp(pin) }
    }

    fun disableLock() {
        vault.disable()
    }

    /**
     * "Forgot PIN?": the PIN can't be recovered, and skipping it would make the lock pointless, so what the lock
     * protects (the library: subscriptions, history, playlists, Watch later, searches; and the YouTube sign-in) and
     * every setting are deleted and the lock turned off.
     */
    suspend fun forgetEverything() {
        withContext(Dispatchers.Main) { player.stop() }
        library.wipe()
        subsFeed.wipe()
        account.signOut()
        settings.update { AppSettings() }
        images.clear()
        vault.disable()
        AppLock.markUnlocked()
    }

    fun onLocked() {
        vault.close()
    }

    fun onUnlocked() {
        AppLock.markUnlocked()
    }
}

val Context.container: AppContainer
    get() = (applicationContext as TubeCtrlApp).container
