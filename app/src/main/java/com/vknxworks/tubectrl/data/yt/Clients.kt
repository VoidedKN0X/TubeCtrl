package com.vknxworks.tubectrl.data.yt

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The InnerTube clients TubeCtrl talks as. The web client browses (search, channels, comments); the player
 * clients hand out stream addresses that play without a "proof of origin" token and without running YouTube's
 * JavaScript. Which ones do changes every few months: the list follows yt-dlp (2026.12), the client that worked
 * last is tried first, and a newer list can be loaded from a file (Settings → YouTube connection), the same
 * innertube.json TubeCtrl for Linux reads from ~/.config/tubectrl.
 */
@Serializable
data class ClientSpec(
    /** TubeCtrl's name for it ("visionos"). */
    val key: String,
    /** InnerTube's clientName ("VISIONOS"). */
    val name: String,
    val version: String,
    /** X-YouTube-Client-Name. */
    val id: Int,
    @SerialName("user_agent") val userAgent: String = "",
    val host: String = "www.youtube.com",
    /** More fields for context.client (device, OS). */
    val extra: JsonObject = JsonObject(emptyMap()),
) {
    fun context(region: String): JsonObject = buildJsonObject {
        put("client", buildJsonObject {
            put("clientName", name)
            put("clientVersion", version)
            put("hl", "en")
            put("gl", region)
            put("timeZone", "UTC")
            put("utcOffsetMinutes", 0)
            if (userAgent.isNotEmpty()) put("userAgent", userAgent)
            for ((k, v) in extra) put(k, v)
        })
    }
}

@Serializable
data class ClientOverrides(
    @SerialName("web_version") val webVersion: String? = null,
    @SerialName("player_clients") val playerClients: List<ClientSpec> = emptyList(),
    /** The client that takes an account (its addresses need the player code). */
    @SerialName("account_client") val accountClient: ClientSpec? = null,
)

object Clients {
    private fun spec(key: String, name: String, version: String, id: Int, ua: String, extra: Map<String, Any> = emptyMap()) =
        ClientSpec(key, name, version, id, ua, extra = JsonObject(extra.mapValues { (_, v) -> if (v is Number) JsonPrimitive(v) else JsonPrimitive(v.toString()) }))

    fun overrides(): ClientOverrides = YtConfig.overrides()?.let { runCatching { JsonLoose.decodeFromString(ClientOverrides.serializer(), it) }.getOrNull() } ?: ClientOverrides()

    /** Parses an innertube.json file; null when it isn't one. */
    fun parseOverrides(text: String): ClientOverrides? = runCatching { JsonLoose.decodeFromString(ClientOverrides.serializer(), text) }.getOrNull()
        ?.takeIf { it.webVersion != null || it.playerClients.isNotEmpty() }

    /** The desktop web client: search, browse, next (watch page, comments), reel. */
    fun web(): ClientSpec = spec("web", "WEB", overrides().webVersion ?: "2.20260708.00.00", 1, Http.WEB_UA, mapOf("platform" to "DESKTOP"))

    /** The YouTube TV client (signed in with a TV code). */
    fun tv(): ClientSpec = spec("tv", "TVHTML5", "7.20260707.07.00", 7, "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/25.lts.30.1034943-gold (unlike Gecko), Unknown_TV_Unknown_0/Unknown (Unknown, Unknown)")

    /**
     * The client videos are fetched with when "Fetch videos with my account" is on: the one yt-dlp uses with an
     * account (2026.12: "tv_downgraded"). It takes the sign-in, asks for no proof-of-origin token, and its stream
     * addresses are unscrambled with YouTube's player code ([PlayerJs]).
     */
    fun account(): ClientSpec = overrides().accountClient ?: spec("tv_downgraded", "TVHTML5", "5.20260707", 7, "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version")

    /** The client signed-in requests go through (web with cookies, TV with a token). */
    fun signedIn(): ClientSpec = if (YtConfig.auth.clientKey() == "tv") tv() else web()

