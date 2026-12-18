package com.vknxworks.tubectrl.data.yt

import com.vknxworks.tubectrl.player.PlayerController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reports to a YouTube account (made-up addresses in the shape of a player answer's playbackTracking) and the bot check. */
class TrackingTest {
    private val base = "https://s.youtube.com/api/stats/watchtime?cl=123&ei=abc&len=634.5&of=xyz&vm=CAEQ&ver=1&cpn=old&el=shorts&cmt=9"

    @Test
    fun watchtimeAddress() {
        val u = Me.trackingUrl(base, "AbCdEfGhIjKlMnOp", 125.04, 634.5, full = true)
        assertTrue(u.startsWith("https://s.youtube.com/api/stats/watchtime?cl=123&ei=abc&len=634.5&of=xyz&vm=CAEQ&"))
        // Ours replace what was there: one playback id, the position, "a watch page" (else it counts as a Short).
        assertTrue(u.endsWith("ver=2&cpn=AbCdEfGhIjKlMnOp&cmt=125.0&el=detailpage&st=0&et=125.0"))
        assertFalse(u.contains("cpn=old") || u.contains("el=shorts") || u.contains("ver=1"))
    }

    @Test
    fun playbackAddressAndTheEnd() {
        val u = Me.trackingUrl("https://s.youtube.com/api/stats/playback?len=60", "c".repeat(16), 75.0, 60.0, full = false)
        // Never past the end, and no st/et on the "started" report.
        assertEquals("https://s.youtube.com/api/stats/playback?len=60&ver=2&cpn=cccccccccccccccc&cmt=60.0&el=detailpage", u)
        assertEquals("https://x/y?ver=2&cpn=abcdefghijklmnop&cmt=3.5&el=detailpage", Me.trackingUrl("https://x/y", "abcdefghijklmnop", 3.5, 0.0, full = false))
    }

    @Test
    fun playbackIds() {
        val a = Me.newCpn()
        assertEquals(16, a.length)
        assertTrue(a.all { it.isLetterOrDigit() || it == '-' || it == '_' })
        assertFalse(a == Me.newCpn())
    }

    @Test
    fun resumeFromTheAccount() {
        assertEquals(300_000L, PlayerController.resumeFromPercent(50, 600))
        // Just started, finished, unknown length or share, very short: start at the beginning.
        assertNull(PlayerController.resumeFromPercent(100, 600))
        assertNull(PlayerController.resumeFromPercent(97, 600))
        assertNull(PlayerController.resumeFromPercent(null, 600))
        assertNull(PlayerController.resumeFromPercent(50, null))
        assertNull(PlayerController.resumeFromPercent(50, 20))
        assertNull(PlayerController.resumeFromPercent(1, 300))
    }

    @Test
    fun watchedShareOfAListItem() {
        val v = JsonLoose.parseToJsonElement(
            """{"videoRenderer":{"videoId":"abcdefghijk","title":{"simpleText":"A video"},"lengthText":{"simpleText":"10:00"},
               "thumbnailOverlays":[{"thumbnailOverlayResumePlaybackRenderer":{"percentDurationWatched":42}},{"thumbnailOverlayTimeStatusRenderer":{"text":{"simpleText":"10:00"}}}]}}""",
        )
        val found = Parse.items(v).filterIsInstance<Item.V>().map { it.video }
        assertEquals(1, found.size)
        assertEquals(42, found[0].watchedPercent)
        assertEquals(600, found[0].durationS)
    }

    @Test
    fun botCheck() {
        assertTrue(PlayerApi.isBotCheck("LOGIN_REQUIRED", "Sign in to confirm you’re not a bot"))
        assertTrue(PlayerApi.isBotCheck("UNPLAYABLE", "Sign in to confirm you're not a bot"))
        // Other reasons to sign in are not it.
        assertFalse(PlayerApi.isBotCheck("LOGIN_REQUIRED", "Sign in to confirm your age"))
        assertFalse(PlayerApi.isBotCheck("LOGIN_REQUIRED", "This video is private"))
        assertFalse(PlayerApi.isBotCheck("LOGIN_REQUIRED", "Please sign in"))
        assertFalse(PlayerApi.isBotCheck("OK", ""))
    }
}
