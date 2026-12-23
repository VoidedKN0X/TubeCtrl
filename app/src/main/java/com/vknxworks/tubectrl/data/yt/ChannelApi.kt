package com.vknxworks.tubectrl.data.yt

import kotlinx.serialization.json.JsonElement

data class ChannelPage(
    val channel: Channel,
    val banner: String? = null,
    val description: String = "",
    /** The tabs the channel has (of videos, shorts, streams, playlists) and their params. */
    val tabs: List<Pair<String, String>> = emptyList(),
    /** The Videos tab's first page. */
    val first: Page = Page(),
)

/** Channels: the header and the Videos, Shorts, Live and Playlists tabs, page by page. Handles are resolved. */
object ChannelApi {
    val TABS = listOf(
        "videos" to "EgZ2aWRlb3PyBgQKAjoA",
        "shorts" to "EgZzaG9ydHPyBgUKA5oBAA%3D%3D",
        "streams" to "EgdzdHJlYW1z8gYECgJ6AA%3D%3D",
        "playlists" to "EglwbGF5bGlzdHPyBgQKAkIA",
    )

    /** "UC…" as is; "@handle", "c/name", "user/name" or a whole address through resolve_url. */
    fun resolve(idOrUrl: String, notFound: String = "This channel doesn't exist"): String {
        val s = idOrUrl.trim()
        if (s.startsWith("UC") && s.length == 24) return s
        val url = if (s.startsWith("http")) s else "https://www.youtube.com/${s.trimStart('/')}"
        val v = InnerTube.web("navigation/resolve_url", j("url" to url))
        return v.at("/endpoint/browseEndpoint/browseId").str() ?: throw YtException(notFound)
    }

    fun header(v: JsonElement, id: String): Triple<Channel, String?, String> {
        var c = Channel(id = id)
        var description = ""
        v.find("channelMetadataRenderer")?.let { m ->
            c = c.copy(name = m.g("title").str() ?: "", avatar = Text.smallThumb(m.g("avatar")))
            description = m.g("description").str() ?: ""
            m.g("vanityChannelUrl").str()?.substringAfterLast('/')?.takeIf { it.startsWith("@") }?.let { c = c.copy(handle = it) }
        }
        var banner: String? = null
        val h = v.find("pageHeaderViewModel")
        if (h != null) {
            if (c.name.isEmpty()) c = c.copy(name = Text.text(h.at("/title/dynamicTextViewModel/text")))
            h.at("/image/decoratedAvatarViewModel/avatar/avatarViewModel/image")?.let { img -> if (c.avatar == null) c = c.copy(avatar = Text.smallThumb(img)) }
            banner = Text.bestThumb(h.at("/banner/imageBannerViewModel/image"))
            val parts = h.at("/metadata/contentMetadataViewModel/metadataRows").arr().flatMap { r -> r.g("metadataParts").arr().map { Text.text(it.g("text")) } }
            for (p in parts) {
                when {
                    p.startsWith("@") && c.handle.isEmpty() -> c = c.copy(handle = p)
                    p.contains("subscriber") -> c = c.copy(subscribers = p)
                    p.contains("video") -> c = c.copy(videoCount = p)
                }
            }
        } else {
            v.find("c4TabbedHeaderRenderer")?.let { h4 ->
                c = c.copy(subscribers = Text.text(h4.g("subscriberCountText")))
                banner = Text.bestThumb(h4.g("banner"))
            }
        }
        return Triple(c, banner, description)
    }

    private fun tabs(v: JsonElement): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        for (t in v.findAll("tabRenderer")) {
            val url = t.at("/endpoint/commandMetadata/webCommandMetadata/url").str() ?: ""
            val params = t.at("/endpoint/browseEndpoint/params").str() ?: ""
            for ((name, default) in TABS) if (url.endsWith("/$name")) out += name to params.ifEmpty { default }
        }
        return out.ifEmpty { TABS }
    }

    /** Fills in the channel's name on its own videos (its tabs leave it out). */
    private fun own(p: Page, c: Channel): Page = p.copy(items = p.items.map { i ->
        if (i is Item.V) Item.V(i.video.copy(channel = i.video.channel.ifEmpty { c.name }, channelId = i.video.channelId.ifEmpty { c.id })) else i
    })

    /** The channel's header and first page of videos. */
    fun open(idOrHandle: String): ChannelPage {
        val id = resolve(idOrHandle)
        val v = InnerTube.web("browse", j("browseId" to id, "params" to TABS[0].second))
        v.find("alertRenderer")?.let { alert -> if (v.find("channelMetadataRenderer") == null) throw YtException(Text.text(alert.g("text"))) }
        val (c, banner, description) = header(v, id)
        return ChannelPage(c, banner, description, tabs(v), own(Parse.page(v.g("contents") ?: v), c))
    }

    /** A tab's first page ([params] from [ChannelPage.tabs]). */
    fun tab(id: String, params: String, channel: Channel): Page {
        val v = InnerTube.web("browse", j("browseId" to id, "params" to params))
        return own(Parse.page(v.g("contents") ?: v), channel)
    }

    /** The next page of any browse list (channel tabs, playlists). */
    fun more(token: String, channel: Channel?): Page {
        val v = InnerTube.web("browse", j("continuation" to token))
        val p = Parse.page(v.g("onResponseReceivedActions") ?: v)
        return if (channel != null) own(p, channel) else p
    }

    /** Just the channel's name and picture (for subscriptions imported by ID only). */
    fun about(id: String): Channel = header(InnerTube.web("browse", j("browseId" to id)), id).first

    /** A topic channel's shelves (Explore on Home). */
    fun shelves(id: String): List<Shelf> = Parse.shelves(InnerTube.web("browse", j("browseId" to id)))
}

