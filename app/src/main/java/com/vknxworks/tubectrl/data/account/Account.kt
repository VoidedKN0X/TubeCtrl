package com.vknxworks.tubectrl.data.account

import com.vknxworks.tubectrl.data.yt.Http
import com.vknxworks.tubectrl.data.yt.YtConfig
import com.vknxworks.tubectrl.data.yt.YtException
import com.vknxworks.tubectrl.data.yt.g
import com.vknxworks.tubectrl.data.yt.num
import com.vknxworks.tubectrl.data.yt.parseJson
import com.vknxworks.tubectrl.data.yt.str
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Signing in with your Google account, optional. Two ways, as other third-party YouTube apps do:
 * - in a browser view (Grayjay, LibreTube): Google's own sign-in page in a WebView; once it lands on youtube.com,
 *   the YouTube session cookies are taken from that view (and removed from it) and InnerTube requests carry them
 *   plus the SAPISIDHASH Authorization header, exactly as youtube.com does in a browser (and yt-dlp with cookies);
 * - with a code on another device: the YouTube TV app's device sign-in (OAuth device flow); requests then carry the
 *   TV app's access token.
 * The cookies or tokens are kept only in TubeCtrl's private storage, encrypted with a key in the phone's secure
 * hardware, and are deleted by Sign out. TubeCtrl never sees your password (Google's page asks for it).
 * The same fields as TubeCtrl for Linux's account.
 */
@Serializable
data class Account(
    /** "cookies" (browser sign-in) or "oauth" (TV code sign-in). */
    val kind: String = "",
    val name: String = "",
    val handle: String = "",
    val avatar: String? = null,
    /** The youtube.com cookies as [name, value] (browser sign-in). */
    val cookies: List<List<String>> = emptyList(),
    /** The session ID part of DATASYNC_ID ("delegated||user"), for the hash's "u" part. */
    @SerialName("user_session_id") val userSessionId: String = "",
    @SerialName("access_token") val accessToken: String = "",
    @SerialName("refresh_token") val refreshToken: String = "",
    /** When the access token runs out (Unix seconds). */
    @SerialName("expires_at") val expiresAt: Long = 0,
) {
    fun cookie(name: String): String? = cookies.firstOrNull { it.getOrNull(0) == name }?.getOrNull(1)

    val isValid: Boolean
        get() = when (kind) {
            "cookies" -> cookie("LOGIN_INFO") != null && (cookie("SAPISID") != null || cookie("__Secure-3PAPISID") != null || cookie("__Secure-1PAPISID") != null)
            "oauth" -> refreshToken.isNotEmpty()
            else -> false
        }

    /** The Cookie header for youtube.com. */
    fun cookieHeader(): String = cookies.filter { it.size == 2 }.joinToString("; ") { "${it[0]}=${it[1]}" }

    /**
     * The Authorization header for youtube.com's InnerTube (cookie sign-in), as youtube.com and yt-dlp make it: one
     * hash per SAPISID cookie (SAPISIDHASH, SAPISID1PHASH, SAPISID3PHASH).
     */
    fun sapisidAuthorization(origin: String, timestamp: Long): String? {
        val sapisid = cookie("SAPISID") ?: cookie("__Secure-3PAPISID")
        val parts = listOf("SAPISIDHASH" to sapisid, "SAPISID1PHASH" to cookie("__Secure-1PAPISID"), "SAPISID3PHASH" to cookie("__Secure-3PAPISID"))
            .mapNotNull { (scheme, sid) -> sid?.let { makeSidAuthorization(scheme, it, origin, userSessionId, timestamp) } }
        return if (parts.isEmpty()) null else parts.joinToString(" ")
    }

    /** Keeps cookies YouTube rotated (Set-Cookie on a signed-in answer). */
    fun withRotated(setCookies: List<String>): Account {
        if (kind != "cookies" || setCookies.isEmpty()) return this
        val list = cookies.map { it.toMutableList() }.toMutableList()
        for (sc in setCookies) {
            val first = sc.substringBefore(';')
            if (!first.contains('=')) continue
            val n = first.substringBefore('=').trim()
            val v = first.substringAfter('=').trim()
            if (v.isEmpty() || sc.lowercase().contains("max-age=0") || sc.contains("1970")) continue
            val existing = list.firstOrNull { it.getOrNull(0) == n }
            if (existing != null && existing.size == 2) existing[1] = v else list += mutableListOf(n, v)
        }
        return copy(cookies = list)
    }

    companion object {
        /** One "SCHEME timestamp_sha1(...)[_u]" part (yt-dlp's _make_sid_authorization). */
        fun makeSidAuthorization(scheme: String, sid: String, origin: String, userSessionId: String, timestamp: Long): String {
            val hashParts = ArrayList<String>()
            if (userSessionId.isNotEmpty()) hashParts += userSessionId
            hashParts += timestamp.toString()
            hashParts += sid
            hashParts += origin
            val hash = MessageDigest.getInstance("SHA-1").digest(hashParts.joinToString(" ").toByteArray()).joinToString("") { "%02x".format(it) }
            val parts = mutableListOf(timestamp.toString(), hash)
            if (userSessionId.isNotEmpty()) parts += "u"
            return "$scheme ${parts.joinToString("_")}"
        }

        /** The youtube.com cookies of a "name=value; name=value" string (Android's CookieManager). */
        fun fromCookieString(s: String): Account = Account(
            kind = "cookies",
            cookies = s.split(';').mapNotNull { p ->
                val t = p.trim()
                if (!t.contains('=')) null else listOf(t.substringBefore('=').trim(), t.substringAfter('=').trim())
            }.filter { it[0].isNotEmpty() && it[1].isNotEmpty() },
        )
    }
}

/** The TV app's device sign-in (OAuth device flow), as TubeCtrl for Linux and yt-dlp used it. */
object TvSignIn {
    const val CLIENT_ID = "861556708454-d6dlm3lh05idd8npek18k6be8ba3oc68.apps.googleusercontent.com"
    private const val CLIENT_SECRET = "SboVhoG9s0rNafixCSGGKXAT"
    private const val SCOPE = "http://gdata.youtube.com https://www.googleapis.com/auth/youtube"

    data class DeviceCode(val deviceCode: String, val userCode: String, val verificationUrl: String, val interval: Long, val expiresIn: Long)

    class Refused(message: String) : Exception(message)

    private fun now() = System.currentTimeMillis() / 1000

    /** Asks Google for a sign-in code to enter on another device. */
    fun deviceCode(): DeviceCode {
        val id = ByteArray(16).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
        val v = parseJson(Http.form("${YtConfig.oauthBase}/device/code", listOf("client_id" to CLIENT_ID, "scope" to SCOPE, "device_id" to id, "device_model" to "ytlr::")).body)
        val dc = v.g("device_code").str() ?: ""
        if (dc.isEmpty()) throw YtException(v.g("error_description").str() ?: "Google gave no sign-in code")
        return DeviceCode(dc, v.g("user_code").str() ?: "", v.g("verification_url").str() ?: "https://www.google.com/device", v.g("interval").num() ?: 5, v.g("expires_in").num() ?: 1800)
    }

    /** The account once you've entered the code and allowed it; null while still waiting. Throws [Refused] ("expired", "denied"). */
    fun poll(code: DeviceCode): Account? {
        val v = parseJson(
            Http.form(
                "${YtConfig.oauthBase}/token",
                listOf("client_id" to CLIENT_ID, "client_secret" to CLIENT_SECRET, "code" to code.deviceCode, "grant_type" to "http://oauth.net/grant_type/device/1.0"),
            ).body,
        )
        v.g("error").str()?.let { e ->
            return when (e) {
                "authorization_pending", "slow_down" -> null
                "expired_token" -> throw Refused("expired")
                "access_denied" -> throw Refused("denied")
                else -> throw YtException(e)
            }
        }
        return Account(
            kind = "oauth",
            accessToken = v.g("access_token").str() ?: "",
            refreshToken = v.g("refresh_token").str() ?: "",
            expiresAt = now() + (v.g("expires_in").num() ?: 3600) - 60,
        )
    }

    /** A fresh access token for [a]: (token, expiresAt), or null when Google refused. */
    fun refresh(a: Account): Pair<String, Long>? {
        val r = runCatching {
            Http.form("${YtConfig.oauthBase}/token", listOf("client_id" to CLIENT_ID, "client_secret" to CLIENT_SECRET, "refresh_token" to a.refreshToken, "grant_type" to "refresh_token"))
        }.getOrNull() ?: return null
        val v = runCatching { parseJson(r.body) }.getOrNull() ?: return null
        val token = v.g("access_token").str() ?: return null
        return token to now() + (v.g("expires_in").num() ?: 3600) - 60
    }

    fun revoke(refreshToken: String) {
        runCatching { Http.form("https://oauth2.googleapis.com/revoke", listOf("token" to refreshToken)) }
    }
}
