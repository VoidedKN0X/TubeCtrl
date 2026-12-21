package com.vknxworks.tubectrl.data.yt

import kotlinx.serialization.json.JsonElement

data class Comment(
    val id: String = "",
    val author: String = "",
    val authorId: String = "",
    val avatar: String? = null,
    val text: String = "",
    val published: String = "",
    val likes: String = "",
    val replyCount: String = "",
    val repliesToken: String? = null,
    val pinned: Boolean = false,
    val byCreator: Boolean = false,
    val hearted: Boolean = false,
)

data class CommentPage(
    val comments: List<Comment> = emptyList(),
    val next: String? = null,
    /** "Top" and "Newest first" with their tokens, from the first page. */
    val sortTokens: List<Pair<String, String>> = emptyList(),
)

/** Comments, read only: the threads in YouTube's order, their replies, top or newest first. */
object Comments {
    private fun payloads(v: JsonElement): Map<String, JsonElement> {
        val map = HashMap<String, JsonElement>()
        for (m in v.at("/frameworkUpdates/entityBatchUpdate/mutations").arr()) {
            val p = m.at("/payload/commentEntityPayload") ?: continue
            val k = m.g("entityKey").str() ?: p.g("key").str() ?: continue
            map[k] = p
        }
        return map
    }

    private fun fromPayload(p: JsonElement): Comment {
        val props = p.g("properties")
        val author = p.g("author")
        val toolbar = p.g("toolbar")
        return Comment(
            id = props.g("commentId").str() ?: "",
            author = author.g("displayName").str() ?: "",
            authorId = author.g("channelId").str() ?: "",
            avatar = author.g("avatarThumbnailUrl").str(),
            text = props.at("/content/content").str() ?: "",
            published = props.g("publishedTime").str() ?: "",
            likes = (toolbar.g("likeCountNotliked").str() ?: "").trim(),
            replyCount = (toolbar.g("replyCount").str() ?: "").trim(),
            byCreator = author.g("isCreator").bool() == true,
            hearted = !toolbar.g("heartActiveTooltip").str().isNullOrEmpty(),
        )
    }

    private fun tokenOf(c: JsonElement?): String? =
        c.at("/continuationEndpoint/continuationCommand/token").str() ?: c.at("/button/buttonRenderer/command/continuationCommand/token").str()

    /** One page of comments (or replies) from [token]. */
    fun page(token: String): CommentPage = parse(InnerTube.watch("next", j("continuation" to token)))

    fun parse(v: JsonElement): CommentPage {
        val map = payloads(v)
        val comments = ArrayList<Comment>()
        var next: String? = null
        val lists = v.g("onResponseReceivedEndpoints").arr().flatMap { e ->
            listOf("reloadContinuationItemsCommand", "appendContinuationItemsAction").mapNotNull { k -> e.g(k).g("continuationItems") }
        }
        for (list in lists) {
            for (it in list.arr()) {
                val th = it.g("commentThreadRenderer")
                val cv = it.g("commentViewModel")
                val cont = it.g("continuationItemRenderer")
                when {
                    th != null -> {
                        val key = th.at("/commentViewModel/commentViewModel/commentKey").str() ?: ""
                        val p = map[key] ?: continue
                        val pinned = th.g("renderingPriority").str() == "RENDERING_PRIORITY_PINNED_COMMENT" || th.at("/commentViewModel/commentViewModel/pinnedText") != null
                        val replies = th.at("/replies/commentRepliesRenderer/contents").arr().firstNotNullOfOrNull { r -> r.g("continuationItemRenderer")?.let(::tokenOf) }
                        comments += fromPayload(p).copy(pinned = pinned, repliesToken = replies)
                    }
                    cv != null -> map[cv.g("commentKey").str() ?: ""]?.let { comments += fromPayload(it) }
                    cont != null -> next = tokenOf(cont)
                }
            }
        }
        val sorts = v.find("sortFilterSubMenuRenderer").g("subMenuItems").arr().mapNotNull { i ->
            i.at("/serviceEndpoint/continuationCommand/token").str()?.let { Text.field(i, "title") to it }
        }
        return CommentPage(comments, next, sorts)
    }
}

/** YouTube links: watch, youtu.be, /shorts/, /live/, /embed/, music., m., /channel/, /@handle, /c/, /user/, /playlist, vnd.youtube: and a bare ID. */
object Links {
    sealed class Target {
        /** A video and where to start (seconds). */
        data class Video(val id: String, val start: Int? = null) : Target()
        data class Short(val id: String) : Target()
        /** A channel ID ("UC…") or a path to resolve ("@handle", "c/name"). */
        data class Channel(val ref: String) : Target()
        data class Playlist(val id: String) : Target()
        data class Search(val query: String) : Target()
    }

    fun validId(s: String) = s.length == 11 && s.all { it.isLetterOrDigit() && it.code < 128 || it == '-' || it == '_' }

