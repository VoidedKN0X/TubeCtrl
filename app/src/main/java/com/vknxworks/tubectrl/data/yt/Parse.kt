package com.vknxworks.tubectrl.data.yt

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Turning InnerTube answers into items. Instead of following fixed paths (which YouTube moves around every few
 * weeks), the whole answer is walked and every shape TubeCtrl knows is picked up wherever it sits: the old
 * renderers (videoRenderer, gridVideoRenderer, playlistVideoRenderer, reelItemRenderer, channelRenderer,
 * playlistRenderer), the new view models (lockupViewModel, shortsLockupViewModel) and the TV client's tiles.
 * Ads (adSlotRenderer, promotedVideoRenderer, …) are never picked up.
 */
object Parse {
    /** Keys that are never walked into: ads, page furniture, the player's own overlays. */
    private val SKIP = setOf(
        "adSlotRenderer", "promotedSparklesWebRenderer", "promotedVideoRenderer", "displayAdRenderer", "searchPyvRenderer",
        "adSlotAndLayoutMetadata", "playerAds", "adPlacements", "topbar", "frameworkUpdates", "playerOverlays", "menu",
        "menuButton", "header", "engagementPanels", "responseContext", "microformat", "overlay", "thumbnailOverlays", "sheetViewModel",
    )

    /** Every item in [v], in order, each once. */
    fun items(v: JsonElement?): List<Item> {
        val out = ArrayList<Item>()
        walk(v, out)
        val seen = HashSet<String>()
        return out.filter { it.id.isNotEmpty() && seen.add(it.id) }
    }

    fun videos(v: JsonElement?): List<Video> = items(v).mapNotNull { (it as? Item.V)?.video }

    fun page(v: JsonElement?): Page = Page(items(v), continuation(v))

    private fun walk(v: JsonElement?, out: MutableList<Item>) {
        when (v) {
            is JsonObject -> for ((k, x) in v) {
                if (k in SKIP) continue
                val item = parseOne(k, x)
                if (item != null) {
                    out.add(item)
                    continue
                }
                walk(x, out)
            }
            is JsonArray -> v.forEach { walk(it, out) }
            else -> {}
        }
    }

    private fun parseOne(key: String, v: JsonElement): Item? = when (key) {
        "videoRenderer", "compactVideoRenderer", "gridVideoRenderer", "videoCardRenderer" -> videoRenderer(v)?.let { Item.V(it) }
        "playlistVideoRenderer", "playlistPanelVideoRenderer" -> playlistVideo(v)?.let { Item.V(it) }
        "reelItemRenderer" -> reelItem(v)?.let { Item.V(it) }
        "shortsLockupViewModel" -> shortsLockup(v)?.let { Item.V(it) }
        "lockupViewModel" -> lockup(v)
        "channelRenderer", "gridChannelRenderer" -> channelRenderer(v)?.let { Item.C(it) }
        "tileRenderer" -> tile(v)
        "playlistRenderer", "gridPlaylistRenderer", "compactPlaylistRenderer" -> playlistRenderer(v)?.let { Item.P(it) }
        else -> null
    }

    /** A browseEndpoint anywhere under [v] that leads to a channel. */
    fun browseId(v: JsonElement?): String? = when (v) {
        is JsonObject -> v["browseEndpoint"].g("browseId").str()?.takeIf { it.startsWith("UC") } ?: v.values.firstNotNullOfOrNull { browseId(it) }
        is JsonArray -> v.firstNotNullOfOrNull { browseId(it) }
        else -> null
    }

    private fun badgeTexts(v: JsonElement): List<String> = v.g("badges").arr().mapNotNull { b ->
        b.g("metadataBadgeRenderer")?.let { m -> m.g("label").str() ?: m.g("style").str() ?: "" }
    }

