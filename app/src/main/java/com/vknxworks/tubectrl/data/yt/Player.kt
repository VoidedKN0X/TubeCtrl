package com.vknxworks.tubectrl.data.yt

import java.io.IOException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** One stream YouTube offers for a video. */
data class Format(
    val itag: Int = 0,
    /** "video/mp4", "audio/webm", … */
    val mime: String = "",
    val codecs: String = "",
    val url: String = "",
    val bitrate: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
    val fps: Int = 0,
    val init: LongRange? = null,
    val index: LongRange? = null,
    val contentLength: Long? = null,
    val audioSampleRate: Int = 0,
    val audioChannels: Int = 0,
    /** "English original", "Dutch (dubbed)" for videos with several audio tracks. */
    val audioTrack: String? = null,
    val audioDefault: Boolean = true,
    /** Dynamic range compressed audio: skipped unless nothing else. */
    val drc: Boolean = false,
    val qualityLabel: String = "",
) {
    val isVideo get() = mime.startsWith("video/")
    val isAudio get() = mime.startsWith("audio/")
    val isMp4 get() = mime.endsWith("/mp4")

    /** "h264", "av1", "vp9", "aac", "opus". */
    val codec: String
        get() = when {
            codecs.startsWith("avc1") -> "h264"
            codecs.startsWith("av01") -> "av1"
            codecs.startsWith("vp9") || codecs.startsWith("vp09") -> "vp9"
            codecs.startsWith("mp4a") -> "aac"
            codecs.startsWith("opus") -> "opus"
            else -> "other"
        }
}

data class Caption(val lang: String, val name: String, val url: String, val auto: Boolean)

data class Streams(
    val videoId: String = "",
    val title: String = "",
    val author: String = "",
    val channelId: String = "",
    val lengthS: Int = 0,
    val live: Boolean = false,
    val upcoming: Boolean = false,
    val description: String = "",
    val views: Long? = null,
    val thumbnail: String? = null,
    val formats: List<Format> = emptyList(),
    val hls: String? = null,
    val captions: List<Caption> = emptyList(),
    /** Which client (or fallback instance) gave these. */
    val source: String = "",
    /** When the addresses stop working (Unix seconds). */
    val expiresAt: Long = 0,
    /** Taller than wide (a Short). */
    val vertical: Boolean = false,
    /** Where a playback is reported to (only on an answer fetched with your account). */
    val tracking: Me.Tracking? = null,
)

/**
 * A video's streams: the player endpoint asked as each player client in turn until one hands out addresses that
 * really play (one small range request checks that), then the Piped/Invidious fallback. Only the formats,
 * captions and details are read; the answer's ad fields (adPlacements, playerAds, adSlots) are ignored, so no
 * advert is ever fetched or played.
 */
object PlayerApi {
    private fun now() = System.currentTimeMillis() / 1000

    private fun range(v: JsonElement?): LongRange? {
        val s = v.g("start").str()?.toLongOrNull() ?: return null
        val e = v.g("end").str()?.toLongOrNull() ?: return null
        return s..e
    }

    private fun parseFormat(f: JsonElement, address: (JsonObject) -> String?): Format? {
        // Without an account the clients hand out plain addresses; with one, [address] unscrambles them.
        val url = f.obj()?.let(address) ?: return null
        val mimeFull = f.g("mimeType").str() ?: return null
        val mime = mimeFull.substringBefore(';').trim()
        val rest = if (mimeFull.contains(';')) mimeFull.substringAfter(';') else ""
        val codecs = rest.split('"').getOrNull(1) ?: ""
        fun n(k: String) = f.g(k).numOrStr() ?: 0
        return Format(
            itag = n("itag").toInt(),
            mime = mime,
            codecs = codecs,
            url = url,
            bitrate = n("bitrate"),
            width = n("width").toInt(),
            height = n("height").toInt(),
            fps = n("fps").toInt(),
            init = range(f.g("initRange")),
            index = range(f.g("indexRange")),
            contentLength = n("contentLength").takeIf { it > 0 },
            audioSampleRate = n("audioSampleRate").toInt(),
            audioChannels = n("audioChannels").toInt(),
            audioTrack = f.at("/audioTrack/displayName").str(),
            audioDefault = f.at("/audioTrack/audioIsDefault").bool() ?: true,
            drc = f.g("isDrc").bool() == true || f.g("xtags").str()?.contains("CggKA2RyYxIBMQ") == true,
            qualityLabel = f.g("qualityLabel").str() ?: "",
        )
    }

