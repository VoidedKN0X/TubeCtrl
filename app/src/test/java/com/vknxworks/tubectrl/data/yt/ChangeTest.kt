package com.vknxworks.tubectrl.data.yt

import kotlinx.serialization.SerializationException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.net.ConnectException

/** Changes to the account count as done only with an answer from YouTube itself. Made-up answers, no account, no network. */
class ChangeTest {
    private object SignedIn : YtConfig.Auth {
        override fun headers(clientKey: String) = listOf("Cookie" to "SAPISID=abc")
        override fun clientKey() = "web"
        override fun signedIn() = true
    }

    private var answer: () -> HttpResponse = { HttpResponse(200, "{}") }
    private var posts = 0
    private val auth = YtConfig.auth

    @Before
    fun up() {
        YtConfig.auth = SignedIn
        InnerTube.setVisitorForTests("CgtNYWRlVXBWaXNpdG9y")
        Http.engine = HttpEngine { method, _, _, _, _ -> if (method == "POST") posts++; answer() }
    }

    @After
    fun down() {
        Http.engine = UrlConnectionEngine
        YtConfig.auth = auth
        InnerTube.setVisitorForTests(null)
    }

    private val changes = listOf<Pair<String, () -> Unit>>(
        "subscribe" to { Me.subscribe("UCx", true) },
        "unsubscribe" to { Me.subscribe("UCx", false) },
        "like" to { Me.rate("v", "like") },
        "add" to { Me.addToPlaylist("PLx", "v", true) },
        "create" to { Me.createPlaylist("Trips", "v") },
    )

    @Test
    fun aPageOrNothingIsNotDone() {
        for (body in listOf("<html></html>", "<!DOCTYPE html><html><body>Sign in to Wi-Fi</body></html>", "", "[]", "ok")) {
            answer = { HttpResponse(200, body) }
            for ((name, act) in changes) {
                val e = runCatching { act() }.exceptionOrNull()
                assertTrue("$name with '$body': $e", e is SerializationException)
            }
        }
    }

    /** A playlist change names what it did; an object without that isn't enough. */
    @Test
    fun aPlaylistChangeNeedsItsStatus() {
        answer = { HttpResponse(200, "{}") }
        for ((name, act) in changes.takeLast(2)) assertTrue(name, runCatching { act() }.exceptionOrNull() is SerializationException)
    }

    @Test
    fun noAnswerIsNotKnownAndNotSentAgain() {
        answer = { throw IOException("unexpected end of stream") }
        for ((name, act) in changes) {
            posts = 0
            assertTrue(name, runCatching { act() }.exceptionOrNull() is UnsureException)
            assertEquals(name, 1, posts)
        }
        answer = { throw ConnectException("refused") }
        assertTrue(runCatching { Me.rate("v", "like") }.exceptionOrNull() is ConnectException)
    }

    @Test
    fun yesFromYouTubeIsDone() {
        answer = { HttpResponse(200, """{"responseContext":{},"status":"STATUS_SUCCEEDED","playlistId":"PLnew"}""") }
        for ((_, act) in changes) act()
        assertEquals("PLnew", Me.createPlaylist("Trips", "v"))
        answer = { HttpResponse(200, """{"responseContext":{},"status":"STATUS_FAILED"}""") }
        assertTrue(runCatching { Me.addToPlaylist("PLx", "v", true) }.exceptionOrNull() is YtException)
    }
}
