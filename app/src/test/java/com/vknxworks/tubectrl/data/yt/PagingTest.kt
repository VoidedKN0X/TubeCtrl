package com.vknxworks.tubectrl.data.yt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Endless lists: tokens in every shape YouTube sends them, pages with nothing to show, the real end, failures. */
class PagingTest {
    private fun lockup(id: String) = """{"richItemRenderer":{"content":{"lockupViewModel":{"contentId":"$id","contentType":"LOCKUP_CONTENT_TYPE_VIDEO","metadata":{"lockupMetadataViewModel":{"title":{"content":"Video $id"}}}}}}}"""
    private fun old(id: String) = """{"richItemRenderer":{"content":{"videoRenderer":{"videoId":"$id","title":{"runs":[{"text":"Video $id"}]}}}}}"""
    private fun cont(token: String) = """{"continuationItemRenderer":{"continuationEndpoint":{"continuationCommand":{"token":"$token"}}}}"""
    private fun ids(n: Int, from: Int) = (from until from + n).map { "v%09d".format(it) + "ab" }

    /** The first page of Home: a rich grid with a Shorts shelf, an advert, and the token at the end. */
    private fun home(ids: List<String>, token: String?) = parseJson(
        """{"contents":{"twoColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"richGridRenderer":{"header":{"feedFilterChipBarRenderer":{"contents":[{"chipCloudChipRenderer":{"navigationEndpoint":{"continuationCommand":{"token":"CHIP"}}}}]}},"contents":[""" +
            (ids.map(::lockup) + listOf("""{"richSectionRenderer":{"content":{"richShelfRenderer":{"title":{"runs":[{"text":"Shorts"}]},"contents":[{"richItemRenderer":{"content":{"shortsLockupViewModel":{"entityId":"shorts-shelf-item-SSSSSSSSSS1","onTap":{"innertubeCommand":{"reelWatchEndpoint":{"videoId":"SSSSSSSSSS1"}}},"overlayMetadata":{"primaryText":{"content":"A Short"}}}}}}]}}}}""", """{"richItemRenderer":{"content":{"adSlotRenderer":{"x":{"videoRenderer":{"videoId":"ADADADADADA","title":{"simpleText":"Buy"}}}}}}}""") + listOfNotNull(token?.let(::cont))).joinToString(",") +
            """]}}}}]}}}""",
    )

    /** A "more" answer in the shapes YouTube uses: append, reload, and the older continuationContents. */
    private fun more(shape: String, ids: List<String>, token: String?): String {
        val items = (ids.map(::old) + listOfNotNull(token?.let(::cont))).joinToString(",")
        return when (shape) {
            "append" -> """{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[$items]}}]}"""
            "reload" -> """{"onResponseReceivedActions":[{"reloadContinuationItemsCommand":{"slot":"RELOAD_CONTINUATION_SLOT_BODY","continuationItems":[$items]}}]}"""
            "commands" -> """{"onResponseReceivedCommands":[{"appendContinuationItemsAction":{"continuationItems":[{"itemSectionRenderer":{"contents":[${ids.joinToString(",") { """{"videoRenderer":{"videoId":"$it","title":{"runs":[{"text":"t"}]}}}""" }}]}}${token?.let { "," + cont(it) } ?: ""}]}}]}"""
            "button" -> """{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[${ids.joinToString(",", transform = ::old)}${token?.let { "," + """{"continuationItemRenderer":{"button":{"buttonRenderer":{"text":{"simpleText":"Show more"},"command":{"continuationCommand":{"token":"$it"}}}}}}""" } ?: ""}]}}]}"""
            else -> """{"continuationContents":{"gridContinuation":{"items":[${ids.joinToString(",") { """{"gridVideoRenderer":{"videoId":"$it","title":{"simpleText":"t"}}}""" }}]${token?.let { ""","continuations":[{"nextContinuationData":{"continuation":"$it"}}]""" } ?: ""}}}}"""
        }
    }

    private fun parseMore(text: String): Page {
        val v = parseJson(text)
        return Parse.page(v.g("onResponseReceivedActions") ?: v.g("onResponseReceivedCommands") ?: v.g("continuationContents") ?: v)
    }

