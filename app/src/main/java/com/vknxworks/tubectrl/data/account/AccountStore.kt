package com.vknxworks.tubectrl.data.account

import com.vknxworks.tubectrl.data.crypto.SealedJson
import com.vknxworks.tubectrl.data.yt.YtConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.serialization.json.Json

/** The signed-in account (sealed in account.json), and the signed-in side of every InnerTube request. */
class AccountStore(private val store: SealedJson, private val scope: CoroutineScope) : YtConfig.Auth {
    private val json = Json { ignoreUnknownKeys = true }
    private val state = MutableStateFlow<Account?>(null)
    val account: StateFlow<Account?> = state.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            state.value = store.read()?.let { runCatching { json.decodeFromString(Account.serializer(), it) }.getOrNull() }?.takeIf { it.isValid }
        }
    }

    private fun now() = System.currentTimeMillis() / 1000

    @Synchronized
    fun set(a: Account?) {
        state.value = a
        scope.launch(Dispatchers.IO) { store.write(a?.let { json.encodeToString(Account.serializer(), it) }) }
    }

    @Synchronized
    fun update(f: (Account) -> Account) {
        val a = state.value ?: return
        set(f(a))
    }

    /** Signs out: forgets the cookies or tokens (and asks Google to revoke a TV token). */
    fun signOut() {
        val a = state.value
        set(null)
        if (a != null && a.kind == "oauth" && a.refreshToken.isNotEmpty()) scope.launch(Dispatchers.IO) { TvSignIn.revoke(a.refreshToken) }
    }

    /** "Forgot PIN?": asks Google to revoke a TV token before the app's storage is erased. */
    suspend fun revokeForReset() = runInterruptible(Dispatchers.IO) {
        // At a start that finishes a reset the account may not have been read yet.
        val a = state.value ?: store.read()?.let { runCatching { json.decodeFromString(Account.serializer(), it) }.getOrNull() }
        if (a != null && a.kind == "oauth" && a.refreshToken.isNotEmpty()) TvSignIn.revoke(a.refreshToken)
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
}