    private fun videoRenderer(v: JsonElement): Video? {
        val id = v.g("videoId").str() ?: return null
        val owner = v.g("ownerText") ?: v.g("longBylineText") ?: v.g("shortBylineText")
        var length = Text.field(v, "lengthText")
        val viewsText = Text.field(v, "viewCountText")
        val live = badgeTexts(v).any { it.contains("LIVE") } || viewsText.contains("watching")
        if (length.isEmpty()) {
            // The time sits in an overlay on newer answers.
            length = v.g("thumbnailOverlays").arr().firstNotNullOfOrNull { o -> o.g("thumbnailOverlayTimeStatusRenderer")?.let { Text.field(it, "text") } } ?: ""
        }
        // Lists fetched with your account say how far you got (the red line under a picture on youtube.com).
        val watched = v.g("thumbnailOverlays").arr().firstNotNullOfOrNull { o -> o.g("thumbnailOverlayResumePlaybackRenderer")?.g("percentDurationWatched")?.numOrStr()?.toInt() }?.takeIf { it in 1..100 }
        return Video(
            watchedPercent = watched,
            id = id,
            title = Text.field(v, "title"),
            channel = Text.text(owner),
            channelId = browseId(owner) ?: "",
            durationS = Text.parseClock(length),
            views = Text.parseCount(viewsText),
            published = Text.field(v, "publishedTimeText"),
            live = live,
            upcoming = v.g("upcomingEventData") != null,
            short = v.at("/navigationEndpoint/reelWatchEndpoint") != null,
            channelAvatar = Text.smallThumb(v.at("/channelThumbnailSupportedRenderers/channelThumbnailWithLinkRenderer/thumbnail")) ?: Text.smallThumb(v.g("channelThumbnail")),
            thumbnail = if (live) Text.bestThumb(v.g("thumbnail")) else null,
        )
    }

    private fun playlistVideo(v: JsonElement): Video? {
        val id = v.g("videoId").str() ?: return null
        val byline = v.g("shortBylineText") ?: v.g("longBylineText")
        // "1.2M views • 3 years ago"
        val parts = Text.field(v, "videoInfo").split('•', '·').map { it.trim() }
        val length = Text.field(v, "lengthText")
        val ls = v.g("lengthSeconds")
        return Video(
            id = id,
            title = Text.field(v, "title"),
            channel = Text.text(byline),
            channelId = browseId(byline) ?: "",
            durationS = (ls.str()?.toIntOrNull() ?: ls.num()?.toInt()) ?: Text.parseClock(length),
            views = parts.getOrNull(0)?.let { Text.parseCount(it) },
            published = parts.getOrNull(1) ?: "",
        )
    }

    private fun reelItem(v: JsonElement): Video? {
        val id = v.g("videoId").str() ?: return null
        return Video(id = id, title = Text.field(v, "headline"), views = Text.parseCount(Text.field(v, "viewCountText")), short = true)
    }

    private fun shortsLockup(v: JsonElement): Video? {
        val id = v.at("/onTap/innertubeCommand/reelWatchEndpoint/videoId").str() ?: v.g("entityId").str()?.substringAfterLast('-') ?: return null
        val title = Text.text(v.at("/overlayMetadata/primaryText")).ifEmpty { (v.g("accessibilityText").str() ?: "").substringBefore(',') }
        return Video(
            id = id,
            title = title,
            views = v.at("/overlayMetadata/secondaryText")?.let { Text.parseCount(Text.text(it)) },
            short = true,
            thumbnail = Text.bestThumb(v.g("thumbnail")),
        )
    }

    private fun isStat(t: String) = t.contains("view") || t.contains("watching") || t.contains("ago") || t.startsWith("Streamed") || t.startsWith("Premier") || t.startsWith("Scheduled")

