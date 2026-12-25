package com.vknxworks.tubectrl.data.account

import com.vknxworks.tubectrl.data.crypto.SealedJson
import com.vknxworks.tubectrl.data.yt.YtConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** The signed-in account (sealed in account.json), and the signed-in side of every InnerTube request. */
class AccountStore(private val store: SealedJson, private val scope: CoroutineScope) : YtConfig.Auth {
    private val state = MutableStateFlow<Account?>(null)
    val account: StateFlow<Account?> = state.asStateFlow()

    private val lost = MutableStateFlow(false)

    /** There is a saved sign-in that can't be opened: signed out until it can, or until you sign in again. */
    val unreadable: StateFlow<Boolean> = lost.asStateFlow()

    /** Counts the changes; [saved] is the one on the disk. */
    private var version = 0
    private var saved = 0

    /** A new sign-in that isn't saved yet: nothing of the account before it may come back. */
    private var another = false
    private val writing = Any()

    init {
        scope.launch(Dispatchers.IO) {
            val found = store.read()
            // A sign-in that was set aside comes back, but never in the place of a newer one, also when that can't be read.
            val a = found.text?.let(::parse) ?: if (store.present) null else found.older.firstNotNullOfOrNull(::parse)
            synchronized(this@AccountStore) {
                // Signed in or out in the meantime: that counts.
                if (version != 0) return@synchronized
                state.value = a
                lost.value = a == null && (store.unreadable || store.hasAside)
                if (a != null && found.text == null) put(a)
            }
        }
    }

    private fun now() = System.currentTimeMillis() / 1000

    /** A new sign-in, or none. */
    @Synchronized
    fun set(a: Account?) {
        another = true
        put(a)
    }

    private fun put(a: Account?) {
        state.value = a
        lost.value = false
        version++
        scope.launch(Dispatchers.IO) { while (!save() && store.busy) delay(10_000) }
    }

    /**
     * One write at a time, and always the newest account: YouTube renews several cookies in answers that arrive
     * together, and an older set that lands last would be the one TubeCtrl starts with the next time.
     */
    private fun save(): Boolean = synchronized(writing) {
        val (now, a, new) = synchronized(this) { Triple(version, state.value, another) }
        if (now == saved) return true
        store.write(a?.let { json.encodeToString(Account.serializer(), it) }, another = new).also { ok ->
            if (ok) {
                saved = now
                synchronized(this) { if (version == now) another = false }
            }
        }
    }

    @Synchronized
    fun update(f: (Account) -> Account) {
        val a = state.value ?: return
        put(f(a))
    }

    /**
     * Signs out: deletes the cookies or tokens here, and only when they are gone from the disk asks Google to revoke a TV
     * token. False when it is still there: still signed in then, and Google knows nothing of it. A sign-in that YouTube
     * renews meanwhile isn't saved any more ([update]).
     */
    suspend fun signOut(): Boolean = withContext(Dispatchers.IO) {
        val (a, gone) = deleteHere(state.value)
        if (gone) scope.launch(Dispatchers.IO) { revoke(a) }
        gone
    }

    /** "Forgot PIN?": the same before the app's storage is erased, waiting for Google. */
    suspend fun signOutForReset() = runInterruptible(Dispatchers.IO) {
        // At a start that finishes a reset the account may not have been read yet.
        val (a, gone) = deleteHere(state.value ?: store.read().text?.let(::parse))
        if (gone) revoke(a)
    }

    /** After [signOut]: a damaged file with an earlier sign-in couldn't be deleted. Reads the disk. */
    val asideLeft: Boolean get() = store.hasAside

    private fun revoke(a: Account?) {
        if (a != null && a.kind == "oauth" && a.refreshToken.isNotEmpty()) TvSignIn.revoke(a.refreshToken)
    }

    /** The account that was there, and whether nothing of it is left on the disk. If something is, it is signed in again. */
    private fun deleteHere(a: Account?): Pair<Account?, Boolean> {
        val couldNotBeRead = lost.value
        val mine = synchronized(this) {
            state.value = null
            lost.value = false
            another = true
            ++version
        }
        if (save()) return a to true
        synchronized(this) {
            // Unless you signed in again meanwhile.
            if (version == mine) {
                // The same account as what is left, so that may stay.
                another = false
                if (a != null) put(a) else lost.value = couldNotBeRead
            }
        }
        return a to false
    }

    override fun signedIn(): Boolean = state.value != null

    override fun clientKey(): String = if (state.value?.kind == "oauth") "tv" else "web"

    /** A valid TV access token (refreshed when it ran out). Blocks. */
    private fun accessToken(): String? {
        val a = state.value ?: return null
        if (a.kind != "oauth") return null
        if (a.accessToken.isNotEmpty() && now() < a.expiresAt) return a.accessToken
        val (token, exp) = TvSignIn.refresh(a) ?: return null
        update { it.copy(accessToken = token, expiresAt = exp) }
        return token
    }

    override fun headers(clientKey: String): List<Pair<String, String>> {
        val a = state.value ?: return emptyList()
        return when {
            // The TV client that fetches videos with your account lives on www.youtube.com too: the same cookies and hash.
            a.kind == "cookies" && (clientKey == "web" || clientKey == "tv_downgraded") -> {
                val h = mutableListOf("Cookie" to "SOCS=CAI; ${a.cookieHeader()}")
                a.sapisidAuthorization("https://www.youtube.com", now())?.let { auth ->
                    h += "Authorization" to auth
                    h += "X-Origin" to "https://www.youtube.com"
                    h += "X-Goog-AuthUser" to "0"
                    h += "X-Youtube-Bootstrap-Logged-In" to "true"
                }
                h
            }
            a.kind == "oauth" && (clientKey == "tv" || clientKey == "tv_downgraded") -> accessToken()?.let { listOf("Authorization" to "Bearer $it") } ?: emptyList()
            else -> emptyList()
        }
    }

    override fun rotated(setCookies: List<String>) {
        update { it.withRotated(setCookies) }
    }

    override fun sawDatasync(id: String) {
        val user = id.split("||").getOrNull(1) ?: ""
        if (user.isEmpty()) return
        val a = state.value ?: return
        if (a.kind == "cookies" && a.userSessionId != user) update { it.copy(userSessionId = user) }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        private fun parse(text: String): Account? = runCatching { json.decodeFromString(Account.serializer(), text) }.getOrNull()?.takeIf { it.isValid }

        /** Whether [text] is a saved sign-in. */
        fun fits(text: String) = parse(text) != null
    }
}
