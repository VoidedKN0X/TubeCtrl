package com.vknxworks.tubectrl.data.yt

import com.vknxworks.tubectrl.data.library.ShortsSeen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** New Shorts instead of the same ones, and another selection on Home when it is pulled down. */
class RefreshTest {
    private fun seq(vararg ids: String, next: String? = null) = ShortsApi.Sequence(ids.toList(), next, "visitor")
    private val none: (String) -> ShortsApi.Sequence = { error("no more pages may be asked") }

    @Test
    fun aNewListAfterHalfAnHour() {
        val left = 1_000_000L
        assertFalse(ShortsFeed.stale(left, left + 29 * 60_000L))
        assertTrue(ShortsFeed.stale(left, left + 30 * 60_000L))
        // Still on screen, or never opened.
        assertFalse(ShortsFeed.stale(0, left))
    }

    @Test
    fun shownShortsAreLeftOut() {
        val s = ShortsFeed.unseen(seq("a", "b", "c", "d", "e", next = "t"), listOf("a", "c"), more = none)
        assertEquals(listOf("b", "d", "e"), s.ids)
        assertEquals("t", s.next)
        assertEquals("visitor", s.visitor)
    }

    @Test
    fun morePagesWhenLittleIsNew() {
        val asked = ArrayList<String>()
        val s = ShortsFeed.unseen(seq("a", "b", next = "1"), listOf("a", "b", "c")) { t ->
            asked += t
            if (t == "1") seq("c", "d", next = "2") else seq("e", "f", next = "3")
        }
        assertEquals(listOf("1", "2"), asked)
        assertEquals(listOf("d", "e", "f"), s.ids)
        assertEquals("3", s.next)
    }

    @Test
    fun onlyShownOnesComeAfterAllLongestAgoFirst() {
        var pages = 0
        val s = ShortsFeed.unseen(seq("c", "a", next = "0"), listOf("a", "b", "c")) { pages++; seq("b", next = "$pages") }
        assertEquals(ShortsFeed.PAGES, pages)
        assertEquals(listOf("a", "b", "c"), s.ids)
        // One new Short comes before them; a failing page isn't an error.
        assertEquals(listOf("x", "a"), ShortsFeed.unseen(seq("a", "x", next = "t"), listOf("a")) { error("offline") }.ids)
    }

    @Test
    fun aNextPageRepeatsNothingOfTheList() {
        val s = ShortsFeed.unseen(seq("a", "b", "c"), listOf("a", "c"), have = setOf("a", "b"), more = none)
        assertEquals(listOf("c"), s.ids)
        assertNull(s.next)
    }

    @Test
    fun theShownListIsBounded() {
        assertEquals(listOf("b", "a"), ShortsSeen.merge(listOf("a", "b"), listOf("a")))
        val many = ShortsSeen.merge((1..ShortsSeen.MAX).map { "$it" }, listOf("new"))
        assertEquals(ShortsSeen.MAX, many.size)
        assertEquals("2", many.first())
        assertEquals("new", many.last())
    }

    @Test
    fun everyShortsListHasAVisitorOfItsOwn() {
        val was = Http.engine
        val asked = ArrayList<Pair<String, String?>>()
        var n = 0
        InnerTube.setVisitorForTests("the-apps-own-visitor")
        Http.engine = HttpEngine { _, url, headers, _, _ ->
            asked += url.substringAfter("youtubei/v1/").substringBefore('?') to headers.toMap()["X-Goog-Visitor-Id"]
            HttpResponse(200, when {
                url.contains("sw.js_data") -> ")]}'[[0,0,[[[0,0,0,0,0,0,0,0,0,0,0,0,0,\"visitor-number-${++n}\"]]]]]"
                url.contains("reel_item_watch") -> """{"sequenceContinuation":"seq"}"""
                else -> """{"entries":[{"command":{"reelWatchEndpoint":{"videoId":"abcdefghijk"}}}]}"""
            })
        }
        try {
            ShortsApi.seedless()
            ShortsApi.seedless()
            InnerTube.web("browse", j("browseId" to "x"))
            val visitors = asked.filter { !it.first.contains("sw.js") }.map { it.second }
            assertEquals(listOf("visitor-number-1", "visitor-number-1", "visitor-number-2", "visitor-number-2", "the-apps-own-visitor"), visitors)
        } finally {
            Http.engine = was
            InnerTube.setVisitorForTests(null)
        }
    }

    @Test
    fun homePutsWhatItShowedLeastFirst() {
        val p = HomePicks()
        val videos = listOf("a", "b", "c", "d").map { Video(id = it) }
        assertEquals(videos, p.order(videos, again = false))
        p.shown(videos.take(2))
        assertEquals(listOf("c", "d", "a", "b"), p.order(videos, again = true).map { it.id })
        // Loaded without a pull, YouTube's order stays; with everything shown equally often, too.
        assertEquals(videos, p.order(videos, again = false))
        p.shown(videos.drop(2))
        assertEquals(videos, p.order(videos, again = true))
    }
}
