package com.vknxworks.tubectrl.data.library

import com.vknxworks.tubectrl.data.yt.Feed
import com.vknxworks.tubectrl.data.yt.JsonLoose
import com.vknxworks.tubectrl.data.yt.Links
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.data.yt.arr
import com.vknxworks.tubectrl.data.yt.at
import com.vknxworks.tubectrl.data.yt.g
import com.vknxworks.tubectrl.data.yt.num
import com.vknxworks.tubectrl.data.yt.parseJson
import com.vknxworks.tubectrl.data.yt.str
import kotlinx.serialization.json.JsonArray

/**
 * Importing a library from elsewhere, recognised by what's inside the file:
 * - YouTube Takeout: subscriptions.csv, watch-history.json, a playlist's "… videos.csv";
 * - NewPipe: the subscriptions export (JSON);
 * - FreeTube: the subscriptions/profiles export (.db, one JSON object per line);
 * - LibreTube: the backup JSON (subscriptions, history, playlists, watch positions);
 * - TubeCtrl's own library export (from Android or Linux);
 * - any text file with channel addresses, one per line.
 */
object Import {
    class NothingException : Exception("Nothing in this file could be imported")

    private fun channelIdFromUrl(u: String): String? = (Links.parse(u) as? Links.Target.Channel)?.ref?.takeIf { it.startsWith("UC") }

    fun csvLine(line: String): List<String> {
        val out = ArrayList<String>()
        val cur = StringBuilder()
        var quoted = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && quoted && i + 1 < line.length && line[i + 1] == '"' -> {
                    cur.append('"')
                    i++
                }
                c == '"' -> quoted = !quoted
                c == ',' && !quoted -> {
                    out += cur.toString()
                    cur.clear()
                }
                else -> cur.append(c)
            }
            i++
        }
        out += cur.toString()
        return out.map { it.trim() }
    }

    private fun validVideoId(s: String) = Links.validId(s)

    /** What [content] (the file [name]) holds, as a library to merge. Throws [NothingException] when nothing was recognised. */
    fun parse(name: String, content: String, now: Long = System.currentTimeMillis() / 1000): Library {
        val trimmed = content.trimStart('﻿').trim()
        val subs = ArrayList<Subscription>()
        val history = ArrayList<HistoryEntry>()
        val playlists = ArrayList<LocalPlaylist>()
        val positions = LinkedHashMap<String, List<Long>>()
        val whole = if (trimmed.startsWith("{") || trimmed.startsWith("[")) runCatching { parseJson(trimmed) }.getOrNull() else null
        if (whole != null) {
            val v = whole
            run {
                // TubeCtrl's own export.
                if (v.g("tubectrl_library") != null) return JsonLoose.decodeFromJsonElement(Library.serializer(), v)
                // NewPipe subscriptions, LibreTube's "subscriptions" (channelId/url/name).
                for (s in v.g("subscriptions").arr()) {
                    val id = s.g("channelId").str() ?: s.g("url").str()?.let(::channelIdFromUrl) ?: s.g("id").str()?.takeIf { it.startsWith("UC") } ?: continue
                    subs += Subscription(id, s.g("name").str() ?: "", (s.g("avatar") ?: s.g("thumbnail")).str(), now, false)
                }
                // LibreTube: watchHistory, playlists, watchPositions.
                for (e in v.g("watchHistory").arr()) {
                    val id = e.g("videoId").str() ?: ""
                    if (!validVideoId(id)) continue
                    history += HistoryEntry(
                        Video(
                            id = id,
                            title = e.g("title").str() ?: "",
                            channel = e.g("uploader").str() ?: "",
                            channelId = (e.g("uploaderUrl").str() ?: "").removePrefix("/channel/"),
                            durationS = e.g("duration").num()?.toInt(),
                        ),
                        e.g("currentTime").num()?.let { it / 1000 } ?: now,
                    )
                }
                for (p in v.g("playlists").arr()) {
                    val pname = (p.at("/playlist/name") ?: p.g("name")).str() ?: ""
                    val videos = p.g("videos").arr().mapNotNull { x ->
                        val id = x.g("videoId").str() ?: return@mapNotNull null
                        if (!validVideoId(id)) null else Video(id = id, title = x.g("title").str() ?: "", channel = x.g("uploader").str() ?: "")
                    }
                    if (pname.isNotEmpty()) playlists += LocalPlaylist(Library.newPlaylistId(now), pname, videos, now)
                }
                for (p in v.g("watchPositions").arr()) {
                    val id = p.g("videoId").str() ?: continue
                    val pos = p.g("position").num() ?: continue
                    positions[id] = listOf(pos, 0)
                }
                // Takeout's watch-history.json: [{title: "Watched …", titleUrl, subtitles: [{name, url}], time}].
                if (v is JsonArray) {
                    for (e in v) {
                        val url = e.g("titleUrl").str() ?: continue
                        val target = Links.parse(url) as? Links.Target.Video ?: continue
                        val title = (e.g("title").str() ?: "").removePrefix("Watched ")
                        val ch = e.at("/subtitles/0")
                        history += HistoryEntry(
                            Video(id = target.id, title = title, channel = ch.g("name").str() ?: "", channelId = ch.g("url").str()?.let(::channelIdFromUrl) ?: ""),
                            e.g("time").str()?.let(Feed::parseDate) ?: now,
                        )
                    }
                }
            }
        } else if (trimmed.lineSequence().firstOrNull()?.trimStart()?.startsWith("{") == true) {
            // FreeTube: one JSON object per line, profiles with subscriptions [{id, name, thumbnail}]. (A
            // single-line file is read as JSON above, with the same "id" field.)
            for (line in trimmed.lineSequence()) {
                val v = runCatching { parseJson(line) }.getOrNull() ?: continue
                for (s in v.g("subscriptions").arr()) {
                    val id = s.g("id").str()?.takeIf { it.startsWith("UC") } ?: continue
                    if (subs.none { it.id == id }) subs += Subscription(id, s.g("name").str() ?: "", s.g("thumbnail").str(), now, false)
                }
            }
        } else {
            // CSV: subscriptions (Channel Id,Channel Url,Channel Title), or a playlist's videos.
            val videos = ArrayList<Video>()
            for (line in trimmed.lineSequence()) {
                val cols = csvLine(line)
                val first = cols.firstOrNull() ?: ""
                when {
                    first.startsWith("UC") && first.length == 24 -> subs += Subscription(first, cols.getOrElse(2) { "" }, null, now, false)
                    validVideoId(first) -> videos += Video(id = first)
                    else -> channelIdFromUrl(line.trim())?.let { subs += Subscription(it, "", null, now, false) }
                }
            }
            if (videos.isNotEmpty()) {
                val base = name.substringAfterLast('/').substringBeforeLast('.').ifEmpty { "Imported" }
                val pname = base.removeSuffix("-videos").removeSuffix(" videos").trim()
                playlists += LocalPlaylist(Library.newPlaylistId(now), pname.ifEmpty { "Imported" }, videos, now)
            }
        }
        if (subs.isEmpty() && history.isEmpty() && playlists.isEmpty() && positions.isEmpty()) throw NothingException()
        return Library(subscriptions = subs, history = history, playlists = playlists, positions = positions)
    }
}
