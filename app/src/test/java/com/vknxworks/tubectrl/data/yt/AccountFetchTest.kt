package com.vknxworks.tubectrl.data.yt

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * "Fetch videos with my account": the player code's part ([PlayerJs]) with vectors recorded from a real YouTube
 * player and yt-dlp's solver, and the whole fetch against made-up answers. No account, no network.
 */
class AccountFetchTest {
    private val vectors = parseJson(javaClass.getResource("/solver-vectors.json")!!.readText())
    private val playerId = vectors.g("player_id").str()!!
    private val nVectors = vectors.g("n").obj()!!.mapValues { it.value.str()!! }
    private val orders = vectors.g("sig_orders").obj()!!.mapValues { e -> e.value.arr().map { it.num()!!.toInt() } }.mapKeys { it.key.toInt() }

    /** What went out, and the canned answers. */
    private class Sent(val method: String, val url: String, val headers: List<Pair<String, String>>, val body: String)

    private val sent = ArrayList<Sent>()
    private var runs = ArrayList<String>()
    private lateinit var dir: File
    private var playerAnswer: (Sent) -> String = { "{}" }
    private var rangeStatus: (String) -> Int = { 206 }

    private object SignedIn : YtConfig.Auth {
        override fun headers(clientKey: String) = if (clientKey == "web" || clientKey == "tv_downgraded") listOf("Cookie" to "SOCS=CAI; SAPISID=abc; LOGIN_INFO=x", "Authorization" to "SAPISIDHASH 1_abc") else emptyList()
        override fun clientKey() = "web"
        override fun signedIn() = true
    }

    /** The solver's answer for a script, from the recorded vectors: what the real solver gives for the same input. */
    private fun fakeSolver(script: String): String {
        runs += script
        val input = parseJson(script.substringAfterLast("jsc.default(").substringBeforeLast("));"))
        val responses = input.g("requests").arr().map { req ->
            val data = buildJsonObject {
                for (c in req.g("challenges").arr().mapNotNull { it.str() }) {
                    if (req.g("type").str() == "n") put(c, nVectors[c] ?: error("no vector for $c")) else put(c, orders[c.length]!!.map { c[it] }.joinToString(""))
                }
            }
            JsonObject(mapOf("type" to JsonPrimitive("result"), "data" to data))
        }
        return buildJsonObject {
            put("type", "result")
            if (input.g("type").str() == "player") put("preprocessed_player", "PREPARED " + input.g("player").str())
            put("responses", kotlinx.serialization.json.JsonArray(responses))
        }.toString()
    }

    @Before
    fun setUp() {
        dir = Files.createTempDirectory("tubectrl-player").toFile()
        PlayerJs.resetForTests()
        InnerTube.setVisitorForTests("CgtWaXNpdG9yVGVzdCiQ")
        YtConfig.innertubeBase = "http://mock"
        YtConfig.auth = SignedIn
        YtConfig.accountFetch = { true }
        YtConfig.playerClient = { "auto" }
        YtConfig.overrides = { null }
        YtConfig.fallbackInstance = { "" }
        YtConfig.jsRunner = JsRunner { fakeSolver(it) }
        YtConfig.solverScripts = { "var lib={lib:{}};" to "var jsc={default:function(i){return i}};" }
        YtConfig.playerCacheDir = { dir }
        Http.engine = HttpEngine { method, url, headers, body, _ ->
            val s = Sent(method, url, headers, body?.toString(Charsets.UTF_8) ?: "")
            sent += s
            when {
                url == "http://mock/iframe_api" -> HttpResponse(200, """var scriptUrl = 'https:\/\/www.youtube.com\/s\/player\/$playerId\/www-widgetapi.vflset\/www-widgetapi.js';""")
                url == "http://mock/s/player/$playerId/player_ias_tcl.vflset/en_US/base.js" -> HttpResponse(200, "var a={signatureTimestamp:20802001};/* player */")
                url.startsWith("http://mock/youtubei/v1/player") -> HttpResponse(200, playerAnswer(s))
                url.startsWith("https://rr1.example/videoplayback") -> HttpResponse(rangeStatus(url), "x")
                else -> HttpResponse(404, "")
            }
        }
    }

