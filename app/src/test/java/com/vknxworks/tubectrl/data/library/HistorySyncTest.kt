package com.vknxworks.tubectrl.data.library

import com.vknxworks.tubectrl.data.yt.History
import com.vknxworks.tubectrl.data.yt.Http
import com.vknxworks.tubectrl.data.yt.HttpEngine
import com.vknxworks.tubectrl.data.yt.HttpResponse
import com.vknxworks.tubectrl.data.yt.InnerTube
import com.vknxworks.tubectrl.data.yt.UrlConnectionEngine
import com.vknxworks.tubectrl.data.yt.Video
import com.vknxworks.tubectrl.data.yt.YtConfig
import com.vknxworks.tubectrl.data.yt.parseJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

/** Reading a YouTube account's history (a made-up page in YouTube's shape) and merging it into the phone's own. */
class HistorySyncTest {
    private val today = LocalDate.of(2026, 12, 21)
    private val feed = History.parse(parseJson(javaClass.getResource("/history-feed.json")!!.readText()), today)

    @Test
    fun readsThePage() {
        assertEquals(listOf("aaaaaaaaaaa", "sssssssssss", "bbbbbbbbbbb", "ccccccccccc"), feed.entries.map { it.video.id })
        val a = feed.entries[0]
        assertEquals("Watched on the TV", a.video.title)
        assertEquals(600, a.video.durationS)
        assertEquals(40, a.percent)
        assertEquals(today, a.day)
        // The entry's own "remove" handle: the one with the bin, not another menu item's.
        assertEquals("remove-aaa", a.removeToken)
        assertTrue(feed.entries[1].video.short)
        val b = feed.entries[2]
        assertEquals(100, b.percent)
        assertEquals(today.minusDays(1), b.day)
        assertEquals("remove-bbb", b.removeToken)
        assertNull(feed.entries[3].percent)
        assertEquals(LocalDate.of(2026, 12, 12), feed.entries[3].day)
        assertEquals("NEXT-PAGE", feed.continuation)
        assertEquals("clear-all", feed.clearToken)
        assertEquals("pause-it", feed.pauseToken)
        assertNull(feed.resumeToken)
        assertFalse(feed.paused)
    }

    @Test
    fun sectionDays() {
        assertEquals(today, History.day("Today", today))
        assertEquals(today.minusDays(1), History.day("Yesterday", today))
        // 2026-12-21 is a Monday: "Monday" is last week's, "Sunday" was yesterday.
        assertEquals(today.minusDays(7), History.day("Monday", today))
        assertEquals(today.minusDays(1), History.day("Sunday", today))
        assertEquals(LocalDate.of(2026, 12, 12), History.day("Dec 12", today))
        // A date later in the year than today was last year's.
        assertEquals(LocalDate.of(2025, 12, 28), History.day("Dec 28", today))
        assertEquals(LocalDate.of(2024, 3, 5), History.day("Mar 5, 2024", today))
        assertNull(History.day("Something else", today))
        assertNull(History.day("Feb 31", today))
    }

    private val now = 1_800_000_000L
    private fun remote() = HistorySync.toRemote(feed.entries, today, ZoneOffset.UTC)

    @Test
    fun firstLookAddsWhatThePhoneDoesNotHave() {
        val local = Library().watched(Video(id = "bbbbbbbbbbb", title = "Watched on the phone", durationS = 1200), now - 500).savePosition("bbbbbbbbbbb", 300_000, 1_200_000)
        val m = local.mergeRemote(remote(), now)
        // Newest first: today's from YouTube, then the phone's own, then the older day.
        assertEquals(listOf("aaaaaaaaaaa", "sssssssssss", "bbbbbbbbbbb", "ccccccccccc"), m.history.map { it.video.id })
        // YouTube's position where the phone has none; the phone's own is kept the first time both have one.
        assertEquals(240_000L, m.resumePosition("aaaaaaaaaaa"))
        assertEquals(300_000L, m.resumePosition("bbbbbbbbbbb"))
        // Never a position for a Short.
        assertNull(m.positions["sssssssssss"])
        assertEquals(mapOf("aaaaaaaaaaa" to 40, "bbbbbbbbbbb" to 100), m.ytSeen)
        // The older day's entry is filed on that day, not now.
        assertTrue(m.history.last().watchedAt < now - 8 * 86_400)
        // The same page again changes nothing.
        assertEquals(m, m.mergeRemote(remote(), now + 60))
    }

