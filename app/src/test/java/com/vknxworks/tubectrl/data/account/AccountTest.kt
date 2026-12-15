package com.vknxworks.tubectrl.data.account

import com.vknxworks.tubectrl.data.yt.Clients
import com.vknxworks.tubectrl.data.yt.HttpResponse
import com.vknxworks.tubectrl.data.yt.Http
import com.vknxworks.tubectrl.data.yt.InnerTube
import com.vknxworks.tubectrl.data.yt.Me
import com.vknxworks.tubectrl.data.yt.YtConfig
import com.vknxworks.tubectrl.data.yt.YtTest
import com.vknxworks.tubectrl.data.yt.UrlConnectionEngine
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountTest {
    @Test
    fun sapisidHashMatchesYtDlp() {
        // Reference values from yt-dlp's _make_sid_authorization (the same vectors as TubeCtrl for Linux's test).
        assertEquals("SAPISIDHASH 1700000000_9e5071f149fc514366f78b22d1a169786d40ed32", Account.makeSidAuthorization("SAPISIDHASH", "abc123", "https://www.youtube.com", "", 1700000000))
        assertEquals("SAPISIDHASH 1700000000_9b2356ebe5e5e19a1846c0641ebf9a239f99de2b_u", Account.makeSidAuthorization("SAPISIDHASH", "abc123", "https://www.youtube.com", "uid42", 1700000000))
        val a = Account(kind = "cookies", cookies = listOf(listOf("LOGIN_INFO", "x"), listOf("SAPISID", "abc123"), listOf("__Secure-3PAPISID", "abc123")))
        assertTrue(a.isValid)
        assertEquals(
            "SAPISIDHASH 1700000000_9e5071f149fc514366f78b22d1a169786d40ed32 SAPISID3PHASH 1700000000_9e5071f149fc514366f78b22d1a169786d40ed32",
            a.sapisidAuthorization("https://www.youtube.com", 1700000000),
        )
        assertEquals("LOGIN_INFO=x; SAPISID=abc123; __Secure-3PAPISID=abc123", a.cookieHeader())
        // Without LOGIN_INFO it isn't a sign-in (yt-dlp's _has_auth_cookies).
        assertFalse(Account(kind = "cookies", cookies = listOf(listOf("SAPISID", "abc"))).isValid)
        val rotated = a.withRotated(listOf("SAPISID=new; Path=/; Secure", "GONE=x; Max-Age=0"))
        assertEquals("new", rotated.cookie("SAPISID"))
        assertEquals(null, rotated.cookie("GONE"))
        assertEquals("v", Account.fromCookieString("a=v; LOGIN_INFO=li").cookie("a"))
    }

    private class Req(val method: String, val url: String, val headers: List<Pair<String, String>>, val body: String)

    @After
    fun reset() {
        Http.engine = UrlConnectionEngine
        YtConfig.auth = YtConfig.Auth.None
        YtConfig.innertubeBase = null
    }

    /** The signed-in calls against a mock of InnerTube and Google's OAuth endpoints (TubeCtrl for Linux's mock test). */
    @Test
    fun signedInCalls() {
        val log = ArrayList<Req>()
        Http.engine = com.vknxworks.tubectrl.data.yt.HttpEngine { method, url, headers, body, _ ->
            val b = body?.toString(Charsets.UTF_8) ?: ""
            log += Req(method, url, headers, b)
            val answer = when {
                url.contains("account/account_menu") -> """{"actions":[{"openPopupAction":{"popup":{"multiPageMenuRenderer":{"header":{"activeAccountHeaderRenderer":{"accountName":{"simpleText":"Alex"},"channelHandle":{"simpleText":"@alex"},"accountPhoto":{"thumbnails":[{"url":"https://yt3.ggpht.com/x=s88","width":88}]}}}}}}}],"responseContext":{"mainAppWebResponseContext":{"datasyncId":"111||222","loggedOut":false}}}"""
                url.contains("/browse") && b.contains("FEsubscriptions") -> YtTest.SUBS_FEED
                url.contains("/browse") && b.contains("FEchannels") -> """{"contents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[{"channelRenderer":{"channelId":"UCaaaaaaaaaaaaaaaaaaaaaa","title":{"simpleText":"Chan"},"subscriberCountText":{"simpleText":"@chan"},"videoCountText":{"simpleText":"1M subscribers"}}}]}}]}}}"""
                url.contains("/browse") && b.contains("FEwhat_to_watch") -> YtTest.TV_HOME
                url.contains("/player") -> """{"playabilityStatus":{"status":"OK"},"playbackTracking":{"videostatsPlaybackUrl":{"baseUrl":"http://mock/api/stats/playback?docid=dQw4w9WgXcQ&len=212.0&ver=2"},"videostatsWatchtimeUrl":{"baseUrl":"http://mock/api/stats/watchtime?docid=dQw4w9WgXcQ&len=212.0"}}}"""
                url.contains("get_add_to_playlist") -> """{"contents":[{"addToPlaylistRenderer":{"playlists":[{"playlistAddToOptionRenderer":{"playlistId":"PLmine","title":{"simpleText":"Mine"},"containsSelectedVideos":"ALL"}}]}}]}"""
                url.contains("/device/code") -> """{"device_code":"DEV","user_code":"ABC-DEF-GHI","expires_in":1800,"interval":5,"verification_url":"https://www.google.com/device"}"""
                url.contains("/token") -> """{"access_token":"ya29.mock","expires_in":3600,"refresh_token":"1//refresh","token_type":"Bearer"}"""
                url.contains("edit_playlist") -> """{"status":"STATUS_SUCCEEDED"}"""
                else -> "{}"
            }
            HttpResponse(200, answer, mapOf("Set-Cookie" to listOf("SAPISID=rotated; Path=/; Secure")))
        }
        YtConfig.innertubeBase = "http://mock"
        YtConfig.oauthBase = "http://mock"
        InnerTube.setVisitorForTests("CgtestVisitor")
        var account: Account? = Account(kind = "cookies", cookies = listOf(listOf("LOGIN_INFO", "li"), listOf("SAPISID", "sid1"), listOf("__Secure-3PAPISID", "sid3")))
        // An in-memory account store with AccountStore's header rules.
        YtConfig.auth = object : YtConfig.Auth {
            override fun headers(clientKey: String): List<Pair<String, String>> {
                val a = account ?: return emptyList()
                return when {
                    a.kind == "cookies" && clientKey == "web" -> listOf("Cookie" to "SOCS=CAI; ${a.cookieHeader()}", "Authorization" to a.sapisidAuthorization("https://www.youtube.com", 1700000000)!!, "X-Origin" to "https://www.youtube.com", "X-Goog-AuthUser" to "0")
                    a.kind == "oauth" && clientKey == "tv" -> listOf("Authorization" to "Bearer ${a.accessToken}")
                    else -> emptyList()
                }
            }
            override fun clientKey() = if (account?.kind == "oauth") "tv" else "web"
            override fun signedIn() = account != null
            override fun rotated(setCookies: List<String>) { account = account?.withRotated(setCookies) }
            override fun sawDatasync(id: String) { account = account?.copy(userSessionId = id.split("||")[1]) }
        }
        val (name, handle, photo) = Me.about()
        assertEquals("Alex" to "@alex", name to handle)
        assertTrue(photo != null)
        assertEquals("222", account!!.userSessionId)
        assertEquals("rotated", account!!.cookie("SAPISID"))
        val feed = Me.subscriptionsFeed()
        assertEquals("dQw4w9WgXcQ", feed.videos()[0].id)
        assertEquals("NEXT", feed.continuation)
        assertEquals("UCaaaaaaaaaaaaaaaaaaaaaa", Me.channels()[0].id)
        assertEquals(true, Me.isSubscribed("UCaaaaaaaaaaaaaaaaaaaaaa"))
        Me.rate("dQw4w9WgXcQ", "like")
        Me.subscribe("UCbbbbbbbbbbbbbbbbbbbbbb", true)
        assertEquals(listOf(Triple("PLmine", "Mine", true)), Me.playlistsFor("dQw4w9WgXcQ"))
        Me.addToPlaylist("WL", "dQw4w9WgXcQ", true)
        Me.markWatched("dQw4w9WgXcQ", 30.0, 212.0)
        val like = log.first { it.url.contains("like/like") }
        val h = like.headers.joinToString("\n") { "${it.first}: ${it.second}" }.lowercase()
        assertTrue(h, h.contains("authorization: sapisidhash ") && h.contains("sapisid3phash"))
        assertTrue(h.contains("cookie: socs=cai; login_info=li"))
        assertTrue(like.body.contains("\"videoId\":\"dQw4w9WgXcQ\"") && like.body.contains("\"clientName\":\"WEB\""))
        assertTrue(log.any { it.url.contains("subscription/subscribe") && it.body.contains("UCbbbbbbbbbbbbbbbbbbbbbb") })
        assertTrue(log.any { it.url.contains("edit_playlist") && it.body.contains("ACTION_ADD_VIDEO") && it.body.contains("\"playlistId\":\"WL\"") })
        val stats = log.first { it.url.startsWith("http://mock/api/stats/watchtime") }
        assertTrue(stats.url, stats.url.contains("cpn=") && stats.url.contains("el=detailpage") && stats.url.contains("cmt=30.0") && stats.url.contains("docid=dQw4w9WgXcQ"))
        // Never an ads call.
        assertFalse(log.any { it.url.contains("ad") && it.url.contains("break") })

        // Code sign-in: the TV client with a Bearer token.
        val code = TvSignIn.deviceCode()
        assertEquals("ABC-DEF-GHI", code.userCode)
        val tv = TvSignIn.poll(code)!!
        assertEquals("1//refresh", tv.refreshToken)
        account = tv
        assertEquals("tv", Clients.signedIn().key)
        val v = Me.home().videos()
        assertEquals("TV tile", v[0].title)
        val req = log.last { it.body.contains("FEwhat_to_watch") }
        assertTrue(req.headers.any { it.first == "Authorization" && it.second == "Bearer ya29.mock" })
        assertTrue(req.body.contains("\"clientName\":\"TVHTML5\""))
    }
}