    @After
    fun tearDown() {
        Http.engine = UrlConnectionEngine
        YtConfig.innertubeBase = null
        YtConfig.auth = YtConfig.Auth.None
        YtConfig.accountFetch = { false }
        YtConfig.historySync = { false }
        YtConfig.jsRunner = null
        YtConfig.solverScripts = { null }
        YtConfig.playerCacheDir = { null }
        InnerTube.resetVisitor()
        PlayerJs.resetForTests()
        dir.deleteRecursively()
    }

    private val sig = vectors.at("/sig_example/s").str()!!
    private val sigSolved = vectors.at("/sig_example/solved").str()!!

    private fun answer(status: String = "OK", reason: String = "", account: Boolean = true): String {
        val n = "Nu7WlSl0lS0fQsKQ"
        val cipher = "s=${Http.enc(sig)}&sp=sig&url=${Http.enc("https://rr1.example/videoplayback?itag=137&n=kEyfYufdwoS_gQUQ&expire=1")}"
        val formats = if (account) {
            """[{"itag":140,"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":130000,"url":"https://rr1.example/videoplayback?itag=140&n=$n&expire=1","initRange":{"start":"0","end":"700"},"indexRange":{"start":"701","end":"900"}},
                {"itag":137,"mimeType":"video/mp4; codecs=\"avc1.640028\"","bitrate":4000000,"width":1920,"height":1080,"signatureCipher":"$cipher","initRange":{"start":"0","end":"700"},"indexRange":{"start":"701","end":"900"}},
                {"itag":299,"mimeType":"video/mp4; codecs=\"avc1.64002a\"","bitrate":6000000,"width":1920,"height":1080}]"""
        } else {
            """[{"itag":140,"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":130000,"url":"https://rr1.example/videoplayback?itag=140&anon=1"}]"""
        }
        return """{"playabilityStatus":{"status":"$status","reason":"$reason"},
            "videoDetails":{"videoId":"abcdefghijk","title":"A video","lengthSeconds":"600"},
            "streamingData":{"expiresInSeconds":"21540","adaptiveFormats":$formats},
            "playbackTracking":{"videostatsPlaybackUrl":{"baseUrl":"https://s.example/api/stats/playback?len=600"},"videostatsWatchtimeUrl":{"baseUrl":"https://s.example/api/stats/watchtime?len=600"}}}"""
    }

    private fun isAccountClient(s: Sent) = s.body.contains("\"clientVersion\":\"5.20260707\"")

    // ------------------------------------------------------------------ the player code's part

    @Test
    fun findsThePlayerVersionAndTimestamp() {
        assertEquals("e03ac44d", PlayerJs.idIn("""<script src="\/s\/player\/e03ac44d\/www-widgetapi.vflset\/www-widgetapi.js">"""))
        assertEquals("0004de42", PlayerJs.idIn("https://www.youtube.com/s/player/0004de42/player_ias.vflset/en_US/base.js"))
        assertNull(PlayerJs.idIn("no player here"))
        assertEquals(20802001, PlayerJs.stsIn("a={signatureTimestamp:20802001,b:1}"))
        assertEquals(20802, PlayerJs.stsIn("x.sts : 20802 ,"))
        assertNull(PlayerJs.stsIn("sts:12"))
    }

    @Test
    fun takesAddressesApart() {
        val (url, s, sp) = PlayerJs.cipherParts("s=AOq0%3DQJ8&sp=sig&url=https%3A%2F%2Frr1.example%2Fvideoplayback%3Fa%3D1%26n%3Dabc")!!
        assertEquals("https://rr1.example/videoplayback?a=1&n=abc", url)
        assertEquals("AOq0=QJ8", s)
        assertEquals("sig", sp)
        // Only https addresses, and never without a signature.
        assertNull(PlayerJs.cipherParts("s=abc&url=http%3A%2F%2Fx"))
        assertNull(PlayerJs.cipherParts("url=https%3A%2F%2Fx"))
        assertEquals("abc", PlayerJs.queryParam("https://x/y?a=1&n=abc&b=2", "n"))
        assertNull(PlayerJs.queryParam("https://x/y?an=1", "n"))
        assertEquals("https://x/y?a=1&b=2&n=q%2Fr", PlayerJs.setQueryParam("https://x/y?a=1&n=abc&b=2", "n", "q/r"))
        assertEquals("abcd", PlayerJs.manifestN("https://manifest.example/api/manifest/hls_variant/expire/1/n/abcd/itag/0/index.m3u8"))
    }

