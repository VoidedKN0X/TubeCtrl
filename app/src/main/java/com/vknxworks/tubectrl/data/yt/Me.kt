package com.vknxworks.tubectrl.data.yt

import java.io.IOException
import java.net.ConnectException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonElement
import java.security.SecureRandom

/**
 * Your YouTube account, when you signed in: recommendations, the subscriptions feed and list, history, Watch
 * later, liked videos and your playlists, and the actions: like, dislike, subscribe, add to playlists, and marking
 * a video watched. The same InnerTube calls youtube.com (or the YouTube TV app, for a code sign-in) makes; never
 * anything about ads.
 */
object Me {
    /** The account's name, handle and picture. */
    fun about(notAccepted: String = "YouTube didn't accept the sign-in"): Triple<String, String, String?> {
        val v = InnerTube.signed("account/account_menu", emptyMap())
        val h = v.find("activeAccountHeaderRenderer")
        val name = h.g("accountName")?.let { Text.text(it) } ?: v.find("accountName")?.let { Text.text(it) } ?: ""
        if (name.isEmpty()) throw YtException(notAccepted)
        return Triple(name, h.g("channelHandle")?.let { Text.text(it) } ?: "", Text.smallThumb(h.g("accountPhoto")))
    }

    var signedOutMessage = "YouTube no longer accepts the sign-in. Sign in again."

    private fun browse(id: String): Page {
        val v = InnerTube.signed("browse", j("browseId" to id))
        if (v.find("itemSectionRenderer") == null && v.find("richGridRenderer") == null && v.find("tvBrowseRenderer") == null && v.find("playlistVideoListRenderer") == null) {
            // Signed out meanwhile (cookies revoked): say so.
            if (v.find("signInPromoRenderer") != null || (v.find("feedNudgeRenderer") != null && id != "FEwhat_to_watch")) throw YtException(signedOutMessage)
        }
        return Parse.page(v.g("contents") ?: v)
    }

    /** More of any signed-in list. */
    fun more(token: String): Page {
        val v = InnerTube.signed("browse", j("continuation" to token))
        return Parse.page(v.g("onResponseReceivedActions") ?: v.g("continuationContents") ?: v)
    }

    fun home(): Page = browse("FEwhat_to_watch")
    fun subscriptionsFeed(): Page = browse("FEsubscriptions")
    fun history(): Page = browse("FEhistory")

    /** Watch later ("WL") or liked videos ("LL"), or one of your playlists. */
    fun playlist(id: String): Page = browse("VL$id")

    @Volatile
    private var subscribed: Set<String>? = null

    /** The channels you're subscribed to (all pages). */
    fun channels(): List<Channel> {
        var page = browse("FEchannels")
        val out = ArrayList<Channel>()
        repeat(20) {
            out += page.items.mapNotNull { (it as? Item.C)?.channel }
            val t = page.continuation ?: return@repeat
            page = more(t)
        }
        subscribed = out.map { it.id }.toSet()
        return out
    }

    /** Whether you're subscribed (as far as the last list said; null when unknown). */
    fun isSubscribed(id: String): Boolean? = subscribed?.contains(id)

    /**
     * Changes something in the account. It only counts as done with an answer from YouTube itself: a web page (of a
     * Wi-Fi sign-in, say) doesn't, and when no answer comes it isn't known.
     */
    private fun change(endpoint: String, body: Map<String, JsonElement>): JsonObject {
        val v = try {
            InnerTube.signed(endpoint, body)
        } catch (e: YtException) {
            throw e.sentTo?.let { SentOnException(it) } ?: e
        } catch (e: IOException) {
            // Never got to YouTube at all: those say so themselves.
            if (e is UnknownHostException || e is ConnectException || e is SSLException) throw e
            throw UnsureException(e)
        }
        return v as? JsonObject ?: unexpected()
    }

    private fun unexpected(): Nothing = throw SerializationException("not an answer from YouTube")

    fun subscribe(channelId: String, on: Boolean) {
        change(if (on) "subscription/subscribe" else "subscription/unsubscribe", j("channelIds" to listOf(channelId)))
        val s = (subscribed ?: emptySet()).toMutableSet()
        if (on) s += channelId else s -= channelId
        subscribed = s
    }

    /** "like", "dislike" or "none". */
    fun rate(videoId: String, rating: String) {
        val ep = when (rating) {
            "like" -> "like/like"
            "dislike" -> "like/dislike"
            else -> "like/removelike"
        }
        change(ep, j("target" to mapOf("videoId" to videoId)))
    }