    /** "1h2m3s", "90", "90s" to seconds. */
    fun parseT(t: String): Int? {
        t.trimEnd('s').toIntOrNull()?.let { return it }
        var total = 0
        val num = StringBuilder()
        for (c in t) {
            if (c.isDigit()) {
                num.append(c)
            } else {
                val n = num.toString().toIntOrNull() ?: return null
                num.clear()
                total += n * when (c) {
                    'h' -> 3600
                    'm' -> 60
                    's' -> 1
                    else -> return null
                }
            }
        }
        return total
    }

    private fun query(q: String?): Map<String, String> = q.orEmpty().split('&').filter { it.isNotEmpty() }.associate {
        val k = java.net.URLDecoder.decode(it.substringBefore('='), "UTF-8")
        val v = java.net.URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
        k to v
    }.let { m -> LinkedHashMap(m) }

    fun parse(input: String): Target? {
        val s0 = input.trim()
        if (validId(s0)) return Target.Video(s0)
        // vnd.youtube:ID, vnd.youtube://ID, vnd.youtube://www.youtube.com/watch?v=…
        val s = when {
            s0.startsWith("vnd.youtube:") -> {
                val rest = s0.removePrefix("vnd.youtube:").trimStart('/')
                val head = rest.split('?', '&').firstOrNull() ?: ""
                if (validId(head)) return Target.Video(rest.substring(0, 11))
                "https://$rest"
            }
            s0.startsWith("youtube://") -> "https://" + s0.removePrefix("youtube://")
            s0.startsWith("http://") || s0.startsWith("https://") -> s0
            s0.contains("youtube.com/") || s0.contains("youtu.be/") -> "https://$s0"
            else -> return null
        }
        val u = runCatching { java.net.URI(s) }.getOrNull() ?: return null
        val host = (u.host ?: return null).removePrefix("www.").removePrefix("m.").removePrefix("music.")
        val q = runCatching { query(u.rawQuery) }.getOrDefault(emptyMap())
        val t = (q["t"] ?: q["start"])?.let(::parseT)
        val segs = (u.path ?: "").split('/').filter { it.isNotEmpty() }
        if (host == "youtu.be") {
            val id = segs.firstOrNull() ?: return null
            return if (validId(id)) Target.Video(id, t) else null
        }
        if (host != "youtube.com" && host != "youtube-nocookie.com") return null
        val first = segs.firstOrNull()
        return when {
            first == "watch" -> {
                val id = q["v"]
                if (id != null && validId(id)) Target.Video(id, t) else q["list"]?.let { Target.Playlist(it) }
            }
            first == "shorts" -> segs.getOrNull(1)?.takeIf(::validId)?.let { Target.Short(it) }
            first == "live" || first == "embed" || first == "v" || first == "e" -> segs.getOrNull(1)?.takeIf(::validId)?.let { Target.Video(it, t) }
            first == "playlist" -> q["list"]?.let { Target.Playlist(it) }
            first == "channel" -> segs.getOrNull(1)?.let { Target.Channel(it) }
            first == "c" || first == "user" -> segs.getOrNull(1)?.let { Target.Channel("$first/$it") }
            first == "results" -> q["search_query"]?.let { Target.Search(it) }
            first != null && first.startsWith("@") -> Target.Channel(first)
            else -> null
        }
    }
}

/** Captions: YouTube's timed text (json3) for the chosen track, drawn by the player screen itself. */
object Captions {
    data class Cue(val startMs: Long, val endMs: Long, val text: String)

    class Track(val cues: List<Cue>) {
        /** The text on screen at [ms] (several cues at once are joined). */
        fun at(ms: Long): String {
            var end = cues.indexOfFirst { it.startMs > ms }
            if (end < 0) end = cues.size
            val lines = ArrayList<String>()
            for (c in cues.subList(0, end).asReversed().take(8)) {
                if (ms < c.endMs && c.text.isNotBlank()) lines.add(0, c.text.trim())
            }
            return lines.joinToString("\n")
        }
    }

    fun parse(v: JsonElement): Track {
        val cues = ArrayList<Cue>()
        for (e in v.g("events").arr()) {
            val segs = e.g("segs") ?: continue
            val text = segs.arr().mapNotNull { it.g("utf8").str() }.joinToString("")
            if (text.isBlank()) continue
            val start = e.g("tStartMs").num() ?: 0
            cues += Cue(start, start + (e.g("dDurationMs").num() ?: 2000), text)
        }
        cues.sortBy { it.startMs }
        // Auto-generated captions overlap (each line stays until the next one ends): cut them off.
        for (i in 0 until cues.size - 1) {
            val next = cues[i + 1].startMs
            if (cues[i].endMs > next && cues[i].text.contains('\n')) cues[i] = cues[i].copy(endMs = next)
        }
        return Track(cues)
    }

    /** Fetches a caption track, translated into [translate] when given. */
    fun fetch(url: String, translate: String?, empty: String = "YouTube sent no captions"): Track {
        var u = "$url&fmt=json3"
        if (translate != null) u += "&tlang=$translate"
        val text = Http.getText(u)
        if (text.isBlank()) throw YtException(empty)
        return parse(parseJson(text))
    }
}
