package com.vknxworks.tubectrl.data.yt

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * YouTube's own InnerTube API, the way NewPipe, yt-dlp and rustypipe use it: plain JSON over HTTPS, no account,
 * no ads. Nothing here ever asks for (or plays) an advert: the player answer's ad parts are never read, and only
 * the video's own streams are handed to the player. Every call blocks: run them off the main thread.
 */
object InnerTube {
    @Volatile
    private var visitor: String? = null

    /**
     * The app's visitor ID, like a browser that never signed in gets. Asked for once per start and never saved, so it
     * doesn't follow you around; without one YouTube answers "Sign in to confirm you're not a bot".
     */
    fun visitorData(): String {
        visitor?.let { return it }
        // Several lists load at once when the app starts: one of them asks, the others wait for its answer.
        return synchronized(this) { visitor ?: newVisitor().also { visitor = it } }
    }

    /**
     * Another visitor ID, not kept: every new Shorts list gets its own. YouTube starts a visitor's Shorts with the
     * same one each time, so with the app's own ID the same Shorts came back.
     */
    fun newVisitor(): String {
        val r = Http.get("${YtConfig.innertubeBase ?: "https://www.youtube.com"}/sw.js_data", listOf("Cookie" to "SOCS=CAI; PREF=hl=en&tz=UTC", "User-Agent" to Http.WEB_UA))
        if (!r.ok) throw YtException("HTTP ${r.code}")
        val v = parseJson(r.body.removePrefix(")]}'").trim())
        // [["yt.sw.adr", null, [[[lang, region, …, visitorData (index 13), …]]]]]
        return (v.at("/0/2/0/0/13").str() ?: findVisitor(v))?.takeIf { it.length > 10 } ?: throw YtException("YouTube didn't hand out a visitor ID")
    }

    /** Any string that looks like a visitor ID ("Cgt…"), wherever the answer put it. */
    fun findVisitor(v: JsonElement?): String? = when (v) {
        is JsonPrimitive -> v.str()?.takeIf { it.startsWith("Cg") && it.length > 40 && !it.contains(' ') }
        is JsonArray -> v.firstNotNullOfOrNull { findVisitor(it) }
        is JsonObject -> v.values.firstNotNullOfOrNull { findVisitor(it) }
        else -> null
    }

    fun setVisitorForTests(v: String?) {
        visitor = v
    }

    /** Forgets the visitor ID (a new one is asked for next time: after a bot check, say). */
    fun resetVisitor() {
        visitor = null
    }

    /** POSTs [body] (plus the client context) to InnerTube's [endpoint] as [client]. */
    fun call(endpoint: String, client: ClientSpec, body: Map<String, JsonElement>, withAccount: Boolean = true, visitorId: String? = null): JsonElement {
        val vd = visitorId ?: runCatching { visitorData() }.getOrDefault("")
        var ctx = client.context(YtConfig.region)
        if (vd.isNotEmpty()) {
            val c = ctx["client"]!!.obj()!!
            ctx = JsonObject(ctx + ("client" to JsonObject(c + ("visitorData" to JsonPrimitive(vd)))))
        }
        val full = JsonObject(body + ("context" to ctx))
        val base = YtConfig.innertubeBase ?: "https://${client.host}"
        val url = "$base/youtubei/v1/$endpoint?prettyPrint=false"
        val auth = if (withAccount) YtConfig.auth.headers(client.key) else emptyList()
        val signed = auth.isNotEmpty()
        val headers = ArrayList<Pair<String, String>>()
        headers += "Content-Type" to "application/json"
        headers += "User-Agent" to client.userAgent
        headers += "X-YouTube-Client-Name" to client.id.toString()
        headers += "X-YouTube-Client-Version" to client.version
        headers += "Origin" to "https://${client.host}"
        if (auth.none { it.first == "Cookie" }) headers += "Cookie" to "SOCS=CAI; PREF=hl=en&tz=UTC"
        headers += auth
        if (vd.isNotEmpty()) headers += "X-Goog-Visitor-Id" to vd
        val r = Http.post(url, headers, full.toString().toByteArray())
        // YouTube rotates the session cookies now and then: keep the new ones.
        if (signed) r.header("Set-Cookie").takeIf { it.isNotEmpty() }?.let { YtConfig.auth.rotated(it) }
        if (!r.ok) {
            val msg = runCatching { parseJson(r.body).at("/error/message").str() }.getOrNull() ?: ""
            // Requests with a body never follow a redirect (see UrlConnectionEngine).
            val to = if (r.code in 300..399) r.header("Location").firstOrNull()?.let { runCatching { java.net.URL(java.net.URL(url), it).host }.getOrNull() } ?: "?" else null
            throw YtException("YouTube: HTTP ${r.code} $msg".trim(), sentTo = to)
        }
        val v = parseJson(r.body)
        if (signed) v.at("/responseContext/mainAppWebResponseContext/datasyncId").str()?.let { YtConfig.auth.sawDatasync(it) }
        return v
    }

    /** As the signed-in client (web with cookies or TV with a token). */
    fun signed(endpoint: String, body: Map<String, JsonElement>): JsonElement = call(endpoint, Clients.signedIn(), body)

    /**
     * The watch page of the video you play (details, related videos, comments). It names that video, so it only goes
     * out with your account when you let YouTube see what you play ("Fetch videos with my account" or history sync);
     * otherwise without it, and your own rating of the video isn't shown.
     */
    fun watch(endpoint: String, body: Map<String, JsonElement>): JsonElement = call(endpoint, Clients.web(), body, withAccount = watchHasAccount())

    /** [watch] goes out with your account, when you're signed in: only then is your rating in its answer. */
    fun watchHasAccount() = YtConfig.accountFetch() || YtConfig.historySync()

    /** As the web client (search, channels, playlists). */
    fun web(endpoint: String, body: Map<String, JsonElement>, visitorId: String? = null): JsonElement = call(endpoint, Clients.web(), body, visitorId = visitorId)
}

/** A small JSON body builder: `j("videoId" to id, "contentCheckOk" to true)`. */
fun j(vararg pairs: Pair<String, Any?>): Map<String, JsonElement> = pairs.associate { (k, v) -> k to toJson(v) }

fun toJson(v: Any?): JsonElement = when (v) {
    null -> kotlinx.serialization.json.JsonNull
    is JsonElement -> v
    is String -> JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    is Boolean -> JsonPrimitive(v)
    is Map<*, *> -> JsonObject(v.entries.associate { (k, x) -> k.toString() to toJson(x) })
    is List<*> -> JsonArray(v.map { toJson(it) })
    is Pair<*, *> -> JsonObject(mapOf(v.first.toString() to toJson(v.second)))
    else -> JsonPrimitive(v.toString())
}
