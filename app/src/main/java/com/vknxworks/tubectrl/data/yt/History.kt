package com.vknxworks.tubectrl.data.yt

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

/**
 * Your YouTube account's watch history (the History page of youtube.com, asked with the sign-in): what you watched
 * on any device, how far, and the handles YouTube gives to remove one entry, clear everything, or pause and resume
 * recording. Only read or used with "Sync watch history with YouTube" on; nothing is removed, cleared or paused on
 * YouTube unless you said so in the dialog that asks.
 */
object History {
    /** One entry: the video, how much of it your account has watched (1..100, null when unknown), the day YouTube files it under, and the token that removes it. */
    data class Entry(val video: Video, val percent: Int?, val day: LocalDate?, val removeToken: String?)

    data class Feed(
        val entries: List<Entry> = emptyList(),
        val continuation: String? = null,
        val clearToken: String? = null,
        val pauseToken: String? = null,
        val resumeToken: String? = null,
    ) {
        /** YouTube isn't recording at the moment (it offers "turn on" instead of "pause"). */
        val paused get() = resumeToken != null && pauseToken == null
    }

    /** The first page. */
    fun first(): Feed = parse(InnerTube.signed("browse", j("browseId" to "FEhistory")), LocalDate.now(ZoneId.systemDefault()))

    fun more(token: String): Feed = parse(InnerTube.signed("browse", j("continuation" to token)), LocalDate.now(ZoneId.systemDefault()))

    /** Sends one of the feed's tokens (remove, clear, pause, resume); true when YouTube says it did it. */
    fun feedback(token: String): Boolean {
        val v = InnerTube.signed("feedback", j("feedbackTokens" to listOf(token), "isFeedbackTokenUnencrypted" to false, "shouldMerge" to false))
        return v.at("/feedbackResponses/0/isProcessed").bool() == true
    }

    /** Removes [videoId] from your YouTube history: looks for it on the first [pages] pages. False when it isn't there. */
    fun remove(videoId: String, pages: Int = 3): Boolean {
        var feed = first()
        repeat(pages) {
            feed.entries.firstOrNull { it.video.id == videoId }?.let { e -> return e.removeToken != null && feedback(e.removeToken) }
            feed = more(feed.continuation ?: return false)
        }
        return false
    }

    fun clear(): Boolean = first().clearToken?.let { feedback(it) } ?: false

    /** Pauses ([on] = false) or resumes YouTube's own recording of what you watch. True when it is in that state afterwards. */
    fun setRecording(on: Boolean): Boolean {
        val f = first()
        if (f.paused == !on) return true
        return (if (on) f.resumeToken else f.pauseToken)?.let { feedback(it) } ?: false
    }

    // ------------------------------------------------------------------ reading the page

    fun parse(v: JsonElement, today: LocalDate): Feed {
        val entries = ArrayList<Entry>()
        val seen = HashSet<String>()
        fun add(e: Entry?) {
            if (e != null && e.video.id.isNotEmpty() && seen.add(e.video.id)) entries.add(e)
        }

        fun walk(x: JsonElement?, day: LocalDate?) {
            when (x) {
                is JsonObject -> {
                    x["itemSectionRenderer"]?.let { s ->
                        val d = day(Text.text(s.at("/header/itemSectionHeaderRenderer/title")), today) ?: day
                        walk(s.g("contents"), d)
                        return
                    }
                    for ((k, y) in x) {
                        when (k) {
                            "videoRenderer", "compactVideoRenderer" -> add(entry(Parse.items(JsonObject(mapOf(k to y))).firstOrNull(), y, day))
                            "lockupViewModel", "tileRenderer", "reelItemRenderer", "shortsLockupViewModel" -> add(entry(Parse.items(JsonObject(mapOf(k to y))).firstOrNull(), y, day))
                            "browseFeedActionsRenderer", "header", "topbar", "responseContext", "frameworkUpdates" -> {}
                            else -> walk(y, day)
                        }
                    }
                }
                is JsonArray -> x.forEach { walk(it, day) }
                else -> {}
            }
        }
        walk(v.g("contents") ?: v.g("onResponseReceivedActions") ?: v.g("continuationContents") ?: v, null)
        val actions = v.find("browseFeedActionsRenderer")
        return Feed(entries, Parse.continuation(v.g("contents") ?: v.g("onResponseReceivedActions") ?: v.g("continuationContents") ?: v), action(actions, "DELETE"), action(actions, "PAUSE_OUTLINED"), action(actions, "PLAY_OUTLINED"))
    }

    private fun entry(item: Item?, raw: JsonElement, day: LocalDate?): Entry? {
        val v = (item as? Item.V)?.video ?: return null
        val percent = v.watchedPercent
            ?: raw.find("thumbnailOverlayProgressBarViewModel").g("startPercent").numOrStr()?.toInt()
            ?: raw.find("thumbnailOverlayResumePlaybackRenderer").g("percentDurationWatched").numOrStr()?.toInt()
        return Entry(v.copy(watchedPercent = null), percent?.takeIf { it in 1..100 }, day, removeToken(raw))
    }

    /** The feedback token under the entry's "Remove from watch history" (the menu item with the bin icon). */
    private fun removeToken(raw: JsonElement): String? {
        // Older entries: a menu item with icon DELETE. Newer ones: a sheet's list item whose picture is DELETE.
        for (m in raw.findAll("menuServiceItemRenderer")) if (m.at("/icon/iconType").str() == "DELETE") m.find("feedbackToken").str()?.let { return it }
        for (l in raw.findAll("listItemViewModel")) if (l.find("imageName").str() == "DELETE") l.find("feedbackToken").str()?.let { return it }
        return null
    }

    /** The token behind the page's own button with [icon] (clear all, pause, turn on again). */
    private fun action(actions: JsonElement?, icon: String): String? {
        for (b in actions.findAll("buttonRenderer")) if (b.at("/icon/iconType").str() == icon) b.find("feedbackToken").str()?.let { return it }
        return null
    }

    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    /** The day behind a section title of the History page, asked in English: "Today", "Yesterday", "Monday", "Dec 12", "Dec 12, 2025". */
    fun day(title: String, today: LocalDate): LocalDate? {
        val t = title.trim().lowercase()
        if (t.isEmpty()) return null
        if (t == "today") return today
        if (t == "yesterday") return today.minusDays(1)
        DayOfWeek.entries.firstOrNull { it.name.lowercase() == t }?.let { d ->
            var back = (today.dayOfWeek.value - d.value + 7) % 7
            if (back == 0) back = 7
            return today.minusDays(back.toLong())
        }
        val m = Regex("""^([a-z]{3})[a-z]*\.? (\d{1,2})(?:, (\d{4}))?$""").find(t) ?: return null
        val month = MONTHS.indexOf(m.groupValues[1]).takeIf { it >= 0 } ?: return null
        val dayOfMonth = m.groupValues[2].toInt()
        val year = m.groupValues[3].toIntOrNull()
        return runCatching {
            if (year != null) LocalDate.of(year, month + 1, dayOfMonth) else LocalDate.of(today.year, month + 1, dayOfMonth).let { if (it.isAfter(today)) it.minusYears(1) else it }
        }.getOrNull()
    }
}