    /** Reads a player answer (any client's). */
    fun parseStreams(v: JsonElement, source: String, address: (JsonObject) -> String? = { it["url"].str() }, manifest: (String) -> String? = { it }): Streams {
        val d = v.g("videoDetails")
        val sd = v.g("streamingData")
        val formats = listOf("adaptiveFormats", "formats").flatMap { k -> sd.g(k).arr().mapNotNull { parseFormat(it, address) } }
        val captions = v.at("/captions/playerCaptionsTracklistRenderer/captionTracks").arr().mapNotNull { c ->
            Caption(
                lang = c.g("languageCode").str() ?: return@mapNotNull null,
                name = Text.text(c.g("name")),
                url = c.g("baseUrl").str() ?: return@mapNotNull null,
                auto = c.g("kind").str() == "asr",
            )
        }
        val vertical = formats.filter { it.isVideo }.any { it.height > it.width && it.width > 0 }
        val lengthStr = d.g("lengthSeconds").str()
        return Streams(
            videoId = d.g("videoId").str() ?: "",
            title = d.g("title").str() ?: "",
            author = d.g("author").str() ?: "",
            channelId = d.g("channelId").str() ?: "",
            lengthS = lengthStr?.toIntOrNull() ?: 0,
            live = d.g("isLive").bool() == true || (d.g("isLiveContent").bool() == true && sd.g("hlsManifestUrl") != null && lengthStr == "0"),
            upcoming = d.g("isUpcoming").bool() == true,
            description = d.g("shortDescription").str() ?: "",
            views = d.g("viewCount").str()?.toLongOrNull(),
            thumbnail = Text.bestThumb(d.g("thumbnail")),
            hls = sd.g("hlsManifestUrl").str()?.let(manifest),
            formats = formats,
            captions = captions,
            source = source,
            expiresAt = now() + (sd.g("expiresInSeconds").str()?.toLongOrNull() ?: (5 * 3600)),
            vertical = vertical,
        )
    }

    /** Asks one client for [id]'s player answer; [sts]: the player code's timestamp, for clients whose addresses need it. */
    fun ask(client: ClientSpec, id: String, sts: Int? = null): JsonElement = InnerTube.call(
        "player", client,
        j(
            "videoId" to id,
            "contentCheckOk" to true,
            "racyCheckOk" to true,
            "playbackContext" to mapOf("contentPlaybackContext" to (mapOf("html5Preference" to "HTML5_PREF_WANTS") + (sts?.let { mapOf("signatureTimestamp" to it) } ?: emptyMap()))),
        ),
    )

    /** How the last video was fetched, for Settings and the playback log: "account", or why not ("" before any). */
    @Volatile
    var lastAccountNote: String = ""
        private set

    /** The last video came with your account (true), without it (false), or the switch is off (null). */
    @Volatile
    var lastWithAccount: Boolean? = null
        private set

    /**
     * [id]'s streams fetched with your account ("Fetch videos with my account"): the account client's player answer,
     * its addresses unscrambled with YouTube's player code in the sandbox. Null when that didn't give playable
     * streams ([lastAccountNote] says why); the caller then goes on without the account.
     */
    fun accountStreams(id: String): Streams? {
        val c = Clients.account()
        if (YtConfig.auth.headers(c.key).isEmpty()) return null
        try {
            val player = PlayerJs.current()
            val v = ask(c, id, player.sts)
            val status = v.at("/playabilityStatus/status").str() ?: ""
            if (status != "OK" && status != "LIVE_STREAM_OFFLINE") {
                val reason = Text.text(v.at("/playabilityStatus/reason"))
                lastAccountNote = if (isBotCheck(status, reason)) "bot-check" else "refused: ${status.lowercase()}"
                lastWithAccount = false
                return null
            }
            val sd = v.g("streamingData")
            val formats = listOf("adaptiveFormats", "formats").flatMap { k -> sd.g(k).arr().mapNotNull { it.obj() } }
            val needs = formats.map { PlayerJs.needs(it) }
            val manifestN = sd.g("hlsManifestUrl").str()?.let { PlayerJs.manifestN(it) }
            val solved = PlayerJs.solve(player, (needs.mapNotNull { it.first } + listOfNotNull(manifestN)).toSet(), needs.mapNotNull { it.second }.toSet())
            val tracking = Me.Tracking(id, v.at("/playbackTracking/videostatsPlaybackUrl/baseUrl").str(), v.at("/playbackTracking/videostatsWatchtimeUrl/baseUrl").str()).takeIf { it.playback != null || it.watchtime != null }
            val s = parseStreams(v, Clients.ACCOUNT, { PlayerJs.address(it, solved) }, { PlayerJs.manifestAddress(it, solved) }).copy(tracking = tracking)
            if (s.upcoming && s.formats.isEmpty() && s.hls == null) return s
            if (s.formats.isEmpty() && s.hls == null) {
                lastAccountNote = if (formats.isNotEmpty() || sd.g("serverAbrStreamingUrl") != null) "no-plain-addresses" else "no-streams"
                lastWithAccount = false
                return null
            }
            if (!reachable(s, c.userAgent)) {
                // Perhaps YouTube moved on to a newer player since the id was asked.
                PlayerJs.forgetCurrent()
                lastAccountNote = "addresses-refused"
                lastWithAccount = false
                return null
            }
            lastAccountNote = "account"
            lastWithAccount = true
            return s
        } catch (e: Exception) {
            lastAccountNote = "failed: ${e.message?.take(80) ?: e.javaClass.simpleName}"
            lastWithAccount = false
            return null
        }
    }

