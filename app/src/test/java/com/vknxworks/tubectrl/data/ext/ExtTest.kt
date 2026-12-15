package com.vknxworks.tubectrl.data.ext

import com.vknxworks.tubectrl.data.yt.parseJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtTest {
    @Test
    fun prefix() {
        // sha256("2Dnj9Dw-lX0") starts with d595 (checked against the server, as on Linux).
        assertEquals("d595", SponsorBlock.prefix("2Dnj9Dw-lX0"))
    }

    @Test
    fun segmentsOfThisVideoOnly() {
        val v = parseJson("""[{"videoID":"other","segments":[{"segment":[1,2],"category":"sponsor","UUID":"x"}]},{"videoID":"2Dnj9Dw-lX0","segments":[{"segment":[30.5,60.25],"category":"sponsor","actionType":"skip","UUID":"u2","votes":3,"locked":1},{"segment":[5,10],"category":"intro","actionType":"skip","UUID":"u1","votes":0,"locked":0}]}]""")
        val s = SponsorBlock.parse(v, "2Dnj9Dw-lX0")
        assertEquals(listOf("u1", "u2"), s.map { it.uuid })
        assertEquals(30_500L, s[1].startMs)
        assertEquals(60_250L, s[1].endMs)
        assertTrue(s[1].locked)
        assertTrue(s[1].contains(30_500) && !s[1].contains(60_250))
        assertEquals("auto", SponsorBlock.defaultAction("sponsor"))
        assertEquals("show", SponsorBlock.defaultAction("intro"))
    }

    @Test
    fun deArrowPicksVotedTitle() {
        var b = DeArrow.parse(parseJson("""{"titles":[{"title":">Real title","original":false,"votes":2,"locked":false}],"thumbnails":[{"timestamp":12.5,"original":false,"votes":0,"locked":false}]}"""))
        assertEquals("Real title", b.title)
        assertEquals(12.5, b.thumbTime!!, 0.0)
        b = DeArrow.parse(parseJson("""{"titles":[{"title":"x","original":true,"votes":5}],"thumbnails":[{"timestamp":1,"original":false,"votes":-2}]}"""))
        assertNull(b.title)
        assertNull(b.thumbTime)
    }
}