    @Test
    fun firstPageTokenIsTheListsOwn() {
        val p = Parse.page(home(ids(30, 0), "T1").g("contents"))
        // 30 videos and the Short; never the advert; the token is the grid's, not a chip's.
        assertEquals(31, p.items.size)
        assertTrue(p.items.none { it.id == "ADADADADADA" })
        assertEquals("T1", p.continuation)
        assertNull(Parse.page(home(ids(3, 0), null).g("contents")).continuation)
    }

    @Test
    fun everyShapeOfMore() {
        for (shape in listOf("append", "reload", "commands", "button", "legacy")) {
            val p = parseMore(more(shape, ids(20, 100), "NEXT-$shape"))
            assertEquals(shape, 20, p.items.size)
            assertEquals(shape, "NEXT-$shape", p.continuation)
            assertNull(shape, parseMore(more(shape, ids(5, 100), null)).continuation)
        }
    }

    /** A feed of [pages] answers, each a list of IDs (null: the request fails once). */
    private class Feed(val pages: List<List<String>?>) {
        var calls = 0
        val failed = HashSet<Int>()
        fun fetch(token: String): Page {
            calls++
            val n = token.removePrefix("T").toInt()
            val ids = pages[n] ?: if (failed.add(n)) throw java.io.IOException("no connection") else emptyList()
            return Page(ids.map { Item.V(Video(id = it, short = it.startsWith("S"))) }, if (n + 1 < pages.size) "T${n + 1}" else null)
        }
    }

    /** Scrolls a list to its end the way the screens do: more whenever the status says there is more. */
    private fun drain(feed: Feed, usable: (Item) -> Boolean = { true }, onStop: (Paging.More) -> Boolean): List<Item> {
        val seen = HashSet<String>()
        val tokens = HashSet<String>()
        val out = ArrayList<Item>()
        var token: String? = "T0"
        while (token != null) {
            val r = Paging.more(token, seen, tokens, usable, fetch = feed::fetch)
            out += r.items
            token = r.next
            if (r.status != Paging.Status.MORE && !onStop(r)) break
        }
        return out
    }

    @Test
    fun goesOnUntilYouTubeEnds() {
        // 40 pages of 30: 1200 videos, each once, and then the end.
        val feed = Feed((0 until 40).map { ids(30, it * 30) })
        var end: Paging.Status? = null
        val all = drain(feed) { end = it.status; false }
        assertEquals(1200, all.size)
        assertEquals(1200, all.map { it.id }.toSet().size)
        assertEquals(Paging.Status.END, end)
        assertEquals(40, feed.calls)
    }

    @Test
    fun emptyAndRepeatedPagesDontEndTheList() {
        // An empty page, a page of repeats and a page of Shorts (hidden here) in the middle: the next page is fetched at once.
        val feed = Feed(listOf(ids(30, 0), emptyList(), ids(30, 30), ids(30, 0), listOf("S1", "S2"), ids(30, 60)))
        val seen = HashSet<String>()
        val tokens = HashSet<String>()
        val hideShorts = { i: Item -> !(i is Item.V && i.video.short) }
        var r = Paging.more("T0", seen, tokens, hideShorts, fetch = feed::fetch)
        assertEquals(Paging.Status.MORE, r.status)
        r = Paging.more(r.next!!, seen, tokens, hideShorts, fetch = feed::fetch)
        // One call went through the empty page to the next 30.
        assertEquals(30, r.items.size)
        assertEquals("T3", r.next)
        r = Paging.more(r.next!!, seen, tokens, hideShorts, fetch = feed::fetch)
        // Repeats, Shorts, then 30 new ones and the end.
        assertEquals(32, r.items.size)
        assertEquals(30, r.items.count(hideShorts))
        assertEquals(Paging.Status.END, r.status)
        assertNull(r.next)
    }