data class PlaylistPage(
    val id: String,
    val title: String = "",
    val channel: String = "",
    val channelId: String = "",
    val description: String = "",
    val countText: String = "",
    val first: Page = Page(),
)

/** Public playlists: title, owner, count and the videos, page by page. */
object PlaylistApi {
    fun open(id: String): PlaylistPage {
        val v = InnerTube.web("browse", j("browseId" to "VL$id"))
        (v.find("alertRenderer") ?: v.find("alertWithButtonRenderer"))?.let { a ->
            if (v.find("playlistVideoRenderer") == null && v.find("lockupViewModel") == null) throw YtException(Text.text(a.g("text")))
        }
        var p = PlaylistPage(id)
        v.find("playlistMetadataRenderer")?.let { m -> p = p.copy(title = m.g("title").str() ?: "", description = m.g("description").str() ?: "") }
        val h = v.find("pageHeaderViewModel")
        if (h != null) {
            if (p.title.isEmpty()) p = p.copy(title = Text.text(h.at("/title/dynamicTextViewModel/text")))
            for (r in h.at("/metadata/contentMetadataViewModel/metadataRows").arr()) {
                for (part in r.g("metadataParts").arr()) {
                    // The owner sits next to their picture ("by Music").
                    val t = Text.text(part.g("text") ?: part.at("/avatarStack/avatarStackViewModel/text"))
                    if (t.contains("video")) {
                        p = p.copy(countText = t)
                    } else if (p.channel.isEmpty() && t.isNotEmpty() && t != "Playlist") {
                        part.find("browseEndpoint").g("browseId").str()?.let { cid -> p = p.copy(channel = t.removePrefix("by "), channelId = cid) }
                    }
                }
            }
        } else {
            v.find("playlistHeaderRenderer")?.let { ph -> p = p.copy(channel = Text.field(ph, "ownerText"), countText = Text.field(ph, "numVideosText")) }
        }
        return p.copy(first = Parse.page(v.g("contents") ?: v))
    }
}

/** The Shorts feed: YouTube's own endless sequence (reel_watch_sequence), started without a seed. */
object ShortsApi {
    /** [visitor]: the visitor ID the list was asked with; its next pages are asked with the same one. */
    data class Sequence(val ids: List<String> = emptyList(), val next: String? = null, val visitor: String? = null)

    private fun entries(v: JsonElement): Sequence =
        Sequence(v.g("entries").arr().mapNotNull { it.at("/command/reelWatchEndpoint/videoId").str() }, v.at("/continuationEndpoint/continuationCommand/token").str())

    /** A new list, with a visitor ID of its own (else YouTube starts with the same Short each time). */
    fun seedless(none: String = "YouTube didn't send any Shorts"): Sequence {
        val visitor = runCatching { InnerTube.newVisitor() }.getOrNull()
        val v = InnerTube.web("reel/reel_item_watch", j("params" to "CA8%3D", "inputType" to "REEL_WATCH_INPUT_TYPE_SEEDLESS", "disablePlayerResponse" to true), visitor)
        val first = v.at("/replacementEndpoint/reelWatchEndpoint/videoId").str()
        var seq = v.g("sequenceContinuation").str()?.let { entries(InnerTube.web("reel/reel_watch_sequence", j("sequenceParams" to it), visitor)) } ?: Sequence()
        if (first != null && first !in seq.ids) seq = seq.copy(ids = listOf(first) + seq.ids)
        if (seq.ids.isEmpty()) throw YtException(none)
        return seq.copy(visitor = visitor)
    }

    fun more(token: String, visitor: String? = null): Sequence =
        entries(InnerTube.web("reel/reel_watch_sequence", j("continuation" to token), visitor)).copy(visitor = visitor)
}