    /** Your playlists, and whether [videoId] is in each: (id, title, contains). */
    fun playlistsFor(videoId: String): List<Triple<String, String, Boolean>> {
        val v = InnerTube.signed("playlist/get_add_to_playlist", j("videoIds" to listOf(videoId)))
        val out = v.findAll("playlistAddToOptionRenderer").mapNotNull { o ->
            val id = o.g("playlistId").str() ?: return@mapNotNull null
            Triple(id, Text.text(o.g("title")), o.g("containsSelectedVideos").str() == "ALL")
        }.toMutableList()
        // Newer answers: list items with a toggle.
        if (out.isEmpty()) {
            for (i in v.findAll("listItemViewModel")) {
                val pid = i.find("playlistId").str() ?: continue
                out += Triple(pid, Text.text(i.g("title")), i.find("isToggled").bool() == true)
            }
        }
        return out
    }

    fun addToPlaylist(playlistId: String, videoId: String, add: Boolean, failed: String = "YouTube didn't change the playlist") {
        val action = if (add) mapOf("action" to "ACTION_ADD_VIDEO", "addedVideoId" to videoId) else mapOf("action" to "ACTION_REMOVE_VIDEO_BY_VIDEO_ID", "removedVideoId" to videoId)
        val v = change("browse/edit_playlist", j("playlistId" to playlistId, "actions" to listOf(action)))
        if ((v.g("status").str() ?: unexpected()) != "STATUS_SUCCEEDED") throw YtException(failed)
    }

    /** A new private playlist with [videoId] in it. */
    fun createPlaylist(title: String, videoId: String): String =
        change("playlist/create", j("title" to title, "videoIds" to listOf(videoId), "privacyStatus" to "PRIVATE")).g("playlistId").str()?.takeIf { it.isNotEmpty() } ?: unexpected()

    /** Your rating of a video on the watch page answer: "like", "dislike" or "none". */
    fun ratingIn(next: JsonElement): String = when (next.find("likeStatus").str()) {
        "LIKE" -> "like"
        "DISLIKE" -> "dislike"
        else -> "none"
    }

    /**
     * Marks a video watched up to [posS] (your history, and where it resumes on your other devices): the player
     * answer's playback tracking addresses, as youtube.com and yt-dlp's --mark-watched use them.
     */
    fun markWatched(videoId: String, posS: Double, lenS: Double) {
        val t = tracking(videoId) ?: return
        report(t, newCpn(), posS, lenS, first = true)
    }

    /** The two addresses a playback is reported to, from the signed-in player answer. */
    data class Tracking(val videoId: String, val playback: String?, val watchtime: String?)

    /** One playback's id, as the players make it (16 characters; YouTube ties the reports of one playback together by it). */
    fun newCpn(): String {
        val alphabet = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789-_"
        val rnd = SecureRandom()
        return (0 until 16).map { alphabet[rnd.nextInt(64)] }.joinToString("")
    }

    /** Asks the signed-in client once per video; null when YouTube gives no tracking addresses. */
    fun tracking(videoId: String): Tracking? {
        val v = PlayerApi.ask(Clients.signedIn(), videoId)
        val t = Tracking(videoId, v.at("/playbackTracking/videostatsPlaybackUrl/baseUrl").str(), v.at("/playbackTracking/videostatsWatchtimeUrl/baseUrl").str())
        return t.takeIf { it.playback != null || it.watchtime != null }
    }

    /**
     * The address of one report: [full] is the watch-time report (how far you are: what other devices resume from),
     * else the "playback started" one (the history entry). The parameters are yt-dlp's.
     */
    fun trackingUrl(base: String, cpn: String, posS: Double, lenS: Double, full: Boolean): String {
        val qIdx = base.indexOf('?')
        val head = if (qIdx >= 0) base.substring(0, qIdx) else base
        val keep = (if (qIdx >= 0) base.substring(qIdx + 1) else "").split('&').filter { it.isNotEmpty() && it.substringBefore('=') !in setOf("ver", "cpn", "cmt", "el", "st", "et") }
        val at = if (lenS > 0) minOf(posS, lenS) else posS
        val add = mutableListOf("ver=2", "cpn=$cpn", "cmt=${"%.1f".format(java.util.Locale.ROOT, at)}", "el=detailpage")
        if (full) add += listOf("st=0", "et=${"%.1f".format(java.util.Locale.ROOT, at)}")
        return head + "?" + (keep + add).joinToString("&")
    }

    /** Sends the reports: the first time both, afterwards only how far you are. True when YouTube took the position. */
    fun report(t: Tracking, cpn: String, posS: Double, lenS: Double, first: Boolean): Boolean {
        val auth = YtConfig.auth.headers(Clients.signedIn().key)
        if (auth.isEmpty()) return false
        if (first) t.playback?.let { runCatching { Http.get(trackingUrl(it, cpn, posS, lenS, full = false), auth) } }
        return t.watchtime?.let { runCatching { Http.get(trackingUrl(it, cpn, posS, lenS, full = true), auth).ok }.getOrDefault(false) } ?: false
    }

    /** Your playlists (the Playlists page, or the library's shelf). */
    fun playlists(): Page {
        val p = browse("FEplaylist_aggregation")
        if (p.items.any { it is Item.P }) return p
        return Page(browse("FElibrary").items.filter { it is Item.P })
    }
}
