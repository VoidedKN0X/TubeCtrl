package com.vknxworks.tubectrl.data.yt

import java.time.OffsetDateTime

/**
 * The subscriptions feed: each channel's public RSS feed (its 15 newest uploads, with exact dates), fetched a few
 * at a time, as NewPipe's fast mode does. A channel whose feed fails is read from its Videos tab instead.
 */
object Feed {
    private fun unescape(s: String) = s.replace("&quot;", "\"").replace("&apos;", "'").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")

    private fun tag(s: String, name: String): String? {
        val open = "<$name"
        val start = s.indexOf(open).takeIf { it >= 0 } ?: return null
        val after = s.substring(start + open.length)
        val gt = after.indexOf('>').takeIf { it >= 0 } ?: return null
        if (after.substring(0, gt).endsWith("/")) return ""
        val body = after.substring(gt + 1)
        val end = body.indexOf("</$name>").takeIf { it >= 0 } ?: return null
        return body.substring(0, end)
    }

    private fun attr(s: String, name: String, attr: String): String? {
        val start = s.indexOf("<$name ").takeIf { it >= 0 } ?: return null
        val rest = s.substring(start)
        val end = rest.indexOf('>').takeIf { it >= 0 } ?: return null
        val el = rest.substring(0, end)
        val key = "$attr=\""
        val a = el.indexOf(key).takeIf { it >= 0 }?.plus(key.length) ?: return null
        val b = el.indexOf('"', a).takeIf { it >= 0 } ?: return null
        return el.substring(a, b)
    }

    /** RFC 3339 ("2026-12-13T17:00:15+00:00") to Unix seconds. */
    fun parseDate(s: String): Long? = runCatching { OffsetDateTime.parse(s.trim()).toEpochSecond() }.getOrNull()

    /** The videos in an RSS feed. */
    fun parse(xml: String): List<Video> {
        val chunks = xml.split("<entry>")
        val channelName = tag(chunks[0], "title")?.let(::unescape) ?: ""
        return chunks.drop(1).mapNotNull { e ->
            val id = tag(e, "yt:videoId") ?: return@mapNotNull null
            val cid = tag(e, "yt:channelId")?.let { if (it.startsWith("UC")) it else "UC$it" } ?: ""
            val link = attr(e, "link", "href") ?: ""
            Video(
                id = id,
                title = tag(e, "title")?.let(::unescape) ?: "",
                channel = tag(e, "name")?.let(::unescape) ?: channelName,
                channelId = cid,
                views = attr(e, "media:statistics", "views")?.toLongOrNull(),
                publishedAt = tag(e, "published")?.let(::parseDate),
                short = link.contains("/shorts/"),
            )
        }
    }

    /** One channel's newest uploads. */
    fun channel(id: String): List<Video> {
        val xml = runCatching { Http.getText("${YtConfig.innertubeBase ?: "https://www.youtube.com"}/feeds/videos.xml?channel_id=$id") }.getOrNull()
        if (xml != null && xml.contains("<feed")) return parse(xml)
        // The feed is down now and then: the Videos tab instead (no exact dates there).
        val p = ChannelApi.tab(id, ChannelApi.TABS[0].second, Channel(id = id))
        val now = System.currentTimeMillis() / 1000
        return p.videos().map { v -> v.copy(publishedAt = Text.parseRelative(v.published)?.let { (n, u) -> now - n * Text.unitSeconds(u) }) }
    }
}