    /** Checks the first bytes of one format really come (a 403 means this client's addresses need a token now). */
    private fun reachable(s: Streams, ua: String): Boolean {
        val f = s.formats.filter { it.isAudio }.minByOrNull { it.bitrate } ?: s.formats.firstOrNull()
        val url = f?.url ?: s.hls ?: return false
        return runCatching { Http.get(url, listOf("Range" to "bytes=0-1023", "User-Agent" to ua), maxBytes = 4 * 1024 * 1024).ok }.getOrDefault(false)
    }

    /**
     * The streams of [id]: every player client in turn, then the fallback instance (if one is set). [avoid]: the client
     * whose addresses were just refused, asked last.
     */
    fun streams(id: String, notFound: String = "YouTube didn't hand out this video's streams", avoid: String? = null): Streams {
        // With your account first, when you turned that on; everything below is the way without one.
        if (YtConfig.accountFetch() && YtConfig.auth.signedIn()) {
            if (avoid != Clients.ACCOUNT) accountStreams(id)?.let { return it }
        } else {
            lastWithAccount = null
            lastAccountNote = ""
        }
        var firstError: String? = null
        // No connection is something else than YouTube saying no: then that is the error.
        var noAnswer: IOException? = null
        var answered = false
        var retriedVisitor = false
        var botCheck = false
        val list = Clients.players().let { l -> if (avoid == null) l else l.sortedBy { it.key == avoid } }
        var i = 0
        while (i < list.size) {
            val c = list[i]
            try {
                val v = ask(c, id)
                answered = true
                val status = v.at("/playabilityStatus/status").str() ?: ""
                val reason = Text.text(v.at("/playabilityStatus/reason"))
                if (status == "OK" || status == "LIVE_STREAM_OFFLINE") {
                    val s = parseStreams(v, c.key)
                    if (s.upcoming && s.formats.isEmpty() && s.hls == null) return s
                    if ((s.formats.isNotEmpty() || s.hls != null) && reachable(s, c.userAgent)) {
                        Clients.worked(c.key)
                        return s
                    }
                } else {
                    // A bot check: once more with a new visitor ID.
                    if (isBotCheck(status, reason)) botCheck = true
                    if (isBotCheck(status, reason) && !retriedVisitor) {
                        retriedVisitor = true
                        InnerTube.resetVisitor()
                        continue
                    }
                    if (firstError == null && reason.isNotEmpty()) firstError = reason
                }
            } catch (e: Exception) {
                if (e is IOException) { if (noAnswer == null) noAnswer = e } else {
                    answered = true
                    if (firstError == null) firstError = e.message
                }
            }
            i++
        }
        runCatching { Fallback.streams(id) }.getOrNull()?.let { return it }
        if (!answered) noAnswer?.let { throw it }
        throw YtException(firstError ?: notFound, finalAnswer = true, botCheck = botCheck)
    }

    /**
     * "Sign in to confirm you're not a bot" (answers are asked in English). Not the age check and not a members-only or
     * private video, which have their own reasons.
     */
    fun isBotCheck(status: String, reason: String): Boolean {
        val r = reason.lowercase()
        return r.contains("not a bot") || (status == "LOGIN_REQUIRED" && r.contains("bot"))
    }
}