    @Test
    fun manyEmptyPagesWaitForLoadMore() {
        val feed = Feed(listOf(ids(10, 0)) + List(7) { emptyList<String>() } + listOf(ids(10, 10)))
        var pauses = 0
        val all = drain(feed) { r ->
            if (r.status == Paging.Status.PAUSED) pauses++
            r.status == Paging.Status.PAUSED
        }
        // Three empty pages at most without asking: two taps on "Load more" get through seven.
        assertEquals(2, pauses)
        assertEquals(20, all.size)
    }

    @Test
    fun failureKeepsTheToken() {
        val feed = Feed(listOf(ids(10, 0), null, ids(10, 20)))
        val seen = HashSet<String>()
        val tokens = HashSet<String>()
        var r = Paging.more("T0", seen, tokens, fetch = feed::fetch)
        r = Paging.more(r.next!!, seen, tokens, fetch = feed::fetch)
        assertEquals(Paging.Status.ERROR, r.status)
        assertEquals("T1", r.next)
        assertEquals("no connection", r.error?.message)
        // "Try again" continues where it stopped.
        r = Paging.more(r.next!!, seen, tokens, fetch = feed::fetch)
        assertEquals(10, r.items.size)
        assertEquals(Paging.Status.END, r.status)
    }

    @Test
    fun loopingTokenEnds() {
        var calls = 0
        val r = Paging.more("A", HashSet(), HashSet(), fetch = { calls++; Page(emptyList(), "A") })
        assertEquals(Paging.Status.END, r.status)
        assertEquals(1, calls)
    }

    @Test
    fun nothingFetchedOnceHidden() {
        val feed = Feed(listOf(emptyList(), emptyList(), ids(5, 0)))
        val r = Paging.more("T0", HashSet(), HashSet(), active = { false }, fetch = feed::fetch)
        assertEquals(Paging.Status.PAUSED, r.status)
        assertEquals(1, feed.calls)
    }

    private fun vids(n: Int, from: Int) = ids(n, from).map { Video(id = it) }

    @Test
    fun homeSignedInFollowsYouTube() {
        val src = HomeMore(setOf(ids(1, 5)[0]), emptyList(), null, vids(40, 500), vids(40, 700), related = { error("unused") }, moreRelated = { error("unused") }, account = { t ->
            val n = t.toInt()
            Page(vids(30, n * 30).map { Item.V(it) }, if (n < 19) "${n + 1}" else null)
        })
        var token = src.start("0")
        var count = 0
        while (token != null) {
            val p = src.page(token)
            count += p.items.size
            token = p.continuation
        }
        // 20 pages of 30, less the one already shown above; the end is YouTube's.
        assertEquals(599, count)
    }

    @Test
    fun homeSignedOutIsFiniteAndSaysWhatItHas() {
        val relatedCalls = ArrayList<String>()
        val src = HomeMore(
            emptySet(), listOf("last", "before"), "R1", vids(70, 500), vids(45, 700),
            related = { id -> relatedCalls += id; vids(20, 300) + Video(id = "SHORT000001", short = true) to "B1" },
            moreRelated = { t -> if (t == "R1") Page(vids(20, 100).map { Item.V(it) }, "R2") else Page(vids(10, if (t == "R2") 120 else 320).map { Item.V(it) }, null) },
            account = { error("signed out") },
        )
        val seen = HashSet<String>()
        val tokens = HashSet<String>()
        val all = ArrayList<Item>()
        var token = src.start(null)
        var status = Paging.Status.MORE
        while (token != null) {
            val r = Paging.more(token, seen, tokens, fetch = src::page)
            all += r.items
            token = r.next
            status = r.status
        }
        // More like the last video (30), like the one before (30, never Shorts), the subscriptions (70), Explore (45).
        assertEquals(listOf("before"), relatedCalls)
        assertEquals(30 + 30 + 70 + 45, all.size)
        assertTrue(all.none { it.id == "SHORT000001" })
        assertEquals(Paging.Status.END, status)
        // Nothing to offer at all: no token to start with.
        assertNull(HomeMore(emptySet(), emptyList(), null, emptyList(), emptyList(), { error("") }, { error("") }, { error("") }).start(null))
    }
}