    private fun lockup(v: JsonElement): Item? {
        val id = v.g("contentId").str() ?: return null
        val kind = v.g("contentType").str() ?: ""
        val md = v.at("/metadata/lockupMetadataViewModel") ?: return null
        val title = Text.text(md.g("title"))
        // The rows of metadata: each a list of parts ("Linus Tech Tips" | "1.7M views", "1 day ago"). Related
        // videos say just "219K" with an accessibility label "219 thousand views", and give the channel without a link.
        val parts = ArrayList<Pair<String, String?>>()
        var firstRowFirst: String? = null
        md.at("/metadata/contentMetadataViewModel/metadataRows").arr().forEachIndexed { ri, r ->
            r.g("metadataParts").arr().forEachIndexed { pi, p ->
                var t = Text.text(p.g("text"))
                val ch = browseId(p.g("text"))
                val a11y = p.g("accessibilityLabel").str() ?: ""
                if ((a11y.contains(" view") || a11y.contains(" watching")) && !t.contains("view") && !t.contains("watching")) {
                    t = "$t ${if (a11y.contains(" watching")) "watching" else "views"}"
                }
                // "17y ago" to "17 years ago" (what the rest of the app reads and translates).
                if (a11y.endsWith(" ago") && t.endsWith(" ago")) t = a11y
                if (ri == 0 && pi == 0 && ch == null) firstRowFirst = t
                if (t.isNotEmpty()) parts.add(t to ch)
            }
        }
        val channelPart = parts.firstOrNull { it.second != null }
            ?: firstRowFirst?.takeIf { it.isNotEmpty() && !isStat(it) && parts.size > 1 }?.let { it to null }
        val avatarCid = browseId(md.at("/image/decoratedAvatarViewModel"))
        val channelId = channelPart?.second ?: avatarCid ?: ""
        val channel = channelPart?.first ?: ""
        val badges = collectBadges(v.g("contentImage"))
        return when (kind) {
            "LOCKUP_CONTENT_TYPE_VIDEO", "LOCKUP_CONTENT_TYPE_SHORT", "" -> {
                val views = parts.firstOrNull { it.first.contains("view") || it.first.contains("watching") }?.let { Text.parseCount(it.first) }
                val published = parts.firstOrNull { val t = it.first; t.contains("ago") || t.startsWith("Streamed") || t.startsWith("Premier") || t.startsWith("Scheduled") }?.first ?: ""
                val live = badges.any { it == "LIVE" } || parts.any { it.first.contains("watching") }
                val upcoming = badges.any { it.equals("upcoming", ignoreCase = true) } || published.startsWith("Scheduled") || published.startsWith("Premieres")
                Item.V(
                    Video(
                        id = id,
                        title = title,
                        channel = channel,
                        channelId = channelId,
                        durationS = badges.firstNotNullOfOrNull { Text.parseClock(it) },
                        views = views,
                        published = published,
                        live = live,
                        upcoming = upcoming,
                        short = kind == "LOCKUP_CONTENT_TYPE_SHORT" || badges.any { it == "SHORTS" },
                        channelAvatar = Text.smallThumb(md.at("/image/decoratedAvatarViewModel/avatar/avatarViewModel/image")),
                        thumbnail = if (live) Text.bestThumb(v.at("/contentImage/thumbnailViewModel/image")) else null,
                    ),
                )
            }
            "LOCKUP_CONTENT_TYPE_PLAYLIST", "LOCKUP_CONTENT_TYPE_PODCAST", "LOCKUP_CONTENT_TYPE_ALBUM" -> {
                // Mixes (RD…) only play as a watch queue; they aren't real playlists.
                if (id.startsWith("RD")) return null
                val count = badges.firstNotNullOfOrNull { b -> b.trim().split(Regex("\\s+")).firstOrNull()?.replace(",", "")?.toIntOrNull() }
                val thumb = Text.bestThumb(v.at("/contentImage/collectionThumbnailViewModel/primaryThumbnail/thumbnailViewModel/image"))
                Item.P(Playlist(id, title, channel, channelId, count, thumb))
            }
            "LOCKUP_CONTENT_TYPE_CHANNEL" -> Item.C(Channel(id = id, name = title))
            else -> null
        }
    }

    /** Every badge text on a picture (duration, LIVE, SHORTS, "12 videos"). */
    private fun collectBadges(v: JsonElement?): List<String> {
        val out = ArrayList<String>()
        fun go(x: JsonElement?) {
            when (x) {
                is JsonObject -> {
                    x["thumbnailBadgeViewModel"]?.let { b ->
                        b.g("text").str()?.let { out.add(it) }
                        if (b.g("badgeStyle").str() == "THUMBNAIL_OVERLAY_BADGE_STYLE_LIVE") out.add("LIVE")
                    }
                    for ((k, y) in x) if (k != "thumbnailBadgeViewModel") go(y)
                }
                is JsonArray -> x.forEach { go(it) }
                else -> {}
            }
        }
        go(v)
        return out
    }