    /** The built-in player clients, best first. */
    private fun builtinPlayers() = listOf(
        // Every format up to 4K as plain addresses, no token, no JavaScript ("made for kids" videos excepted).
        spec(
            "visionos", "VISIONOS", "1.02", 101,
            "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/26.0 Safari/605.1.15",
            mapOf("deviceMake" to "Apple", "deviceModel" to "RealityDevice17,1", "osName" to "visionOS", "osVersion" to "26.5.23O471"),
        ),
        // H.264 and AAC up to 1080p.
        spec(
            "ios_producer", "IOS_PRODUCER", "0.147.945", 92,
            "com.google.ios.youtubeproducer/0.147.945 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)",
            mapOf("deviceMake" to "Apple", "deviceModel" to "iPhone16,2", "osName" to "iPhone", "osVersion" to "18.3.2.22D82"),
        ),
        // Every format; YouTube has been turning it away now and then since 2026.08.
        spec(
            "android_vr", "ANDROID_VR", "1.65.10", 28,
            "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            mapOf("deviceMake" to "Oculus", "deviceModel" to "Quest 3", "androidSdkVersion" to 32, "osName" to "Android", "osVersion" to "12L"),
        ),
    )

    @Volatile
    private var lastGood: String? = null
    private var lastGoodLoaded = false

    /** The player clients to try, in order: the one that worked last first. The setting "Player client" pins the order. */
    fun players(): List<ClientSpec> {
        val list = overrides().playerClients.ifEmpty { builtinPlayers() }.toMutableList()
        val pin = YtConfig.playerClient().takeIf { it.isNotEmpty() && it != "auto" }
        if (pin != null) {
            val pinned = pin.split(',').map { it.trim() }
            val out = pinned.mapNotNull { k -> list.firstOrNull { it.key == k } }.toMutableList()
            list.forEach { c -> if (out.none { it.key == c.key }) out.add(c) }
            return out
        }
        if (!lastGoodLoaded) {
            lastGoodLoaded = true
            if (lastGood == null) lastGood = YtConfig.rememberedClient().takeIf { it.isNotEmpty() }
        }
        lastGood?.let { good ->
            val i = list.indexOfFirst { it.key == good }
            if (i > 0) list.add(0, list.removeAt(i))
        }
        return list
    }

    /** The keys of the player clients (for the setting). */
    fun playerKeys(): List<String> = overrides().playerClients.ifEmpty { builtinPlayers() }.map { it.key }

    fun worked(key: String) {
        if (lastGood != key) YtConfig.rememberClient(key)
        lastGood = key
    }

    fun userAgentOf(key: String): String = if (key == ACCOUNT) account().userAgent else players().firstOrNull { it.key == key }?.userAgent ?: ""

    /** [Streams.source] of videos fetched with your account. */
    const val ACCOUNT = "account"
}

/** Everything the YouTube code needs from the app, set once at start (and by tests). */
object YtConfig {
    @Volatile var region: String = "US"
    @Volatile var playerClient: () -> String = { "auto" }
    @Volatile var fallbackInstance: () -> String = { "" }
    @Volatile var sponsorBlockServer: () -> String = { "" }
    @Volatile var overrides: () -> String? = { null }
    /** The player client that worked last, kept across restarts (so a refused one isn't tried first every time). */
    @Volatile var rememberedClient: () -> String = { "" }
    @Volatile var rememberClient: (String) -> Unit = {}
    /** Tests point InnerTube and Google's OAuth at a local mock. */
    @Volatile var innertubeBase: String? = null
    @Volatile var oauthBase: String = "https://oauth2.googleapis.com"
    @Volatile var auth: Auth = Auth.None
    /** "Fetch videos with my account" is on. */
    @Volatile var accountFetch: () -> Boolean = { false }
    /** "Sync watch history with YouTube" is on. */
    @Volatile var historySync: () -> Boolean = { false }
    /** Where YouTube's player code runs ([PlayerJs]); null when this device has no sandbox for it. */
    @Volatile var jsRunner: JsRunner? = null
    /** The solver's two scripts (library, core), from the app's own files. */
    @Volatile var solverScripts: () -> Pair<String, String>? = { null }
    /** Where the downloaded player code is kept (the cache folder). */
    @Volatile var playerCacheDir: () -> java.io.File? = { null }

    /** The signed-in account's side of a request. */
    interface Auth {
        /** Headers that sign a request in for [clientKey] ("web", "tv" or the account client's); empty when not signed in. */
        fun headers(clientKey: String): List<Pair<String, String>>
        fun clientKey(): String
        fun signedIn(): Boolean
        fun rotated(setCookies: List<String>) {}
        fun sawDatasync(id: String) {}

        object None : Auth {
            override fun headers(clientKey: String) = emptyList<Pair<String, String>>()
            override fun clientKey() = "web"
            override fun signedIn() = false
        }
    }
}
