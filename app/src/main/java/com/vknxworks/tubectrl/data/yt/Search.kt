package com.vknxworks.tubectrl.data.yt

import java.util.Base64

/** Search with YouTube's filters (type, upload date, length, features, sort order) and suggestions as you type. */
data class Filters(
    /** 0 relevance, 1 rating, 2 upload date, 3 view count. */
    val sort: Int = 0,
    /** 0 any, 1 last hour, 2 today, 3 this week, 4 this month, 5 this year. */
    val date: Int = 0,
    /** 0 all, 1 videos, 2 channels, 3 playlists, 4 films. */
    val kind: Int = 0,
    /** 0 any, 1 under 4 minutes, 3 4–20 minutes, 2 over 20 minutes. */
    val length: Int = 0,
    val live: Boolean = false,
    val hd: Boolean = false,
    val subtitles: Boolean = false,
    val uhd: Boolean = false,
    val creativeCommons: Boolean = false,
) {
    val isDefault get() = this == Filters()

    private fun varint(out: MutableList<Byte>, value: Long) {
        var v = value
        while (true) {
            val b = (v and 0x7F).toInt()
            v = v ushr 7
            if (v == 0L) {
                out.add(b.toByte())
                return
            }
            out.add((b or 0x80).toByte())
        }
    }

    /** YouTube's `params` for these filters (a small protobuf, base64). */
    fun params(): String? {
        if (isDefault) return null
        val f = ArrayList<Byte>()
        fun field(n: Long, v: Long) {
            if (v > 0) {
                varint(f, n shl 3)
                varint(f, v)
            }
        }
        fun b(x: Boolean) = if (x) 1L else 0L
        field(1, date.toLong())
        field(2, kind.toLong())
        field(3, length.toLong())
        field(4, b(hd))
        field(5, b(subtitles))
        field(6, b(creativeCommons))
        field(8, b(live))
        field(14, b(uhd))
        val out = ArrayList<Byte>()
        if (sort > 0) {
            out.add(0x08)
            varint(out, sort.toLong())
        }
        if (f.isNotEmpty()) {
            out.add(0x12)
            varint(out, f.size.toLong())
            out.addAll(f)
        }
        return Base64.getEncoder().encodeToString(out.toByteArray())
    }
}

object Search {
    /** The first page of results for [query], and YouTube's spelling correction ("Showing results for …"). */
    fun search(query: String, filters: Filters): Pair<Page, String?> {
        val body = j("query" to query).toMutableMap()
        filters.params()?.let { body["params"] = toJson(it) }
        val v = InnerTube.web("search", body)
        val corrected = v.find("showingResultsForRenderer").g("correctedQuery")?.let { Text.text(it) }?.takeIf { it.isNotEmpty() }
        return Parse.page(v.g("contents") ?: v) to corrected
    }

    fun more(token: String): Page {
        val v = InnerTube.web("search", j("continuation" to token))
        return Parse.page(v.g("onResponseReceivedCommands") ?: v)
    }

    /** Suggestions for what you've typed so far. */
    fun suggestions(q: String): List<String> {
        val text = Http.getText("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&hl=en&q=${Http.enc(q)}")
        return parseJson(text).at("/1").arr().mapNotNull { it.str() }.take(8)
    }
}