    private fun tile(v: JsonElement): Item? {
        val kind = v.g("contentType").str() ?: ""
        val title = Text.text(v.at("/metadata/tileMetadataRenderer/title"))
        val lines = ArrayList<String>()
        v.at("/metadata/tileMetadataRenderer/lines").arr().forEach { l ->
            l.at("/lineRenderer/items").arr().forEach { it2 ->
                val t = Text.text(it2.at("/lineItemRenderer/text"))
                if (t.isNotBlank() && t.trim() != "•") lines.add(t)
            }
        }
        val thumb = Text.bestThumb(v.at("/header/tileHeaderRenderer/thumbnail"))
        return when (kind) {
            "TILE_CONTENT_TYPE_VIDEO", "TILE_CONTENT_TYPE_SHORT" -> {
                val id = v.at("/onSelectCommand/watchEndpoint/videoId").str() ?: v.at("/onSelectCommand/reelWatchEndpoint/videoId").str() ?: v.g("contentId").str() ?: return null
                var duration: Int? = null
                var live = false
                for (o in v.g("header").findAll("thumbnailOverlayTimeStatusRenderer")) {
                    val t = Text.field(o, "text")
                    live = live || t == "LIVE" || o.g("style").str() == "LIVE"
                    duration = duration ?: Text.parseClock(t)
                }
                Item.V(
                    Video(
                        id = id,
                        title = title,
                        channel = lines.firstOrNull()?.takeIf { !it.contains("view") && !it.contains("ago") } ?: "",
                        channelId = browseId(v.g("menu")) ?: "",
                        durationS = duration,
                        views = lines.firstOrNull { it.contains("view") || it.contains("watching") }?.let { Text.parseCount(it) },
                        published = lines.firstOrNull { it.contains("ago") } ?: "",
                        live = live,
                        short = kind == "TILE_CONTENT_TYPE_SHORT",
                    ),
                )
            }
            "TILE_CONTENT_TYPE_CHANNEL" -> {
                val id = v.at("/onSelectCommand/browseEndpoint/browseId").str() ?: return null
                Item.C(Channel(id = id, name = title, avatar = thumb, subscribers = lines.firstOrNull { it.contains("subscriber") } ?: ""))
            }
            "TILE_CONTENT_TYPE_PLAYLIST" -> {
                val id = v.at("/onSelectCommand/watchEndpoint/playlistId").str() ?: v.at("/onSelectCommand/browseEndpoint/browseId").str()?.removePrefix("VL") ?: return null
                Item.P(Playlist(id = id, title = title, thumbnail = thumb))
            }
            else -> null
        }
    }

    private fun channelRenderer(v: JsonElement): Channel? {
        val id = v.g("channelId").str() ?: return null
        // Since 2024 the "subscribers" field holds the handle and the "videos" one the subscribers.
        val a = Text.field(v, "subscriberCountText")
        val b = Text.field(v, "videoCountText")
        val (handle, subs) = if (a.startsWith("@")) a to b else "" to a
        return Channel(id = id, name = Text.field(v, "title"), handle = handle, avatar = Text.smallThumb(v.g("thumbnail")), subscribers = subs)
    }

    private fun playlistRenderer(v: JsonElement): Playlist? {
        val id = v.g("playlistId").str() ?: return null
        val byline = v.g("shortBylineText") ?: v.g("longBylineText")
        val count = v.g("videoCount").str()?.replace(",", "")?.toIntOrNull() ?: Text.parseCount(Text.field(v, "videoCountText"))?.toInt()
        val thumb = Text.bestThumb(v.at("/thumbnails/0")) ?: Text.bestThumb(v.g("thumbnail"))
        return Playlist(id, Text.field(v, "title"), Text.text(byline), browseId(byline) ?: "", count, thumb)
    }

    /** The token for the next page: the last continuationItemRenderer (or nextContinuationData). */
    fun continuation(v: JsonElement?): String? {
        var found: String? = null
        fun go(x: JsonElement?) {
            when (x) {
                is JsonObject -> {
                    x["continuationItemRenderer"]?.let { c ->
                        (c.at("/continuationEndpoint/continuationCommand/token").str() ?: c.at("/button/buttonRenderer/command/continuationCommand/token").str())?.let { found = it }
                    }
                    x["nextContinuationData"].g("continuation").str()?.let { found = it }
                    for ((k, y) in x) if (k != "continuationItemRenderer" && k !in SKIP) go(y)
                }
                is JsonArray -> x.forEach { go(it) }
                else -> {}
            }
        }
        go(v)
        return found
    }

    /** Shelves with a title (richShelfRenderer, shelfRenderer, reelShelfRenderer): a topic channel's home. */
    fun shelves(v: JsonElement?): List<Shelf> {
        val out = ArrayList<Shelf>()
        fun go(x: JsonElement?) {
            when (x) {
                is JsonObject -> {
                    for (key in listOf("richShelfRenderer", "shelfRenderer", "reelShelfRenderer")) {
                        val s = x[key] ?: continue
                        val it = items(s.g("contents") ?: s.g("content") ?: s.g("items") ?: s)
                        if (it.isNotEmpty()) out.add(Shelf(Text.field(s, "title"), it))
                        return
                    }
                    for ((k, y) in x) if (k !in SKIP) go(y)
                }
                is JsonArray -> x.forEach { go(it) }
                else -> {}
            }
        }
        go(v)
        return out
    }
}