    @Test
    fun unscramblesWithRecordedVectors() {
        val solved = PlayerJs.Solved(nVectors, orders)
        // A plain address: only n changes.
        val a = PlayerJs.address(parseJson("""{"url":"https://rr1.example/videoplayback?itag=140&n=Nu7WlSl0lS0fQsKQ&x=1"}""").obj()!!, solved)
        assertEquals("https://rr1.example/videoplayback?itag=140&x=1&n=oTT_GIw9S6XMCg", a)
        // A scrambled signature: put in order as the player's own code does (the recorded example), under its parameter name.
        val cipher = "s=${Http.enc(sig)}&sp=sig&url=${Http.enc("https://rr1.example/videoplayback?itag=137&n=kEyfYufdwoS_gQUQ")}"
        val b = PlayerJs.address(JsonObject(mapOf("signatureCipher" to JsonPrimitive(cipher))), solved)!!
        assertEquals(sigSolved, PlayerJs.queryParam(b, "sig"))
        assertEquals("MizIvTQT2xX_BQ", PlayerJs.queryParam(b, "n"))
        assertFalse(sigSolved == sig)
        // Nothing to go on (YouTube's newer streaming format only), or an n nobody solved: no address, never a wrong one.
        assertNull(PlayerJs.address(parseJson("""{"itag":299}""").obj()!!, solved))
        assertNull(PlayerJs.address(parseJson("""{"url":"https://x/y?n=unknown"}""").obj()!!, solved))
        assertEquals("Nu7WlSl0lS0fQsKQ" to null, PlayerJs.needs(parseJson("""{"url":"https://x/y?n=Nu7WlSl0lS0fQsKQ"}""").obj()!!))
        assertEquals("kEyfYufdwoS_gQUQ" to sig.length, PlayerJs.needs(JsonObject(mapOf("signatureCipher" to JsonPrimitive(cipher)))))
    }

    @Test
    fun solvesOncePerPlayerAndKeepsThePreparedCopy() {
        val p = PlayerJs.load(PlayerJs.currentId())
        assertEquals(20802001, p.sts)
        assertTrue(File(dir, "$playerId.js").exists())
        val s1 = PlayerJs.solve(p, setOf("Nu7WlSl0lS0fQsKQ"), setOf(sig.length))
        assertEquals("oTT_GIw9S6XMCg", s1.n["Nu7WlSl0lS0fQsKQ"])
        assertEquals(orders[sig.length], s1.sig[sig.length])
        assertEquals(1, runs.size)
        // The first run hands the sandbox the player itself and keeps what the solver prepared.
        assertTrue(runs[0].contains("\"type\":\"player\"") && runs[0].contains("\"output_preprocessed\":true"))
        assertTrue(File(dir, "$playerId.pre.js").readText().startsWith("PREPARED "))
        // Asked again: answered from memory, the sandbox isn't started.
        PlayerJs.solve(p, setOf("Nu7WlSl0lS0fQsKQ"), setOf(sig.length))
        assertEquals(1, runs.size)
        // Another video's n: one run, now with the prepared copy; the signature order is already known.
        PlayerJs.solve(p, setOf("VdO9sshkaukufquo"), setOf(sig.length))
        assertEquals(2, runs.size)
        assertTrue(runs[1].contains("\"type\":\"preprocessed\"") && !runs[1].contains("\"type\":\"sig\""))
        // The player file is asked for once; the sandbox gets nothing but the solver, the player and the scrambled values.
        assertEquals(1, sent.count { it.url.contains("/s/player/") })
        assertFalse(runs.any { it.contains("SAPISID") || it.contains("Cookie") })
    }

    @Test
    fun aBrokenPreparedCopyIsMadeAgain() {
        val p = PlayerJs.load(PlayerJs.currentId())
        File(dir, "$playerId.pre.js").writeText("STALE")
        var first = true
        YtConfig.jsRunner = JsRunner { script ->
            if (first) {
                first = false
                runs += script
                """{"type":"error","error":"boom"}"""
            } else fakeSolver(script)
        }
        assertEquals("oTT_GIw9S6XMCg", PlayerJs.solve(p, setOf("Nu7WlSl0lS0fQsKQ"), emptySet()).n["Nu7WlSl0lS0fQsKQ"])
        assertEquals(2, runs.size)
        assertTrue(runs[1].contains("\"type\":\"player\""))
    }

