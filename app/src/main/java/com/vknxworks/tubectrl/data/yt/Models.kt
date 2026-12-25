package com.vknxworks.tubectrl.data.yt

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** What the screens show: videos, channels, playlists, pages of them. Field names as in TubeCtrl for Linux's files. */
@Serializable
data class Video(
    val id: String = "",
    val title: String = "",
    val channel: String = "",
    @SerialName("channel_id") val channelId: String = "",
    /** Seconds; null for live streams and when YouTube didn't say. */
    @SerialName("duration_s") val durationS: Int? = null,
    val views: Long? = null,
    /** "3 days ago" as YouTube said it (English), or "" when unknown. */
    val published: String = "",
    /** When it came out (Unix seconds), when known exactly (RSS feeds) or estimated. */
    @SerialName("published_at") val publishedAt: Long? = null,
    val live: Boolean = false,
    val upcoming: Boolean = false,
    val short: Boolean = false,
    @SerialName("channel_avatar") val channelAvatar: String? = null,
    /** A picture other than the usual one at i.ytimg.com/vi/<id>/ (live thumbnails, Shorts). */
    val thumbnail: String? = null,
    /** How much of it your YouTube account has watched (1..100), on lists fetched signed in; null when unknown. */
    @SerialName("watched_percent") val watchedPercent: Int? = null,
) {
    fun thumbUrl(): String = thumbnail ?: "https://i.ytimg.com/vi/$id/mqdefault.jpg"

    /** A bigger picture every video has (480×360; the notification and lock screen). */
    fun thumbLarge(): String = "https://i.ytimg.com/vi/$id/hqdefault.jpg"

    /**
     * The pictures to try, best first, for a thumbnail [px] device pixels wide: never smaller than that when
     * YouTube has one that big, so nothing is upscaled (hq720 1280×720, sddefault 640×480 and hqdefault 480×360
     * with black bars that a 16:9 crop removes, mqdefault 320×180, and oar2 9:16 for Shorts).
     */
    fun thumbChain(px: Int, vertical: Boolean): List<String> {
        val out = ArrayList<String>()
        thumbnail?.let { out.add(it) }
        val base = "https://i.ytimg.com/vi/$id/"
        if (vertical) out.add("${base}oar2.jpg")
        val sizes = when {
            px > 480 -> listOf("hq720", "sddefault", "hqdefault", "mqdefault")
            px > 320 -> listOf("hqdefault", "hq720", "mqdefault")
            else -> listOf("mqdefault", "hqdefault")
        }
        sizes.forEach { out.add("$base$it.jpg") }
        return out
    }

    fun watchUrl(): String = if (short) "https://www.youtube.com/shorts/$id" else "https://www.youtube.com/watch?v=$id"
}

@Serializable
data class Channel(
    val id: String = "",
    val name: String = "",
    val handle: String = "",
    val avatar: String? = null,
    /** "17M subscribers" as YouTube said it. */
    val subscribers: String = "",
    @SerialName("video_count") val videoCount: String = "",
)

@Serializable
data class Playlist(
    val id: String = "",
    val title: String = "",
    val channel: String = "",
    @SerialName("channel_id") val channelId: String = "",
    val count: Int? = null,
    val thumbnail: String? = null,
)

sealed class Item {
    abstract val id: String

    data class V(val video: Video) : Item() {
        override val id get() = video.id
    }

    data class C(val channel: Channel) : Item() {
        override val id get() = channel.id
    }

    data class P(val playlist: Playlist) : Item() {
        override val id get() = playlist.id
    }
}

/** One page of a list, and how to get the next one. */
data class Page(val items: List<Item> = emptyList(), val continuation: String? = null) {
    fun videos(): List<Video> = items.mapNotNull { (it as? Item.V)?.video }
}

/** A named row of items (a topic channel's shelves). */
data class Shelf(val title: String, val items: List<Item>)

/** A chapter of a video. */
@Serializable
data class Chapter(
    val title: String = "",
    @SerialName("start_ms") val startMs: Long = 0,
    val thumbnail: String? = null,
)

/** A change to the account went out and no answer came: it isn't known whether YouTube made it. */
class UnsureException(cause: Throwable) : Exception(cause)

/** A change to the account was sent on to another address ([host]), so it wasn't made. */
class SentOnException(val host: String) : Exception("sent on to another address")

/** An answer from YouTube that can be shown as is. [finalAnswer]: the video can't be played at all. [sentTo]: it was a redirect, to this host. */
class YtException(message: String, val finalAnswer: Boolean = false, /** YouTube wants a sign-in before it plays this here: its check against automated use (often a VPN's address). */ val botCheck: Boolean = false, val sentTo: String? = null) : Exception(message)
