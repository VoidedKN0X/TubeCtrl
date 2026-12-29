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

    /** A video that can't be asked for is no "can't be played": auto-scroll waits for the connection because of it. */
    @Test
    fun noConnectionIsNotYouTubesNo() {
        answer = { throw ConnectException("refused") }
        assertTrue(runCatching { PlayerApi.streams("v") }.exceptionOrNull() is ConnectException)
        answer = { HttpResponse(200, """{"playabilityStatus":{"status":"ERROR","reason":"Video unavailable"}}""") }
        val e = runCatching { PlayerApi.streams("v") }.exceptionOrNull()
        assertTrue("$e", e is YtException && e.message == "Video unavailable")
        // One client answered, the others not: YouTube's word counts.
        var n = 0
        val no = answer
        answer = { if (n++ == 0) no() else throw IOException("cut") }
        assertEquals("Video unavailable", runCatching { PlayerApi.streams("v") }.exceptionOrNull()?.message)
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

    /** On this computer: a redirect answers the change, and the address behind it would say yes to anything. */
    @Test
    fun aChangeThatIsSentOnIsNotDone() {
        val base = YtConfig.innertubeBase
        val seen = java.util.concurrent.CopyOnWriteArrayList<String>()
        java.net.ServerSocket(0, 20, java.net.InetAddress.getLoopbackAddress()).use { listener ->
            kotlin.concurrent.thread(isDaemon = true) {
                runCatching {
                    while (true) listener.accept().use { s ->
                        val input = s.getInputStream()
                        val head = StringBuilder()
                        while (!head.endsWith("\r\n\r\n")) { val b = input.read(); if (b < 0) return@use; head.append(b.toChar()) }
                        input.readNBytes(Regex("(?i)content-length: (\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0)
                        seen += head.substring(0, head.indexOf(" "))
                        val yes = """{"responseContext":{},"status":"STATUS_SUCCEEDED","playlistId":"PLnew"}"""
                        val first = if ("/yes" in head.lineSequence().first()) "200 OK" else "${code} Moved\r\nLocation: http://localhost:${listener.localPort}/yes"
                        s.getOutputStream().write("HTTP/1.1 $first\r\nConnection: close\r\nContent-Length: ${yes.length}\r\n\r\n$yes".toByteArray())
                    }
                }
            }
            try {
                Http.engine = UrlConnectionEngine
                YtConfig.innertubeBase = "http://127.0.0.1:${listener.localPort}"
                for (c in listOf(301, 302, 303, 307, 308)) for ((name, act) in changes) {
                    code = c
                    seen.clear()
                    val e = runCatching { act() }.exceptionOrNull()
                    assertEquals("$name $c: $e", "localhost", (e as? SentOnException)?.host)
                    assertEquals("$name $c", listOf("POST"), seen.toList())
                }
                code = 302
                assertEquals("reading follows it", 200, Http.get("http://127.0.0.1:${listener.localPort}/no").code)
            } finally {
                YtConfig.innertubeBase = base
            }
        }
    }

    @Volatile private var code = 302

    @Test
    fun yesFromYouTubeIsDone() {
        answer = { HttpResponse(200, """{"responseContext":{},"status":"STATUS_SUCCEEDED","playlistId":"PLnew"}""") }
        for ((_, act) in changes) act()
        assertEquals("PLnew", Me.createPlaylist("Trips", "v"))
        answer = { HttpResponse(200, """{"responseContext":{},"status":"STATUS_FAILED"}""") }
        assertTrue(runCatching { Me.addToPlaylist("PLx", "v", true) }.exceptionOrNull() is YtException)
    }
}
