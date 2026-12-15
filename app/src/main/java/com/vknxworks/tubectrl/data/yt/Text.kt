package com.vknxworks.tubectrl.data.yt

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * Reading InnerTube's text shapes ({simpleText}, {runs}, {content}) and the English numbers and times in them
 * (TubeCtrl always asks YouTube in English and formats them in your language).
 */
object Text {
    /** The text of any of InnerTube's text shapes, or a plain string. */
    fun text(v: JsonElement?): String = when (v) {
        is JsonPrimitive -> if (v.isString) v.content else ""
        is JsonObject -> v["simpleText"].str() ?: v["content"].str() ?: v["runs"]?.arr()?.mapNotNull { it.g("text").str() }?.joinToString("") ?: ""
        else -> ""
    }

    fun field(v: JsonElement?, key: String): String = text(v.g(key))

    /** "17:00", "1:02:03" to seconds. */
    fun parseClock(s: String): Int? {
        val t = s.trim()
        if (t.isEmpty() || !t.all { it.isDigit() || it == ':' }) return null
        var total = 0L
        for (part in t.split(':')) {
            val n = part.toLongOrNull() ?: return null
            total = total * 60 + n
            if (total > Int.MAX_VALUE) return null
        }
        return total.toInt()
    }

    /** "1,788,590 views", "1.7M views", "68K", "12 watching", "No views" to the number. */
    fun parseCount(s: String): Long? {
        val t = s.trim()
        if (t.lowercase().startsWith("no ")) return 0
        val num = t.takeWhile { it.isDigit() || it == '.' || it == ',' }
        if (num.isEmpty()) return null
        val rest = t.substring(num.length).trimStart()
        val mult = when (rest.firstOrNull()) {
            'K', 'k' -> 1_000.0
            'M' -> 1_000_000.0
            'B' -> 1_000_000_000.0
            else -> 1.0
        }
        val v = num.replace(",", "").toDoubleOrNull() ?: return null
        return (v * mult).roundToLong()
    }

    /** A relative time ("3 days ago", "Streamed 2 weeks ago") as (amount, unit): s, min, h, d, w, mo, y. */
    fun parseRelative(s: String): Pair<Int, String>? {
        val words = s.lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        for ((i, w) in words.withIndex()) {
            val n = w.toIntOrNull() ?: continue
            val unit = words.getOrElse(i + 1) { "" }
            val u = when {
                unit.startsWith("sec") -> "s"
                unit.startsWith("min") -> "min"
                unit.startsWith("hour") -> "h"
                unit.startsWith("day") -> "d"
                unit.startsWith("week") -> "w"
                unit.startsWith("month") -> "mo"
                unit.startsWith("year") -> "y"
                else -> continue
            }
            return n to u
        }
        return null
    }

    fun unitSeconds(unit: String): Long = when (unit) {
        "s" -> 1
        "min" -> 60
        "h" -> 3600
        "d" -> 86_400
        "w" -> 7 * 86_400
        "mo" -> 30 * 86_400
        "y" -> 365 * 86_400
        else -> 0
    }

    private fun thumbList(v: JsonElement?): List<JsonElement>? = (v.g("thumbnails") ?: v.g("sources"))?.arr()

    private fun fix(url: String) = if (url.startsWith("//")) "https:$url" else url

    /** The best (widest) picture in a {thumbnails:[…]} or {sources:[…]} list. */
    fun bestThumb(v: JsonElement?): String? {
        val list = thumbList(v) ?: return null
        val best = list.maxByOrNull { it.g("width").num() ?: 0 } ?: return null
        return best.g("url").str()?.let(::fix)
    }

    /** A small picture (avatars: the one closest to 88 px). */
    fun smallThumb(v: JsonElement?): String? {
        val list = thumbList(v) ?: return null
        val best = list.minByOrNull { abs((it.g("width").num() ?: 88) - 88) } ?: return null
        return best.g("url").str()?.let(::fix)
    }
}