    // ------------------------------------------------------------------ the whole fetch

    @Test
    fun fetchesWithTheAccount() {
        playerAnswer = { answer() }
        val s = PlayerApi.streams("abcdefghijk")
        assertEquals(Clients.ACCOUNT, s.source)
        assertEquals(true, PlayerApi.lastWithAccount)
        // One player request, as the account client, signed in, with the player code's timestamp.
        val asked = sent.filter { it.url.contains("/youtubei/v1/player") }
        assertEquals(1, asked.size)
        assertTrue(isAccountClient(asked[0]) && asked[0].body.contains("\"clientName\":\"TVHTML5\""))
        assertTrue(asked[0].body.contains("\"signatureTimestamp\":20802001"))
        assertTrue(asked[0].headers.any { it.first == "Authorization" && it.second.startsWith("SAPISIDHASH") })
        assertTrue(asked[0].headers.any { it.first == "Cookie" && it.second.contains("SAPISID=abc") })
        // Both usable formats came out unscrambled; the one without any address is left out.
        assertEquals(listOf(140, 137), s.formats.map { it.itag })
        assertEquals("oTT_GIw9S6XMCg", PlayerJs.queryParam(s.formats[0].url, "n"))
        assertEquals(sigSolved, PlayerJs.queryParam(s.formats[1].url, "sig"))
        // The addresses to report a playback to came along (no second request for them).
        assertEquals("https://s.example/api/stats/watchtime?len=600", s.tracking?.watchtime)
        // The stream check and the player file carry no sign-in.
        for (r in sent.filter { !it.url.contains("/youtubei/") }) assertFalse(r.url, r.headers.any { it.first == "Authorization" || (it.first == "Cookie" && it.second.contains("SAPISID")) })
        assertEquals(Clients.account().userAgent, Clients.userAgentOf(s.source))
    }

    @Test
    fun switchedOffNothingGoesOutWithTheAccount() {
        YtConfig.accountFetch = { false }
        playerAnswer = { answer(account = false) }
        val s = PlayerApi.streams("abcdefghijk")
        assertEquals("visionos", s.source)
        assertNull(PlayerApi.lastWithAccount)
        assertNull(s.tracking)
        assertTrue(sent.isNotEmpty())
        for (r in sent) {
            assertFalse(r.url, r.headers.any { it.first == "Authorization" })
            assertFalse(r.url, r.headers.any { it.first == "Cookie" && it.second.contains("SAPISID") })
            assertFalse(isAccountClient(r))
        }
        // Neither the player code nor the sandbox is touched.
        assertTrue(sent.none { it.url.contains("/s/player/") || it.url.contains("iframe_api") })
        assertTrue(runs.isEmpty())
    }

    @Test
    fun theWatchPageOnlyGoesOutWithTheAccountWhenASwitchIsOn() {
        fun signedNext(): Boolean {
            sent.clear()
            runCatching { Watch.info("abcdefghijk") }
            val r = sent.single { it.url.contains("/youtubei/v1/next") }
            return r.headers.any { it.first == "Authorization" } || r.headers.any { it.first == "Cookie" && it.second.contains("SAPISID") }
        }
        YtConfig.accountFetch = { false }
        YtConfig.historySync = { false }
        assertFalse(signedNext())
        YtConfig.historySync = { true }
        assertTrue(signedNext())
        YtConfig.historySync = { false }
        YtConfig.accountFetch = { true }
        assertTrue(signedNext())
    }

    @Test
    fun signedOutTheSwitchDoesNothing() {
        YtConfig.auth = YtConfig.Auth.None
        playerAnswer = { answer(account = false) }
        assertEquals("visionos", PlayerApi.streams("abcdefghijk").source)
        assertTrue(sent.none { isAccountClient(it) || it.url.contains("/s/player/") })
    }

