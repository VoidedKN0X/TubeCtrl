package com.vknxworks.tubectrl.data.ext

import com.vknxworks.tubectrl.data.yt.Http
import com.vknxworks.tubectrl.data.yt.YtConfig
import com.vknxworks.tubectrl.data.yt.arr
import com.vknxworks.tubectrl.data.yt.bool
import com.vknxworks.tubectrl.data.yt.dbl
import com.vknxworks.tubectrl.data.yt.g
import com.vknxworks.tubectrl.data.yt.num
import com.vknxworks.tubectrl.data.yt.str
import kotlinx.serialization.json.JsonElement
import java.security.MessageDigest

/**
 * SponsorBlock (sponsor.ajay.app): segments people marked in videos (sponsors, self promotion, "like and
 * subscribe", intros, …), each skipped, offered with a button, only marked on the seek bar, or ignored, per
 * category as you set it. Asked privately: only the first four characters of the video ID's SHA-256 go to the
 * server, which answers for every video starting with them.
 */
object SponsorBlock {
    /** Categories and SponsorBlock's own colours. Names and descriptions are string resources (sb_cat_<key>). */
    val CATEGORIES = listOf(
        "sponsor" to 0x00D400,
        "selfpromo" to 0xFFFF00,
        "interaction" to 0xCC00FF,
        "intro" to 0x00FFFF,
        "outro" to 0x0202ED,
        "preview" to 0x008FD6,
        "music_offtopic" to 0xFF9900,
        "filler" to 0x7300FF,
        "poi_highlight" to 0xFF1684,
        "exclusive_access" to 0x008A5C,
    )

    /** What to do with a category: "auto", "auto_once", "manual", "show" or "off". */
    val ACTIONS = listOf("auto", "auto_once", "manual", "show", "off")

    fun defaultAction(cat: String): String = when (cat) {
        "sponsor" -> "auto"
        "selfpromo", "interaction", "poi_highlight", "exclusive_access" -> "manual"
        "intro", "outro", "preview", "filler" -> "show"
        "music_offtopic" -> "manual"
        else -> "off"
    }

    fun color(cat: String): Int = CATEGORIES.firstOrNull { it.first == cat }?.second ?: 0xAAAAAA

    data class Segment(
        val uuid: String,
        val category: String,
        /** "skip", "mute", "full", "poi" or "chapter". */
        val action: String,
        val startMs: Long,
        val endMs: Long,
        val votes: Long = 0,
        val locked: Boolean = false,
        val description: String = "",
    ) {
        fun contains(ms: Long) = ms >= startMs && ms < endMs
    }

    fun prefix(videoId: String): String =
        MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray()).joinToString("") { "%02x".format(it) }.substring(0, 4)

    /** The server (a mirror can be set; SponsorBlock's own by default). */
    fun server(): String = YtConfig.sponsorBlockServer().trim().trimEnd('/').ifEmpty { "https://sponsor.ajay.app" }

    /** The segments for [videoId], of every category (the settings decide what happens with each). */
    fun segments(videoId: String): List<Segment> {
        val cats = CATEGORIES.joinToString(",", "[", "]") { "\"${it.first}\"" }
        val url = "${server()}/api/skipSegments/${prefix(videoId)}?categories=${Http.enc(cats)}&actionTypes=${Http.enc("[\"skip\",\"mute\",\"full\",\"poi\",\"chapter\"]")}"
        val v = Http.getJson(url) ?: return emptyList()
        return parse(v, videoId)
    }

    fun parse(v: JsonElement, videoId: String): List<Segment> {
        val out = ArrayList<Segment>()
        for (entry in v.arr()) {
            if (entry.g("videoID").str() != videoId) continue
            for (s in entry.g("segments").arr()) {
                val seg = s.g("segment").arr()
                val a = seg.getOrNull(0).dbl() ?: 0.0
                val b = seg.getOrNull(1).dbl() ?: 0.0
                out += Segment(
                    uuid = s.g("UUID").str() ?: "",
                    category = s.g("category").str() ?: "",
                    action = s.g("actionType").str() ?: "skip",
                    startMs = (a * 1000).toLong(),
                    endMs = (b * 1000).toLong(),
                    votes = s.g("votes").num() ?: 0,
                    locked = s.g("locked").num() == 1L,
                    description = s.g("description").str() ?: "",
                )
            }
        }
        return out.sortedBy { it.startMs }
    }

    /** Tells SponsorBlock a segment was skipped (its view counter; anonymous, only when you allow it). */
    fun countSkip(uuid: String) {
        runCatching { Http.post("${server()}/api/viewedVideoSponsorTime?UUID=${Http.enc(uuid)}", emptyList(), ByteArray(0)) }
    }
}

/** Likes and dislikes from Return YouTube Dislike: YouTube hides dislikes, RYD estimates them. */
object Ryd {
    data class Votes(val likes: Long, val dislikes: Long)

    fun votes(videoId: String): Votes? {
        val v = Http.getJson("https://returnyoutubedislikeapi.com/votes?videoId=$videoId") ?: return null
        return Votes(v.g("likes").num() ?: 0, v.g("dislikes").num() ?: 0)
    }
}

/**
 * DeArrow (the SponsorBlock team's): titles and thumbnails people wrote and picked instead of clickbait ones.
 * Asked privately like SponsorBlock (a four-character hash prefix for many videos at once), kept in memory for
 * this session. Off unless switched on in Settings.
 */
object DeArrow {
    data class Branding(val title: String? = null, val thumbTime: Double? = null)

    private val cache = java.util.concurrent.ConcurrentHashMap<String, Branding>()
    private val asked = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    fun cached(id: String): Branding? = cache[id]

    fun thumbUrl(id: String, time: Double): String = "https://dearrow-thumb.ajay.app/api/v1/getThumbnail?videoID=$id&time=$time"

    /** A leading ">" means "leave the case as it is". */
    private fun clean(t: String) = t.trimStart('>').trim()

    fun parse(v: JsonElement): Branding {
        fun ok(x: JsonElement) = x.g("locked").bool() == true || (x.g("votes").num() ?: 0) >= 0
        val title = v.g("titles").arr().firstOrNull { ok(it) }?.takeIf { it.g("original").bool() != true }?.g("title").str()?.let(::clean)
        val thumb = v.g("thumbnails").arr().firstOrNull { ok(it) }?.takeIf { it.g("original").bool() != true }?.g("timestamp").dbl()
        return Branding(title, thumb)
    }

    /** Fetches the branding for these videos (one request per hash prefix not asked before). */
    fun fetch(ids: List<String>) {
        val prefixes = ids.map { SponsorBlock.prefix(it) }.filter { asked.add(it) }.distinct()
        val server = SponsorBlock.server()
        for (p in prefixes) {
            val v = runCatching { Http.getJson("$server/api/branding/$p") }.getOrNull() as? kotlinx.serialization.json.JsonObject ?: continue
            for ((id, b) in v) cache[id] = parse(b)
        }
    }
}
