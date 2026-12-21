package com.vknxworks.tubectrl.data.yt

import kotlinx.serialization.json.JsonElement

/** The watch page's details (the "next" endpoint): likes, the channel, chapters, related videos and comments. */
data class WatchInfo(
    val title: String = "",
    val views: Long? = null,
    /** "Dec 13, 2026" or "Streamed live on …". */
    val date: String = "",
    val likesText: String = "",
    val channel: String = "",
    val channelId: String = "",
    val channelAvatar: String? = null,
    val subscribers: String = "",
    val description: String = "",
    val chapters: List<Chapter> = emptyList(),
    val related: List<Video> = emptyList(),
    val relatedMore: String? = null,
    val commentsToken: String? = null,
    val commentCount: String = "",
    /** Your rating when signed in: "like", "dislike" or "none". */
    val myRating: String = "none",
)

object Watch {
    fun info(id: String): WatchInfo = parse(InnerTube.watch("next", j("videoId" to id, "contentCheckOk" to true, "racyCheckOk" to true)))

    fun parse(v: JsonElement): WatchInfo {
        var w = WatchInfo(myRating = Me.ratingIn(v))
        v.find("videoPrimaryInfoRenderer")?.let { p ->
            // originalViewCount is "0" on some videos now: then the text ("1,234,567 views").
            val views = p.at("/viewCount/videoViewCountRenderer/originalViewCount").str()?.toLongOrNull()?.takeIf { it > 0 }
                ?: p.at("/viewCount/videoViewCountRenderer/viewCount")?.let { Text.parseCount(Text.text(it)) }
            w = w.copy(title = Text.field(p, "title"), views = views, date = Text.field(p, "dateText"))
        }
        v.find("videoSecondaryInfoRenderer")?.let { s ->
            s.at("/owner/videoOwnerRenderer")?.let { o ->
                w = w.copy(
                    channel = Text.field(o, "title"),
                    channelId = o.at("/navigationEndpoint/browseEndpoint/browseId").str() ?: "",
                    channelAvatar = Text.smallThumb(o.g("thumbnail")),
                    subscribers = Text.field(o, "subscriberCountText"),
                )
            }
            w = w.copy(description = Text.text(s.g("attributedDescription")))
        }
        v.find("likeButtonViewModel")?.find("title").str()?.let { w = w.copy(likesText = it) }
        // Chapters: the player bar's markers, else the description's chapter list.
        var chapters = v.findAll("chapterRenderer").map { c -> Chapter(Text.field(c, "title"), c.g("timeRangeStartMillis").num() ?: 0, Text.bestThumb(c.g("thumbnail"))) }
        if (chapters.isEmpty()) {
            val list = ArrayList<Chapter>()
            for (m in v.findAll("macroMarkersListItemRenderer")) {
                val secs = Text.parseClock(Text.field(m, "timeDescription")) ?: continue
                if (list.none { it.startMs == secs * 1000L }) list += Chapter(Text.field(m, "title"), secs * 1000L, Text.bestThumb(m.g("thumbnail")))
            }
            chapters = list
        }
        w = w.copy(chapters = chapters)
        v.at("/contents/twoColumnWatchNextResults/secondaryResults")?.let { sec ->
            w = w.copy(related = Parse.videos(sec), relatedMore = Parse.continuation(sec))
        }
        // Comments: the item section for them holds the first token.
        var token: String? = null
        for (s in v.findAll("itemSectionRenderer")) {
            if (s.g("sectionIdentifier").str() == "comment-item-section" && token == null) token = Parse.continuation(s)
        }
        var count = ""
        for (p in v.findAll("engagementPanelSectionListRenderer")) {
            if (p.g("panelIdentifier").str() == "engagement-panel-comments-section") {
                p.at("/header/engagementPanelTitleHeaderRenderer")?.let { count = Text.field(it, "contextualInfo") }
                if (token == null) token = Parse.continuation(p)
            }
        }
        return w.copy(commentsToken = token, commentCount = count)
    }

    /** More related videos. */
    fun moreRelated(token: String): Page {
        val v = InnerTube.watch("next", j("continuation" to token))
        return Parse.page(v.g("onResponseReceivedEndpoints") ?: v)
    }

    /** Chapters written in the description ("00:00 Intro" lines), for videos without real ones. */
    fun chaptersFromDescription(desc: String): List<Chapter> {
        val out = ArrayList<Chapter>()
        for (line in desc.lines()) {
            val l = line.trim()
            val first = l.split(Regex("\\s+")).firstOrNull() ?: ""
            val stamp = first.trim { !it.isDigit() && it != ':' }
            if (!stamp.contains(':')) continue
            val secs = Text.parseClock(stamp) ?: continue
            val title = l.substring(first.length).trim().trimStart('-', '–', '|', ':').trim()
            out += Chapter(title, secs * 1000L)
        }
        // Real chapter lists start at 0:00 and go up.
        return if (out.size >= 2 && out[0].startMs == 0L && out.zipWithNext().all { (a, b) -> a.startMs < b.startMs }) out else emptyList()
    }
}