    @Test
    fun fallsBackWithoutTheAccount() {
        // YouTube refuses the account client: the usual clients are asked, without the sign-in.
        playerAnswer = { if (isAccountClient(it)) answer("LOGIN_REQUIRED", "Sign in to confirm you’re not a bot") else answer(account = false) }
        val s = PlayerApi.streams("abcdefghijk")
        assertEquals("visionos", s.source)
        assertEquals(false, PlayerApi.lastWithAccount)
        assertEquals("bot-check", PlayerApi.lastAccountNote)
        val anon = sent.filter { it.url.contains("/youtubei/v1/player") && !isAccountClient(it) }
        assertTrue(anon.isNotEmpty() && anon.none { r -> r.headers.any { it.first == "Authorization" } })
    }

    @Test
    fun refusedAddressesAndABrokenSandboxFallBackToo() {
        playerAnswer = { if (isAccountClient(it)) answer() else answer(account = false) }
        rangeStatus = { if (it.contains("anon=1")) 206 else 403 }
        assertEquals("visionos", PlayerApi.streams("abcdefghijk").source)
        assertEquals("addresses-refused", PlayerApi.lastAccountNote)
        rangeStatus = { 206 }
        PlayerJs.resetForTests()
        dir.listFiles()?.forEach { it.delete() }
        YtConfig.jsRunner = JsRunner { throw YtException("The player code took too long") }
        assertEquals("visionos", PlayerApi.streams("abcdefghijk").source)
        assertEquals("failed: The player code took too long", PlayerApi.lastAccountNote)
        YtConfig.jsRunner = null
        assertEquals("visionos", PlayerApi.streams("abcdefghijk").source)
        assertTrue(PlayerApi.lastAccountNote.startsWith("failed:"))
        // Addresses refused twice while playing: the next try goes around the account.
        YtConfig.jsRunner = JsRunner { fakeSolver(it) }
        sent.clear()
        assertEquals("visionos", PlayerApi.streams("abcdefghijk", avoid = Clients.ACCOUNT).source)
        assertTrue(sent.none { isAccountClient(it) })
    }

    // ------------------------------------------------------------------ the real solver on a real player (PC only)

    /**
     * With TUBECTRL_PLAYER_JS pointing at the pinned player file (see solver-vectors.json for its id and SHA-256) and
     * deno installed: the script TubeCtrl builds, run by the real solver without any permission, gives the recorded
     * answers. YouTube's player code isn't in this repository (it isn't ours to publish), so CI skips this.
     */
    @Test
    fun realSolverOnThePinnedPlayer() {
        val file = System.getenv("TUBECTRL_PLAYER_JS")?.let(::File)?.takeIf { it.exists() }
        assumeTrue("no pinned player file", file != null)
        val deno = listOf("/usr/bin/deno", "/usr/local/bin/deno").map(::File).firstOrNull { it.canExecute() }
        assumeTrue("no deno", deno != null)
        val code = file!!.readText()
        val sha = java.security.MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals(vectors.g("player_sha256").str(), sha)
        val assets = File("src/main/assets/solver")
        YtConfig.solverScripts = { File(assets, "yt.solver.lib.min.js").readText() to File(assets, "yt.solver.core.min.js").readText() }
        YtConfig.jsRunner = JsRunner { script ->
            val f = File(dir, "run.js")
            // The sandbox gives the last expression's value; deno prints it.
            f.writeText(script.replace(Regex("""\nJSON\.stringify\(jsc\.default\("""), "\nconsole.log(JSON.stringify(jsc.default(").trimEnd().removeSuffix(";") + ");\n")
            val p = ProcessBuilder(deno!!.path, "run", "--no-prompt", "--no-remote", "--no-config", f.path).redirectErrorStream(false).start()
            val out = p.inputStream.readBytes().toString(Charsets.UTF_8)
            assertEquals(0, p.waitFor())
            out
        }
        val player = PlayerJs.Player(playerId, PlayerJs.stsIn(code)!!, code)
        assertEquals(20802001, player.sts)
        val solved = PlayerJs.solve(player, nVectors.keys, setOf(sig.length, 103))
        assertEquals(nVectors, solved.n)
        assertEquals(orders[sig.length], solved.sig[sig.length])
        assertEquals(orders[103], solved.sig[103])
        assertNotNull(File(dir, "$playerId.pre.js").takeIf { it.length() > 100_000 })
        // And once more from the prepared copy.
        PlayerJs.resetForTests()
        assertEquals(nVectors, PlayerJs.solve(player, nVectors.keys, emptySet()).n)
    }
}