    @Test
    fun watchedFurtherOnAnotherDeviceWins() {
        var lib = Library().watched(Video(id = "aaaaaaaaaaa", durationS = 600), now - 5000).savePosition("aaaaaaaaaaa", 60_000, 600_000)
        // TubeCtrl reported 10 %: that is what YouTube has.
        lib = lib.reported("aaaaaaaaaaa", 60_000, 600_000)
        assertEquals(10, lib.ytSeen["aaaaaaaaaaa"])
        assertFalse(lib.remoteChanged("aaaaaaaaaaa", 10))
        assertFalse(lib.remoteChanged("aaaaaaaaaaa", 11))
        assertTrue(lib.remoteChanged("aaaaaaaaaaa", 40))
        // YouTube now says 40 %: watched on the TV since. Its position is the newer one, and the video moves to the top.
        val other = lib.watched(Video(id = "zzzzzzzzzzz"), now - 100)
        val m = other.mergeRemote(remote().take(1), now)
        assertEquals(240_000L, m.resumePosition("aaaaaaaaaaa"))
        assertEquals("aaaaaaaaaaa", m.history.first().video.id)
        // Watched to the end elsewhere: finished here too (nothing to resume).
        val done = lib.mergeRemote(listOf(Library.Remote(Video(id = "aaaaaaaaaaa", durationS = 600), 100, null)), now)
        assertNull(done.resumePosition("aaaaaaaaaaa"))
        assertEquals(1f, done.progress("aaaaaaaaaaa"))
    }

    @Test
    fun aNewerPositionOnThisPhoneStays() {
        var lib = Library().watched(Video(id = "aaaaaaaaaaa", durationS = 600), now).mergeRemote(remote().take(1), now)
        assertEquals(240_000L, lib.resumePosition("aaaaaaaaaaa"))
        // Watched on here to 80 %, the report didn't get through; YouTube still says 40 %: unchanged there, so the phone's stays.
        lib = lib.savePosition("aaaaaaaaaaa", 480_000, 600_000)
        assertEquals(480_000L, lib.mergeRemote(remote().take(1), now + 100).resumePosition("aaaaaaaaaaa"))
    }

    @Test
    fun removedOnlyHereStaysAwayUntilWatchedAgain() {
        var lib = Library().mergeRemote(remote(), now)
        lib = lib.removeFromHistory("aaaaaaaaaaa")
        assertTrue("aaaaaaaaaaa" in lib.ytHidden)
        // Still on YouTube, unchanged: not brought back.
        assertFalse(lib.mergeRemote(remote(), now + 10).history.any { it.video.id == "aaaaaaaaaaa" })
        // Watched further on another device: it is history again.
        val again = lib.mergeRemote(listOf(Library.Remote(Video(id = "aaaaaaaaaaa", durationS = 600), 70, null)), now + 20)
        assertTrue(again.history.any { it.video.id == "aaaaaaaaaaa" })
        assertEquals(420_000L, again.resumePosition("aaaaaaaaaaa"))
        // Watched here again: also back.
        assertFalse("aaaaaaaaaaa" in lib.watched(Video(id = "aaaaaaaaaaa"), now).ytHidden)
        // Cleared only here: nothing of what YouTube still has comes back.
        val cleared = Library().mergeRemote(remote(), now).clearHistory()
        assertEquals(listOf("ccccccccccc", "sssssssssss"), cleared.mergeRemote(remote(), now + 30).history.map { it.video.id }.sorted())
        // Removed or cleared on YouTube too: forgotten altogether.
        assertTrue(cleared.forgetRemote(null).ytSeen.isEmpty() && cleared.forgetRemote(null).ytHidden.isEmpty())
        assertFalse("aaaaaaaaaaa" in lib.forgetRemote("aaaaaaaaaaa").ytSeen)
    }

    @Test
    fun removeClearAndPauseSendTheRightHandle() {
        val bodies = ArrayList<String>()
        val page = javaClass.getResource("/history-feed.json")!!.readText()
        InnerTube.setVisitorForTests("CgtWaXNpdG9yVGVzdCiQ")
        YtConfig.innertubeBase = "http://mock"
        Http.engine = HttpEngine { _, url, _, body, _ ->
            val b = body?.toString(Charsets.UTF_8) ?: ""
            when {
                url.contains("/youtubei/v1/browse") -> HttpResponse(200, page)
                url.contains("/youtubei/v1/feedback") -> {
                    bodies += b
                    HttpResponse(200, """{"feedbackResponses":[{"isProcessed":${!b.contains("pause-it")}}]}""")
                }
                else -> HttpResponse(404, "")
            }
        }
        try {
            assertTrue(History.remove("bbbbbbbbbbb"))
            assertTrue(bodies.last().contains("\"feedbackTokens\":[\"remove-bbb\"]"))
            // Not in your YouTube history: nothing is sent.
            val before = bodies.size
            assertFalse(History.remove("nothere0000", pages = 1))
            assertEquals(before, bodies.size)
            assertTrue(History.clear())
            assertTrue(bodies.last().contains("clear-all"))
            // YouTube says it didn't: reported as not done.
            assertFalse(History.setRecording(false))
            assertTrue(bodies.last().contains("pause-it"))
            // Already recording: nothing to send.
            val n = bodies.size
            assertTrue(History.setRecording(true))
            assertEquals(n, bodies.size)
        } finally {
            Http.engine = UrlConnectionEngine
            YtConfig.innertubeBase = null
            InnerTube.resetVisitor()
        }
    }
}
